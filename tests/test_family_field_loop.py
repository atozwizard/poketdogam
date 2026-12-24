"""가족 필드 기여 루프 CLI의 인자·폴더 초기화·갭 요약을 검사한다."""

from __future__ import annotations

import csv
import json
import tempfile
import unittest
from pathlib import Path

from scripts.approve_field_contributions import (
    approve_contributions,
    list_pending,
    reject_contributions,
)
from scripts.family_field_loop import (
    build_parser,
    init_dirs,
    load_popular_core_gaps,
    main,
    status_report,
)


class FamilyFieldLoopCliTest(unittest.TestCase):
    def test_parser_requires_one_action(self) -> None:
        parser = build_parser()
        with self.assertRaises(SystemExit):
            parser.parse_args([])

    def test_parser_help_mentions_family_flow(self) -> None:
        parser = build_parser()
        help_text = parser.format_help()
        self.assertIn("--init", help_text)
        self.assertIn("--ingest", help_text)
        self.assertIn("--approve", help_text)
        self.assertIn("--promote", help_text)

    def test_init_creates_inbox_and_readme(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            inbox = root / "inbox"
            ingested = root / "ingested"
            output = root / "out"
            result = init_dirs(inbox_dir=inbox, ingested_dir=ingested, output_dir=output)
            self.assertEqual(result["status"], "dirs_ready")
            self.assertTrue(inbox.is_dir())
            self.assertTrue(ingested.is_dir())
            self.assertTrue(output.is_dir())
            readme = inbox / "README.txt"
            self.assertTrue(readme.is_file())
            self.assertIn("pokemon_id", readme.read_text(encoding="utf-8"))

    def test_status_reads_gap_csv_when_present(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            inbox = root / "inbox"
            inbox.mkdir()
            gap = root / "gap.csv"
            with gap.open("w", encoding="utf-8", newline="") as handle:
                writer = csv.DictWriter(
                    handle,
                    fieldnames=[
                        "pokemon_id",
                        "name_en",
                        "name_ko",
                        "status",
                        "covered_core",
                    ],
                )
                writer.writeheader()
                writer.writerow(
                    {
                        "pokemon_id": "131",
                        "name_en": "Lapras",
                        "name_ko": "라프라스",
                        "status": "in_game_only",
                        "covered_core": "True",
                    }
                )
                writer.writerow(
                    {
                        "pokemon_id": "25",
                        "name_en": "Pikachu",
                        "name_ko": "피카츄",
                        "status": "field_covered",
                        "covered_core": "True",
                    }
                )
            gaps = load_popular_core_gaps(gap)
            self.assertEqual(gaps["remaining_popular_core"], 1)
            self.assertEqual(gaps["samples"][0]["pokemon_id"], "131")

            report = status_report(
                inbox_dir=inbox,
                manifest_path=root / "missing_manifest.json",
                gap_csv=gap,
            )
            self.assertEqual(report["inbox_ready_count"], 0)
            self.assertEqual(report["pending"], 0)
            self.assertEqual(report["popular_core_gaps"]["remaining_popular_core"], 1)

    def test_approve_reject_list_pending_roundtrip(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            manifest = Path(tmp) / "contributions_manifest.json"
            manifest.write_text(
                json.dumps(
                    {
                        "items": [
                            {
                                "source_id": "c1",
                                "expected_pokemon_id": 131,
                                "source_creator": "아버지",
                                "object_kind": "plush",
                                "local_path": "data/raw/x.jpg",
                                "review_status": "pending",
                                "license_code": "owner_granted",
                                "personal_use_only": True,
                            }
                        ]
                    },
                    ensure_ascii=False,
                )
                + "\n",
                encoding="utf-8",
            )
            listed = list_pending(manifest_path=manifest)
            self.assertEqual(listed["pending_count"], 1)

            rejected = reject_contributions(
                manifest_path=manifest,
                source_ids={"c1"},
                pokemon_ids=None,
                all_pending=False,
                reviewer="아버지",
                reason="다중 피사체",
            )
            self.assertEqual(rejected["rejected_count"], 1)
            self.assertEqual(list_pending(manifest_path=manifest)["pending_count"], 0)

            # 다시 pending 으로 두고 승인 경로도 확인
            payload = json.loads(manifest.read_text(encoding="utf-8"))
            payload["items"][0]["review_status"] = "pending"
            payload["items"][0]["benchmark_eligible"] = False
            manifest.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            approved = approve_contributions(
                manifest_path=manifest,
                source_ids=None,
                pokemon_ids={131},
                all_pending=False,
                reviewer="아버지",
                note="",
            )
            self.assertEqual(approved["approved_count"], 1)

    def test_main_init_and_dry_run_ingest(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            inbox = root / "inbox"
            ingested = root / "ingested"
            output = root / "out"
            code = main(
                [
                    "--init",
                    "--inbox",
                    str(inbox),
                    "--ingested-dir",
                    str(ingested),
                    "--output-dir",
                    str(output),
                ]
            )
            self.assertEqual(code, 0)
            self.assertTrue(inbox.is_dir())
            self.assertTrue((inbox / "README.txt").is_file())

            dry = main(
                [
                    "--ingest",
                    "--dry-run",
                    "--creator",
                    "테스트",
                    "--inbox",
                    str(inbox),
                ]
            )
            self.assertEqual(dry, 0)


if __name__ == "__main__":
    unittest.main()
