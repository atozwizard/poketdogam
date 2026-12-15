#!/usr/bin/env python3
"""수집광·팬클럽 필드 커버리지 캠페인을 실행한다.

1. 인기 코어 150종 고정(없으면 생성)
2. Gen1–9 필드 갭 내보내기
3. 오픈 라이선스 굿즈·스크린샷 후보 수집
4. 주간 타깃 10종과 기여자 안내를 campaign JSON에 기록
"""

from __future__ import annotations

import argparse
from datetime import date
import json
from pathlib import Path
import sys

PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from scripts.build_popular_core_species import build_popular_core
from scripts.collect_open_field_photos import collect_open_field_photos
from scripts.export_field_coverage_gap import export_gap

MEDIA_KINDS = [
    "card",
    "plush",
    "figure_or_toy",
    "goods",
    "sticker",
    "user_screenshot",
]

HOWTO = (
    "이번 주 타깃 10종을 카드·인형·굿즈·스티커·게임 스크린샷으로 찍어 주세요. "
    "대상을 화면의 70% 이상 채우고, 카드는 이름 밴드가 보이게 하세요. "
    "아동·행인이 식별되면 제외합니다. "
    "scripts/ingest_field_contribution.py 로 제출하세요."
)


def _ensure_popular_core(path: Path) -> dict[str, object]:
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    payload = build_popular_core(db_path=PROJECT_ROOT / "data/dex.sqlite", limit=150)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return payload


def _weekly_targets(missing: list[dict[str, object]], *, limit: int = 10) -> list[dict[str, object]]:
    core_first = [row for row in missing if row.get("covered_core")]
    others = [row for row in missing if not row.get("covered_core")]
    selected = (core_first + others)[: max(1, limit)]
    return [
        {
            "pokemon_id": int(row["pokemon_id"]),
            "name_ko": row.get("name_ko"),
            "name_en": row.get("name_en"),
            "generation": row.get("generation"),
            "covered_core": bool(row.get("covered_core")),
            "status": row.get("status"),
        }
        for row in selected
    ]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--max-downloads", type=int, default=150)
    parser.add_argument("--max-per-species", type=int, default=2)
    parser.add_argument("--max-per-creator", type=int, default=3)
    parser.add_argument("--max-pages", type=int, default=2)
    parser.add_argument("--priority-limit", type=int, default=40)
    parser.add_argument("--weekly-limit", type=int, default=10)
    parser.add_argument(
        "--species-search",
        action="store_true",
        help="Also run per-species Openverse queries (slow for 1025 species)",
    )
    parser.add_argument("--skip-collect", action="store_true")
    args = parser.parse_args()

    popular_core_path = PROJECT_ROOT / "data/vision/popular_core_species.json"
    popular_core = _ensure_popular_core(popular_core_path)

    gap = export_gap(
        db_path=PROJECT_ROOT / "data/dex.sqlite",
        manifest_path=PROJECT_ROOT / "data/raw/field_photos/manifest.json",
        json_out=PROJECT_ROOT / "data/vision/field_coverage_gap.json",
        csv_out=PROJECT_ROOT / "data/vision/field_coverage_gap.csv",
        popular_core_path=popular_core_path,
    )
    collect_summary: dict[str, object] | None = None
    if not args.skip_collect:
        collect_summary = collect_open_field_photos(
            db_path=PROJECT_ROOT / "data/dex.sqlite",
            output_dir=PROJECT_ROOT / "data/raw/field_photos/images",
            manifest_path=PROJECT_ROOT / "data/raw/field_photos/manifest.json",
            summary_path=PROJECT_ROOT
            / "data/raw/field_photos/campaign_collection_summary.json",
            max_pages=max(1, args.max_pages),
            max_per_species=max(1, args.max_per_species),
            max_per_creator=max(1, args.max_per_creator),
            max_downloads=max(1, args.max_downloads),
            include_species_search=args.species_search,
            allow_fan_pages=True,
            allow_screenshots=True,
            all_generations=True,
            license_type="all",
            require_photograph_category=False,
        )
        gap = export_gap(
            db_path=PROJECT_ROOT / "data/dex.sqlite",
            manifest_path=PROJECT_ROOT / "data/raw/field_photos/manifest.json",
            json_out=PROJECT_ROOT / "data/vision/field_coverage_gap.json",
            csv_out=PROJECT_ROOT / "data/vision/field_coverage_gap.csv",
            popular_core_path=popular_core_path,
        )

    payload = json.loads(
        (PROJECT_ROOT / "data/vision/field_coverage_gap.json").read_text(encoding="utf-8")
    )
    missing = payload.get("missing_species") or []
    priority = [
        row
        for row in missing
        if row.get("status") in {"missing", "in_game_only"}
    ]
    priority = sorted(
        priority,
        key=lambda row: (0 if row.get("covered_core") else 1, int(row["pokemon_id"])),
    )[: max(1, args.priority_limit)]
    targets = _weekly_targets(priority, limit=args.weekly_limit)
    week = date.today().isoformat()
    report = {
        "campaign": "collector_president_field_coverage",
        "week": week,
        "targets": targets,
        "media_kinds": MEDIA_KINDS,
        "howto": HOWTO,
        "popular_core": {
            "path": str(popular_core_path.relative_to(PROJECT_ROOT)),
            "species_count": int(popular_core.get("species_count") or 0),
            "field_covered": payload.get("current", {}).get("popular_core_field_covered"),
            "field_gap": payload.get("gaps", {}).get("popular_core_field"),
        },
        "gap": gap,
        "collection": collect_summary,
        "next_contributor_targets": priority,
        "next_actions": [
            "Review new downloads with scripts/review_field_photo_manifest.py",
            "Reject privacy/mislabels, then rebuild field physical index",
            "For stubborn gaps, ingest owner-granted photos via "
            "scripts/ingest_field_contribution.py",
        ],
    }
    out = PROJECT_ROOT / "data/vision/field_coverage_campaign.json"
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
