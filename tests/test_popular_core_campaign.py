"""인기 코어·필드 캠페인 산출물 계약을 확인한다."""

from __future__ import annotations

import json
import unittest
from pathlib import Path

from scripts.build_popular_core_species import build_popular_core
from scripts.export_field_coverage_gap import export_gap


PROJECT_ROOT = Path(__file__).resolve().parents[1]


class PopularCoreCampaignTests(unittest.TestCase):
    def test_popular_core_has_150_unique_species(self) -> None:
        payload = build_popular_core(db_path=PROJECT_ROOT / "data/dex.sqlite", limit=150)
        ids = payload["pokemon_ids"]
        self.assertEqual(len(ids), 150)
        self.assertEqual(len(set(ids)), 150)
        self.assertIn(25, ids)

    def test_gap_marks_covered_core(self) -> None:
        core_path = PROJECT_ROOT / "data/vision/popular_core_species.json"
        self.assertTrue(core_path.exists())
        out_json = PROJECT_ROOT / "data/vision/_test_field_coverage_gap.json"
        out_csv = PROJECT_ROOT / "data/vision/_test_field_coverage_gap.csv"
        try:
            export_gap(
                db_path=PROJECT_ROOT / "data/dex.sqlite",
                manifest_path=PROJECT_ROOT / "data/raw/field_photos/manifest.json",
                json_out=out_json,
                csv_out=out_csv,
                popular_core_path=core_path,
            )
            payload = json.loads(out_json.read_text(encoding="utf-8"))
            self.assertGreaterEqual(payload["current"]["popular_core_total"], 150)
            sample = next(
                row for row in payload["missing_species"] if row.get("covered_core")
            )
            self.assertTrue(sample["covered_core"])
        finally:
            out_json.unlink(missing_ok=True)
            out_csv.unlink(missing_ok=True)


if __name__ == "__main__":
    unittest.main()
