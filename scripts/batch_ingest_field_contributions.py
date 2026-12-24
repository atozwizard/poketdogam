#!/usr/bin/env python3
"""기여 현장 사진을 CSV 또는 inbox 폴더에서 일괄 인제스트한다.

폴더 관례 (권장):
  data/raw/field_contributions/inbox/{pokemon_id}_*.jpg
  → contributions_manifest.json 에 review_status=pending 으로 적재
  → 원본은 data/raw/field_contributions/ingested/ 로 이동(기본)

CSV 열:
  image_path,pokemon_id,creator,license_code,license_url,landing_url,object_kind
  (선택) personal_use_only
"""

from __future__ import annotations

from pathlib import Path
import argparse
import csv
import json
import re
import shutil
import sys

from scripts.ingest_field_contribution import (
    ALLOWED_KINDS,
    DEFAULT_MANIFEST,
    DEFAULT_OUTPUT_DIR,
    ingest_contribution,
)


PROJECT_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_INBOX = "data/raw/field_contributions/inbox"
DEFAULT_INGESTED = "data/raw/field_contributions/ingested"
INBOX_NAME_RE = re.compile(
    r"^(?P<pokemon_id>\d+)_(?P<stem>.+)\.(?P<ext>jpe?g|png|webp)$",
    re.IGNORECASE,
)
OWNER_GRANTED_LICENSE_URL = "owner_granted:family_contribution"


def _parse_bool(value: object, default: bool | None = None) -> bool | None:
    if value is None or value == "":
        return default
    text = str(value).strip().casefold()
    if text in {"1", "true", "yes", "y"}:
        return True
    if text in {"0", "false", "no", "n"}:
        return False
    raise ValueError(f"invalid boolean: {value!r}")


def _ensure_dirs(*paths: Path) -> None:
    for path in paths:
        path.mkdir(parents=True, exist_ok=True)


def list_inbox_images(inbox_dir: Path) -> list[tuple[Path, int]]:
    """inbox 에서 {pokemon_id}_이름.확장자 파일을 고른다."""
    if not inbox_dir.is_dir():
        return []
    found: list[tuple[Path, int]] = []
    for path in sorted(inbox_dir.iterdir()):
        if not path.is_file():
            continue
        match = INBOX_NAME_RE.match(path.name)
        if match is None:
            continue
        found.append((path, int(match.group("pokemon_id"))))
    return found


def batch_ingest_csv(
    *,
    csv_path: Path,
    output_dir: Path,
    manifest_path: Path,
    db_path: Path,
) -> dict[str, object]:
    results: list[dict[str, object]] = []
    with csv_path.open(encoding="utf-8", newline="") as handle:
        reader = csv.DictReader(handle)
        required = {"image_path", "pokemon_id", "creator", "license_code", "license_url"}
        if not reader.fieldnames or not required.issubset(set(reader.fieldnames)):
            raise ValueError(f"CSV must include columns: {sorted(required)}")
        for row in reader:
            image = Path(row["image_path"])
            if not image.is_absolute():
                image = (csv_path.parent / image).resolve()
            try:
                result = ingest_contribution(
                    image_path=image,
                    pokemon_id=int(row["pokemon_id"]),
                    creator=str(row["creator"]),
                    license_code=str(row["license_code"]),
                    license_url=str(row["license_url"]),
                    landing_url=str(row.get("landing_url") or f"file://{image}"),
                    object_kind=str(row.get("object_kind") or "figure_or_toy"),
                    output_dir=output_dir,
                    manifest_path=manifest_path,
                    db_path=db_path,
                    personal_use_only=_parse_bool(row.get("personal_use_only")),
                )
            except Exception as exc:  # noqa: BLE001 - batch boundary
                result = {
                    "status": "error",
                    "image_path": str(image),
                    "error": str(exc),
                }
            results.append(result)
    return _summarize(results, manifest_path)


def batch_ingest_inbox(
    *,
    inbox_dir: Path,
    ingested_dir: Path,
    creator: str,
    license_code: str,
    license_url: str,
    object_kind: str,
    personal_use_only: bool | None,
    output_dir: Path,
    manifest_path: Path,
    db_path: Path,
    move_after: bool,
) -> dict[str, object]:
    """inbox/{pokemon_id}_*.jpg 를 pending 매니페스트 항목으로 넣는다."""
    _ensure_dirs(inbox_dir, ingested_dir, output_dir, manifest_path.parent)
    entries = list_inbox_images(inbox_dir)
    results: list[dict[str, object]] = []
    for image, pokemon_id in entries:
        try:
            result = ingest_contribution(
                image_path=image,
                pokemon_id=pokemon_id,
                creator=creator,
                license_code=license_code,
                license_url=license_url,
                landing_url=f"file://{image}",
                object_kind=object_kind,
                output_dir=output_dir,
                manifest_path=manifest_path,
                db_path=db_path,
                personal_use_only=personal_use_only,
            )
            if move_after and result.get("status") in {"ingested", "duplicate"}:
                dest = ingested_dir / image.name
                if dest.exists():
                    dest = ingested_dir / f"{image.stem}-{image.stat().st_mtime_ns}{image.suffix}"
                shutil.move(str(image), str(dest))
                result = {**result, "moved_to": str(dest.relative_to(PROJECT_ROOT))}
        except Exception as exc:  # noqa: BLE001 - batch boundary
            result = {
                "status": "error",
                "image_path": str(image),
                "pokemon_id": pokemon_id,
                "error": str(exc),
            }
        results.append(result)
    summary = _summarize(results, manifest_path)
    summary["inbox"] = str(inbox_dir.relative_to(PROJECT_ROOT) if inbox_dir.is_relative_to(PROJECT_ROOT) else inbox_dir)
    summary["inbox_matched"] = len(entries)
    return summary


def _summarize(
    results: list[dict[str, object]], manifest_path: Path
) -> dict[str, object]:
    ingested = sum(1 for item in results if item.get("status") == "ingested")
    duplicates = sum(1 for item in results if item.get("status") == "duplicate")
    errors = sum(1 for item in results if item.get("status") == "error")
    counts: dict[str, object] = {}
    if manifest_path.exists():
        counts = json.loads(manifest_path.read_text(encoding="utf-8")).get("counts") or {}
    return {
        "rows": len(results),
        "ingested": ingested,
        "duplicates": duplicates,
        "errors": errors,
        "manifest_counts": counts,
        "results": results,
    }


def main() -> None:
    parser = argparse.ArgumentParser(
        description="CSV 또는 inbox 폴더에서 기여 현장 사진을 일괄 인제스트한다."
    )
    mode = parser.add_mutually_exclusive_group(required=False)
    mode.add_argument("--csv", help="contribution_batch_template.csv 형식")
    mode.add_argument(
        "--inbox",
        nargs="?",
        const=DEFAULT_INBOX,
        help=f"폴더 관례 인제스트 (기본: {DEFAULT_INBOX})",
    )
    parser.add_argument("--creator", help="inbox 모드 필수. 촬영자/기여자 표시 이름")
    parser.add_argument(
        "--license-code",
        default="owner_granted",
        help="inbox 기본값 owner_granted (가족·개인 사용)",
    )
    parser.add_argument(
        "--license-url",
        default=OWNER_GRANTED_LICENSE_URL,
        help="inbox 기본값 owner_granted:family_contribution",
    )
    parser.add_argument(
        "--object-kind",
        default="figure_or_toy",
        choices=sorted(ALLOWED_KINDS),
    )
    parser.add_argument(
        "--personal-use-only",
        action=argparse.BooleanOptionalAction,
        default=None,
        help="inbox/CSV. 기본: owner_granted 이면 true",
    )
    parser.add_argument(
        "--ingested-dir",
        default=DEFAULT_INGESTED,
        help="inbox 처리 후 원본 이동 위치",
    )
    parser.add_argument(
        "--keep-inbox",
        action="store_true",
        help="성공 후에도 inbox 원본을 그대로 둔다",
    )
    parser.add_argument("--output-dir", default=DEFAULT_OUTPUT_DIR)
    parser.add_argument("--manifest", default=DEFAULT_MANIFEST)
    parser.add_argument("--db-path", default="data/dex.sqlite")
    parser.add_argument(
        "--init-dirs",
        action="store_true",
        help="inbox/ingested 폴더만 만들고 종료한다",
    )
    args = parser.parse_args()

    inbox_dir = PROJECT_ROOT / (args.inbox or DEFAULT_INBOX)
    ingested_dir = PROJECT_ROOT / args.ingested_dir
    if args.init_dirs:
        _ensure_dirs(inbox_dir, ingested_dir)
        note = inbox_dir / "README.txt"
        if not note.exists():
            note.write_text(
                "파일명: {pokemon_id}_설명.jpg 예) 131_lapras_plush.jpg\n"
                "인제스트: uv run python scripts/batch_ingest_field_contributions.py "
                "--inbox --creator '이름'\n",
                encoding="utf-8",
            )
        print(
            json.dumps(
                {
                    "status": "dirs_ready",
                    "inbox": str(inbox_dir.relative_to(PROJECT_ROOT)),
                    "ingested": str(ingested_dir.relative_to(PROJECT_ROOT)),
                },
                ensure_ascii=False,
                indent=2,
            )
        )
        return

    if not args.csv and args.inbox is None:
        raise SystemExit("--csv 또는 --inbox 중 하나를 지정하세요 (--init-dirs 만도 가능)")

    try:
        if args.csv:
            result = batch_ingest_csv(
                csv_path=PROJECT_ROOT / args.csv,
                output_dir=PROJECT_ROOT / args.output_dir,
                manifest_path=PROJECT_ROOT / args.manifest,
                db_path=PROJECT_ROOT / args.db_path,
            )
        else:
            if not args.creator:
                raise ValueError("--inbox 모드에서는 --creator 가 필요합니다")
            result = batch_ingest_inbox(
                inbox_dir=inbox_dir,
                ingested_dir=ingested_dir,
                creator=args.creator,
                license_code=args.license_code,
                license_url=args.license_url,
                object_kind=args.object_kind,
                personal_use_only=args.personal_use_only,
                output_dir=PROJECT_ROOT / args.output_dir,
                manifest_path=PROJECT_ROOT / args.manifest,
                db_path=PROJECT_ROOT / args.db_path,
                move_after=not args.keep_inbox,
            )
    except Exception as exc:  # noqa: BLE001
        print(json.dumps({"status": "error", "error": str(exc)}, ensure_ascii=False))
        raise SystemExit(1) from exc
    print(json.dumps(result, ensure_ascii=False, indent=2))
    if result["errors"]:
        raise SystemExit(2)


if __name__ == "__main__":
    main()
