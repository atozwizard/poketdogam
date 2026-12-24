"""앱용 이미지 색인에 원본 그림의 특징만 들어가는지 확인한다."""
from __future__ import annotations

from array import array
import base64
from contextlib import closing
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

from app.vision.visual_matcher import MODEL_ID
from scripts.build_visual_index import _export_android_index


ART = "https://example.test/sprites/pokemon/other/official-artwork/1.png"
HOME = "https://example.test/sprites/pokemon/other/home/1.png"
DERIVED = "temporary_source_to_derived_embedding"


class VisualIndexExportTest(unittest.TestCase):
    def _export(self, rows: list[tuple[str, str, str, float]]) -> dict[str, object]:
        """rows: (reference_id, 종류, 해시 전 출처, 구분용 값)으로 임시 DB를 만들어 내보낸다."""
        with tempfile.TemporaryDirectory() as temp_dir:
            db_path = Path(temp_dir) / "dex.sqlite"
            with closing(sqlite3.connect(db_path)) as conn:
                conn.executescript(
                    """
                    create table pokemon_forms (form_id text, pokemon_id integer, form_name text);
                    create table visual_reference_embeddings (
                        reference_id text, form_id text, model_id text, embedding_blob blob,
                        dimension integer, reference_kind text, source_url_sha256 text,
                        generation_scope integer
                    );
                    insert into pokemon_forms values ('form-1', 1, 'base');
                    """
                )
                conn.executemany(
                    "insert into visual_reference_embeddings values (?, 'form-1', ?, ?, 1, ?, ?, 1)",
                    [
                        (
                            reference_id,
                            MODEL_ID,
                            array("f", [value]).tobytes(),
                            kind,
                            hashlib.sha256(source.encode("utf-8")).hexdigest(),
                        )
                        for reference_id, kind, source, value in rows
                    ],
                )
                conn.commit()
            output_path = Path(temp_dir) / "index.json"
            _export_android_index(
                db_path,
                output_path,
                generation=1,
                source_records=[{"source_url": ART}, {"source_url": HOME}],
            )
            return json.loads(output_path.read_text(encoding="utf-8"))

    def test_prefers_original_home_over_variants_and_field_photos(self) -> None:
        payload = self._export(
            [
                ("a", DERIVED, f"{HOME}:aug4", 1.0),
                ("b", "open_license_field_photo_derived", "photo", 2.0),
                ("c", DERIVED, f"{ART}:aug0", 3.0),
                ("d", DERIVED, f"{HOME}:aug0", 4.0),
            ]
        )
        self.assertEqual(payload["reference_count"], 1)
        chosen = array("f", base64.b64decode(payload["items"][0]["embedding_base64"]))
        self.assertEqual(chosen[0], 4.0)

    def test_rejects_form_without_original_image(self) -> None:
        with self.assertRaises(ValueError):
            self._export([("a", DERIVED, f"{HOME}:aug4", 1.0)])


if __name__ == "__main__":
    unittest.main()
