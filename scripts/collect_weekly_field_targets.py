#!/usr/bin/env python3
"""주간 필드 타깃(또는 인기 코어 미커버)만 Openverse·Wikimedia에서 모은다."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys

PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from scripts.collect_open_field_photos import collect_open_field_photos
from scripts.collect_wikimedia_field_photos import collect_wikimedia_field_photos
from scripts.export_field_coverage_gap import export_gap


def _target_ids(*, campaign_path: Path, popular_core_path: Path, gap_path: Path, limit: int) -> list[int]:
    """아직 필드에 없는 인기 코어를 우선하고, 주간 타깃은 앞에 붙인다."""
    popular_payload = json.loads(popular_core_path.read_text(encoding="utf-8"))
    popular_order = [int(value) for value in popular_payload.get("pokemon_ids") or []]
    popular = set(popular_order)
    gap = json.loads(gap_path.read_text(encoding="utf-8"))
    missing_core = [
        int(row["pokemon_id"])
        for row in gap.get("missing_species") or []
        if int(row["pokemon_id"]) in popular
    ]
    missing_set = set(missing_core)
    # popular_core 순서를 유지해 스타터·마스코트부터 채운다.
    ordered_missing = [pokemon_id for pokemon_id in popular_order if pokemon_id in missing_set]
    preferred: list[int] = []
    if campaign_path.exists():
        for row in json.loads(campaign_path.read_text(encoding="utf-8")).get("targets") or []:
            pokemon_id = int(row["pokemon_id"])
            if pokemon_id in missing_set and pokemon_id not in preferred:
                preferred.append(pokemon_id)
    for pokemon_id in ordered_missing:
        if pokemon_id not in preferred:
            preferred.append(pokemon_id)
    return preferred[:limit]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--limit", type=int, default=10)
    parser.add_argument("--max-downloads", type=int, default=40)
    parser.add_argument("--max-per-species", type=int, default=2)
    parser.add_argument("--skip-openverse", action="store_true")
    parser.add_argument("--skip-wikimedia", action="store_true")
    args = parser.parse_args()

    campaign_path = PROJECT_ROOT / "data/vision/field_coverage_campaign.json"
    popular_core_path = PROJECT_ROOT / "data/vision/popular_core_species.json"
    gap_path = PROJECT_ROOT / "data/vision/field_coverage_gap.json"
    manifest_path = PROJECT_ROOT / "data/raw/field_photos/manifest.json"
    images_dir = PROJECT_ROOT / "data/raw/field_photos/images"

    export_gap(
        db_path=PROJECT_ROOT / "data/dex.sqlite",
        manifest_path=manifest_path,
        json_out=gap_path,
        csv_out=PROJECT_ROOT / "data/vision/field_coverage_gap.csv",
        popular_core_path=popular_core_path,
    )
    pokemon_ids = _target_ids(
        campaign_path=campaign_path,
        popular_core_path=popular_core_path,
        gap_path=gap_path,
        limit=max(1, args.limit),
    )
    ids = set(pokemon_ids)
    report: dict[str, object] = {"pokemon_ids": pokemon_ids}

    if not args.skip_openverse:
        report["openverse"] = collect_open_field_photos(
            db_path=PROJECT_ROOT / "data/dex.sqlite",
            output_dir=images_dir,
            manifest_path=manifest_path,
            summary_path=PROJECT_ROOT / "data/raw/field_photos/weekly_openverse_summary.json",
            max_pages=1,
            max_per_species=max(1, args.max_per_species),
            max_per_creator=24,
            max_downloads=max(1, args.max_downloads),
            queries=(),
            include_species_search=True,
            allow_fan_pages=True,
            allow_screenshots=True,
            all_generations=True,
            license_type="all",
            require_photograph_category=False,
            species_ids=ids,
        )
    if not args.skip_wikimedia:
        report["wikimedia"] = collect_wikimedia_field_photos(
            db_path=PROJECT_ROOT / "data/dex.sqlite",
            output_dir=images_dir,
            manifest_path=manifest_path,
            summary_path=PROJECT_ROOT / "data/raw/field_photos/weekly_wikimedia_summary.json",
            max_per_species=max(1, args.max_per_species),
            max_per_creator=24,
            max_downloads=max(1, args.max_downloads),
            allow_fan_pages=True,
            all_generations=True,
            species_ids=ids,
        )

    gap = export_gap(
        db_path=PROJECT_ROOT / "data/dex.sqlite",
        manifest_path=manifest_path,
        json_out=gap_path,
        csv_out=PROJECT_ROOT / "data/vision/field_coverage_gap.csv",
        popular_core_path=popular_core_path,
    )
    report["gap_after"] = gap
    out = PROJECT_ROOT / "data/raw/field_photos/weekly_targets_collection.json"
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
