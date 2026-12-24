from __future__ import annotations

from pathlib import Path
import tempfile
import unittest

from scripts.recognition_db import COMMITTED_DB, FULL_DB, default_recognition_db


class RecognitionDbTest(unittest.TestCase):
    def test_uses_full_db_only_when_it_exists(self) -> None:
        """큰 DB가 없는 새 저장소에서는 커밋된 DB를 골라야 한다."""
        with tempfile.TemporaryDirectory() as temp_dir:
            root = Path(temp_dir)
            (root / "data").mkdir()
            self.assertEqual(default_recognition_db(root), COMMITTED_DB)
            (root / FULL_DB).touch()
            self.assertEqual(default_recognition_db(root), FULL_DB)


if __name__ == "__main__":
    unittest.main()
