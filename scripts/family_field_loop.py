#!/usr/bin/env python3
"""가족용 필드 사진 기여 원커맨드 CLI.

흐름: inbox 촬영 → ingest → 사람 승인/거절 → promote.
신종 pokemon_id 를 만들지 않는다. 기존 dex(1~1025) ID만 파일명에 쓴다.

예:
  uv run python scripts/family_field_loop.py --init
  uv run python scripts/family_field_loop.py --status
  uv run python scripts/family_field_loop.py --ingest --creator '아버지'
  uv run python scripts/family_field_loop.py --list-pending
  uv run python scripts/family_field_loop.py --approve --reviewer '아버지' --pokemon-id 131
  uv run python scripts/family_field_loop.py --promote
"""

from __future__ import annotations

from pathlib import Path
import argparse
import csv
import json
import sys

from scripts.approve_field_contributions import (
    approve_contributions,
    list_pending,
    reject_contributions,
)
from scripts.batch_ingest_field_contributions import (
    DEFAULT_INBOX,
    DEFAULT_INGESTED,
    OWNER_GRANTED_LICENSE_URL,
    _ensure_dirs,
    batch_ingest_inbox,
    list_inbox_images,
)
from scripts.ingest_field_contribution import (
    ALLOWED_KINDS,
    DEFAULT_MANIFEST,
    DEFAULT_OUTPUT_DIR,
)
from scripts.promote_field_contributions import promote


PROJECT_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_GAP_CSV = "data/vision/field_coverage_gap.csv"
DEFAULT_FIELD_MANIFEST = "data/raw/field_photos/manifest.json"
DEFAULT_IMAGES_DIR = "data/raw/field_photos/images"
HINTS = {
    "init": "다음: inbox에 {pokemon_id}_이름.jpg 를 넣은 뒤 --ingest --creator '이름' 을 실행하세요.",
    "status": "다음: 사진을 넣었으면 --ingest, 검토 대기면 --list-pending 을 실행하세요.",
    "ingest": "다음: --list-pending 으로 확인한 뒤 --approve --reviewer '이름' --pokemon-id N 을 실행하세요.",
    "ingest_dry": "dry-run 입니다. 실제 인제스트는 --dry-run 없이 --ingest 를 실행하세요.",
    "list_pending": "다음: 단일 피사체·행인 없음을 확인한 뒤 --approve 또는 --reject 를 실행하세요.",
    "approve": "다음: --promote 로 본 필드 매니페스트에 올립니다.",
    "reject": "거절을 반영했습니다. 남은 pending은 --list-pending 으로 확인하세요.",
    "promote": "승격이 끝났습니다. 물리 인덱스가 필요하면 build_physical_field_index.py 를 실행하세요.",
}


def _print_result(payload: dict[str, object], hint_key: str) -> None:
    print(json.dumps(payload, ensure_ascii=False, indent=2))
    print(f"힌트: {HINTS[hint_key]}", file=sys.stderr)


def init_dirs(
    *,
    inbox_dir: Path,
    ingested_dir: Path,
    output_dir: Path,
) -> dict[str, object]:
    """inbox·ingested·정규화 출력 폴더를 만든다."""
    _ensure_dirs(inbox_dir, ingested_dir, output_dir)
    note = inbox_dir / "README.txt"
    if not note.exists():
        note.write_text(
            "파일명: {pokemon_id}_설명.jpg 예) 131_lapras_plush.jpg\n"
            "한 줄: uv run python scripts/family_field_loop.py --ingest --creator '이름'\n"
            "신종 번호는 만들지 마세요. dex에 있는 ID만 씁니다.\n",
            encoding="utf-8",
        )
    return {
        "status": "dirs_ready",
        "inbox": _rel(inbox_dir),
        "ingested": _rel(ingested_dir),
        "output_dir": _rel(output_dir),
    }


def _rel(path: Path) -> str:
    try:
        return str(path.relative_to(PROJECT_ROOT))
    except ValueError:
        return str(path)


def load_popular_core_gaps(gap_csv: Path, *, limit: int = 20) -> dict[str, object]:
    """갭 CSV가 있으면 popular-core 미커버 종을 요약한다."""
    if not gap_csv.is_file():
        return {"gap_csv": None, "remaining_popular_core": None, "samples": []}
    rows: list[dict[str, str]] = []
    with gap_csv.open(encoding="utf-8", newline="") as handle:
        reader = csv.DictReader(handle)
        for row in reader:
            covered = str(row.get("covered_core") or "").strip().casefold()
            status = str(row.get("status") or "").strip()
            if covered in {"1", "true", "yes"} and status != "field_covered":
                rows.append(
                    {
                        "pokemon_id": str(row.get("pokemon_id") or ""),
                        "name_ko": str(row.get("name_ko") or ""),
                        "name_en": str(row.get("name_en") or ""),
                        "status": status,
                    }
                )
    return {
        "gap_csv": _rel(gap_csv),
        "remaining_popular_core": len(rows),
        "samples": rows[:limit],
    }


def status_report(
    *,
    inbox_dir: Path,
    manifest_path: Path,
    gap_csv: Path,
) -> dict[str, object]:
    """inbox·매니페스트·갭 CSV 현황을 한 번에 본다."""
    inbox_files = list_inbox_images(inbox_dir)
    pending_payload = list_pending(manifest_path=manifest_path)
    counts = dict(pending_payload.get("manifest_counts") or {})
    if not counts and manifest_path.exists():
        payload = json.loads(manifest_path.read_text(encoding="utf-8"))
        counts = dict(payload.get("counts") or {})
    gaps = load_popular_core_gaps(gap_csv)
    return {
        "inbox_dir": _rel(inbox_dir),
        "inbox_ready_count": len(inbox_files),
        "inbox_pokemon_ids": sorted({pid for _, pid in inbox_files}),
        "pending": int(counts.get("pending") or pending_payload.get("pending_count") or 0),
        "approved": int(counts.get("approved") or 0),
        "rejected": int(counts.get("rejected") or 0),
        "manifest_items": int(counts.get("items") or 0),
        "popular_core_gaps": gaps,
    }


def build_parser() -> argparse.ArgumentParser:
    """가족 루프 CLI 인자를 정의한다. 단위 테스트에서 재사용한다."""
    parser = argparse.ArgumentParser(
        description="가족 필드 기여 루프(inbox → ingest → approve → promote)."
    )
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--init", action="store_true", help="inbox/ingested 폴더 생성")
    action.add_argument("--status", action="store_true", help="대기·승인·갭 요약")
    action.add_argument("--ingest", action="store_true", help="inbox 일괄 인제스트")
    action.add_argument("--list-pending", action="store_true", help="pending 목록")
    action.add_argument("--approve", action="store_true", help="pending 승인")
    action.add_argument("--reject", action="store_true", help="pending 거절")
    action.add_argument("--promote", action="store_true", help="승인분 본 매니페스트 승격")

    parser.add_argument("--creator", default="", help="--ingest 촬영자/기여자 이름")
    parser.add_argument("--reviewer", default="", help="--approve/--reject 확인자 이름")
    parser.add_argument("--note", default="", help="승인 메모")
    parser.add_argument("--reason", default="", help="거절 사유")
    parser.add_argument("--source-id", action="append", default=[])
    parser.add_argument("--pokemon-id", type=int, action="append", default=[])
    parser.add_argument("--all-pending", action="store_true")
    parser.add_argument(
        "--object-kind",
        default="figure_or_toy",
        choices=sorted(ALLOWED_KINDS),
    )
    parser.add_argument("--inbox", default=DEFAULT_INBOX)
    parser.add_argument("--ingested-dir", default=DEFAULT_INGESTED)
    parser.add_argument("--output-dir", default=DEFAULT_OUTPUT_DIR)
    parser.add_argument("--manifest", default=DEFAULT_MANIFEST)
    parser.add_argument("--field-manifest", default=DEFAULT_FIELD_MANIFEST)
    parser.add_argument("--images-dir", default=DEFAULT_IMAGES_DIR)
    parser.add_argument("--gap-csv", default=DEFAULT_GAP_CSV)
    parser.add_argument("--db-path", default="data/dex.sqlite")
    parser.add_argument(
        "--keep-inbox",
        action="store_true",
        help="인제스트 후 inbox 원본을 유지한다",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="--ingest 시 대상만 출력하고 쓰지 않는다",
    )
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)

    inbox_dir = PROJECT_ROOT / args.inbox
    ingested_dir = PROJECT_ROOT / args.ingested_dir
    output_dir = PROJECT_ROOT / args.output_dir
    manifest_path = PROJECT_ROOT / args.manifest
    gap_csv = PROJECT_ROOT / args.gap_csv

    try:
        if args.init:
            result = init_dirs(
                inbox_dir=inbox_dir,
                ingested_dir=ingested_dir,
                output_dir=output_dir,
            )
            _print_result(result, "init")
            return 0

        if args.status:
            result = status_report(
                inbox_dir=inbox_dir,
                manifest_path=manifest_path,
                gap_csv=gap_csv,
            )
            _print_result(result, "status")
            return 0

        if args.ingest:
            if not args.creator.strip():
                raise SystemExit("--ingest 에는 --creator 가 필요합니다")
            entries = list_inbox_images(inbox_dir)
            if args.dry_run:
                result = {
                    "status": "dry_run",
                    "inbox": _rel(inbox_dir),
                    "inbox_matched": len(entries),
                    "targets": [
                        {"path": _rel(path), "pokemon_id": pokemon_id}
                        for path, pokemon_id in entries
                    ],
                    "license_code": "owner_granted",
                    "personal_use_only": True,
                    "creator": args.creator,
                }
                _print_result(result, "ingest_dry")
                return 0
            result = batch_ingest_inbox(
                inbox_dir=inbox_dir,
                ingested_dir=ingested_dir,
                creator=args.creator,
                license_code="owner_granted",
                license_url=OWNER_GRANTED_LICENSE_URL,
                object_kind=args.object_kind,
                personal_use_only=True,
                output_dir=output_dir,
                manifest_path=manifest_path,
                db_path=PROJECT_ROOT / args.db_path,
                move_after=not args.keep_inbox,
            )
            _print_result(result, "ingest")
            return 2 if result.get("errors") else 0

        if args.list_pending:
            result = list_pending(manifest_path=manifest_path)
            _print_result(result, "list_pending")
            return 0

        if args.approve or args.reject:
            if not args.reviewer.strip():
                raise SystemExit("--approve/--reject 에는 --reviewer 가 필요합니다")
            if not args.all_pending and not args.source_id and not args.pokemon_id:
                raise SystemExit(
                    "하나를 지정하세요: --source-id / --pokemon-id / --all-pending"
                )
            common = {
                "manifest_path": manifest_path,
                "source_ids": set(args.source_id) or None,
                "pokemon_ids": set(args.pokemon_id) or None,
                "all_pending": args.all_pending,
                "reviewer": args.reviewer,
            }
            if args.reject:
                result = reject_contributions(
                    **common,
                    reason=args.reason or args.note,
                )
                _print_result(result, "reject")
            else:
                result = approve_contributions(
                    **common,
                    note=args.note,
                )
                _print_result(result, "approve")
            return 0

        if args.promote:
            result = promote(
                contributions_manifest=manifest_path,
                field_manifest=PROJECT_ROOT / args.field_manifest,
                images_dir=PROJECT_ROOT / args.images_dir,
                allow_personal_use=True,
            )
            _print_result(result, "promote")
            return 0
    except SystemExit:
        raise
    except Exception as exc:  # noqa: BLE001 - CLI 경계
        print(json.dumps({"status": "error", "error": str(exc)}, ensure_ascii=False))
        return 1

    parser.error("알 수 없는 동작입니다")
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
