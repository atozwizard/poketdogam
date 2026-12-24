# Run: uv run python -m unittest tests/test_phase_b_web_assets.py
"""Phase B 웹 자산·로토무 카피 정합 검사."""
from __future__ import annotations

import json
import unittest
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parents[1]
UI_DIR = PROJECT_ROOT / "app" / "ui"


class PhaseBWebAssetsTest(unittest.TestCase):
    def test_field_gap_targets_json_shape(self) -> None:
        payload = json.loads((UI_DIR / "field_gap_targets.json").read_text(encoding="utf-8"))
        targets = payload.get("targets") or payload.get("popular_core_gaps") or []
        self.assertIsInstance(targets, list)
        self.assertGreaterEqual(len(targets), 10)
        self.assertEqual(int(payload.get("count") or 0), len(targets))
        first = targets[0]
        self.assertIn("pokemon_id", first)
        self.assertIn("name_ko", first)
        self.assertTrue(1 <= int(first["pokemon_id"]) <= 1025)

    def test_field_covered_species_json_shape(self) -> None:
        payload = json.loads((UI_DIR / "field_covered_species.json").read_text(encoding="utf-8"))
        ids = payload.get("pokemon_ids") or []
        self.assertIsInstance(ids, list)
        self.assertGreaterEqual(len(ids), 1)
        self.assertTrue(all(isinstance(value, int) and 1 <= value <= 1025 for value in ids))

    def test_index_and_app_js_rotom_field_copy(self) -> None:
        index = (UI_DIR / "index.html").read_text(encoding="utf-8")
        script = (UI_DIR / "app.js").read_text(encoding="utf-8")

        self.assertIn("오늘 실물 등록 추천", index)
        self.assertIn("등록하시겠습니까?", index)
        self.assertIn("실물 렌즈 등록", index)
        self.assertIn("가족 필드 루프", index)
        self.assertNotIn("family_field_loop.py", index)
        self.assertNotIn("data/raw/field_contributions/inbox/", index)

        self.assertIn('fetch("/ui/field_gap_targets.json"', script)
        self.assertIn('fetch("/ui/field_covered_species.json"', script)
        self.assertIn("오늘은 이 인기 종들의 실물 사진을 도감에 채워 줘-로!", script)
        self.assertIn("등록하시겠습니까?", script)
        self.assertIn("실물 데이터를 도감 렌즈에 넣었어-로.", script)
        self.assertIn("이번엔 실물 사진을 건너뛸게-로.", script)
        self.assertIn("실물 렌즈 · 등록됨", script)
        self.assertIn("bootFieldAssets();", script)


if __name__ == "__main__":
    unittest.main()
