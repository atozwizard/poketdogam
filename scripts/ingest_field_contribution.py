#!/usr/bin/env python3
"""가족·기여자 현장 사진을 contributions 매니페스트에 넣는다.

원본·정규화 이미지는 data/raw/ 아래(깃 무시)에만 둔다.
매니페스트 항목은 기본이 review_status=pending, benchmark_eligible=false 이다.
사람이 시각·프라이버시·라이선스를 확인한 뒤 approve_field_contributions.py 로
승인하고, promote_field_contributions.py 로 본 매니페스트에 올린다.

라이선스:
  - CC 계열(by, by-sa, by-nc, by-nc-sa, cc0, pdm): 공개 재배포 후보.
  - owner_granted: 촬영자(또는 권리자)가 이 PoC에만 쓰도록 허용한 개인 사용.
    personal_use_only=true 가 기본이며, 공개 CC 표기로 내보내지 않는다.

해상도:
  - 기여 경로도 짧은 변이 320px 미만이면 거부한다(Openverse 필터와 별개 품질 게이트).
  - Openverse/Wikimedia 수집 스크립트의 320px 전역 완화는 이 경로에서 하지 않는다.
"""

from __future__ import annotations

from datetime import datetime, timezone
from contextlib import closing
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import argparse
import json
import sqlite3
import sys


PROJECT_ROOT = Path(__file__).resolve().parents[1]
ALLOWED_LICENSES = {"by", "by-sa", "by-nc", "by-nc-sa", "cc0", "pdm", "owner_granted"}
ALLOWED_KINDS = {
    "card",
    "figure_or_toy",
    "plush",
    "sticker",
    "goods",
    "user_screenshot",
}
# 기여 사진 최소 짧은 변. Openverse 수집 필터와 값을 맞추되, 그쪽 전역 완화와는 분리한다.
MIN_SHORT_SIDE_PX = 320
DEFAULT_OUTPUT_DIR = "data/raw/field_photos/contributions"
DEFAULT_MANIFEST = "data/raw/field_photos/contributions_manifest.json"


def ingest_contribution(
    *,
    image_path: Path,
    pokemon_id: int,
    creator: str,
    license_code: str,
    license_url: str,
    landing_url: str,
    object_kind: str,
    output_dir: Path,
    manifest_path: Path,
    db_path: Path,
    personal_use_only: bool | None = None,
    min_short_side: int = MIN_SHORT_SIDE_PX,
) -> dict[str, object]:
    """한 장의 기여 사진을 정규화해 pending 항목으로 매니페스트에 추가한다."""
    if license_code not in ALLOWED_LICENSES:
        raise ValueError(f"unsupported license_code: {license_code}")
    if object_kind not in ALLOWED_KINDS:
        raise ValueError(f"unsupported object_kind: {object_kind}")
    if not str(license_url).strip():
        raise ValueError("license_url is required")

    if personal_use_only is None:
        personal_use_only = license_code == "owner_granted"
    if license_code == "owner_granted" and not personal_use_only:
        raise ValueError(
            "owner_granted requires personal_use_only=true "
            "(family/local PoC use only; not a public CC grant)"
        )

    with closing(sqlite3.connect(db_path)) as conn:
        row = conn.execute(
            """
            select pokemon_id, name_en, name_ko, generation from pokemon_species
            where pokemon_id = ? and generation between 1 and 9
            """,
            (pokemon_id,),
        ).fetchone()
    if row is None:
        raise ValueError(f"pokemon_id {pokemon_id} is not a Generation 1–9 species")

    from PIL import Image

    image_path = image_path if image_path.is_absolute() else (PROJECT_ROOT / image_path)
    output_dir = output_dir if output_dir.is_absolute() else (PROJECT_ROOT / output_dir)
    manifest_path = (
        manifest_path if manifest_path.is_absolute() else (PROJECT_ROOT / manifest_path)
    )
    db_path = db_path if db_path.is_absolute() else (PROJECT_ROOT / db_path)

    if not image_path.is_file():
        raise FileNotFoundError(f"image not found: {image_path}")

    output_dir.mkdir(parents=True, exist_ok=True)
    with Image.open(image_path) as image:
        rgb = image.convert("RGB")
        width, height = rgb.size
        short_side = min(width, height)
        if short_side < min_short_side:
            raise ValueError(
                f"image short side {short_side}px < {min_short_side}px "
                f"(contribution quality gate; Openverse filter unchanged)"
            )
        rgb.thumbnail((1600, 1600))
        buffer = BytesIO()
        rgb.save(buffer, format="JPEG", quality=90, optimize=True)
        payload = buffer.getvalue()
        width, height = rgb.size

    digest = sha256(payload).hexdigest()
    local_name = f"contrib-{digest[:16]}.jpg"
    local_path = output_dir / local_name
    local_path.write_bytes(payload)

    manifest = {"schema_version": 1, "items": []}
    if manifest_path.exists():
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    items = list(manifest.get("items") or [])
    if any(item.get("normalized_sha256") == digest for item in items):
        return {"status": "duplicate", "sha256": digest}

    public_release_allowed = (not personal_use_only) and license_code != "owner_granted"
    item = {
        "source_id": f"contribution:{digest[:20]}",
        "source_provider": "user_contribution",
        "source_title": f"{row[1]} {object_kind}",
        "source_creator": creator.strip() or "anonymous",
        "source_creator_url": "",
        "source_landing_url": landing_url,
        "download_url": str(image_path),
        "license_code": license_code,
        "license_version": "",
        "license_url": license_url,
        "attribution": f"{creator} / {license_code}",
        "license_verification_status": "pending_review",
        "personal_use_only": bool(personal_use_only),
        "public_release_allowed": bool(public_release_allowed),
        "source_width": width,
        "source_height": height,
        "source_tags": [object_kind, "contribution"]
        + (["personal_use"] if personal_use_only else []),
        "discovery_query": "user_contribution",
        "object_kind": object_kind,
        "expected_pokemon_id": int(row[0]),
        "expected_generation": int(row[3]),
        "expected_name_en": str(row[1]),
        "expected_form_id": str(row[1]).casefold().replace(" ", "-"),
        "label_basis": "contributor_declared_species",
        "local_path": str(local_path.relative_to(PROJECT_ROOT)),
        "normalized_sha256": digest,
        "normalized_width": width,
        "normalized_height": height,
        "normalized_mime": "image/jpeg",
        "normalization": "rgb_jpeg_max_1600_exif_stripped",
        "review_status": "pending",
        "benchmark_eligible": False,
        "ingested_at": datetime.now(timezone.utc).replace(microsecond=0).isoformat(),
    }
    items.append(item)
    manifest.update(
        {
            "schema_version": 1,
            "collection": "field_photo_contributions",
            "updated_at": item["ingested_at"],
            "items": items,
            "counts": {
                "items": len(items),
                "species": len({int(i["expected_pokemon_id"]) for i in items}),
                "creators": len({str(i["source_creator"]).casefold() for i in items}),
                "pending": sum(
                    1 for i in items if str(i.get("review_status")) == "pending"
                ),
            },
            "targets": {
                "species": 1025,
                "media_kinds": 4,
                "samples": 1025,
                "top3_recall": 0.9,
            },
        }
    )
    temporary = manifest_path.with_suffix(".tmp")
    temporary.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    temporary.replace(manifest_path)
    return {"status": "ingested", "item": item, "counts": manifest["counts"]}


def main() -> None:
    parser = argparse.ArgumentParser(
        description=(
            "가족·기여자 현장 사진 1장을 contributions 매니페스트에 pending 으로 넣는다."
        )
    )
    parser.add_argument("--image", required=True)
    parser.add_argument("--pokemon-id", type=int, required=True)
    parser.add_argument("--creator", required=True)
    parser.add_argument("--license-code", required=True, choices=sorted(ALLOWED_LICENSES))
    parser.add_argument("--license-url", required=True)
    parser.add_argument("--landing-url", default="")
    parser.add_argument("--object-kind", default="figure_or_toy", choices=sorted(ALLOWED_KINDS))
    parser.add_argument(
        "--personal-use-only",
        action=argparse.BooleanOptionalAction,
        default=None,
        help="기본: owner_granted 이면 true, CC면 false",
    )
    parser.add_argument("--output-dir", default=DEFAULT_OUTPUT_DIR)
    parser.add_argument("--manifest", default=DEFAULT_MANIFEST)
    parser.add_argument("--db-path", default="data/dex.sqlite")
    parser.add_argument("--min-short-side", type=int, default=MIN_SHORT_SIDE_PX)
    args = parser.parse_args()
    result = ingest_contribution(
        image_path=PROJECT_ROOT / args.image,
        pokemon_id=args.pokemon_id,
        creator=args.creator,
        license_code=args.license_code,
        license_url=args.license_url,
        landing_url=args.landing_url or f"file://{args.image}",
        object_kind=args.object_kind,
        output_dir=PROJECT_ROOT / args.output_dir,
        manifest_path=PROJECT_ROOT / args.manifest,
        db_path=PROJECT_ROOT / args.db_path,
        personal_use_only=args.personal_use_only,
        min_short_side=args.min_short_side,
    )
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:  # noqa: BLE001 - CLI boundary
        print(json.dumps({"status": "error", "error": str(exc)}, ensure_ascii=False))
        raise SystemExit(1) from exc
