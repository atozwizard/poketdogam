from __future__ import annotations

from hashlib import sha256
from pathlib import Path
import re
import sqlite3
import tempfile
import unittest

from scripts.build_android_dex import APP_TABLES, AppDexError, build_app_dex


PROJECT_ROOT = Path(__file__).resolve().parents[1]
SOURCE = PROJECT_ROOT / "data/dex.sqlite"
REPOSITORY = (
    PROJECT_ROOT / "android/app/src/main/java/com/twentyflags/poketdogam/DexRepository.kt"
)


def _file_hash(path: Path) -> str:
    return sha256(path.read_bytes()).hexdigest()


def _app_sql() -> list[str]:
    """DexRepository.kt에 적힌 SQL 문장을 순서대로 뽑는다."""
    text = REPOSITORY.read_text(encoding="utf-8")
    found = re.findall(r'"""\s*(select .*?)"""|"(select [^"\n]+)"', text, flags=re.DOTALL)
    return [multi or single for multi, single in found]


def _find_sql(marker: str) -> str:
    """표시 문구가 들어 있는 앱 SQL 하나를 찾는다. 앱 SQL이 바뀌어 없으면 실패한다."""
    matches = [sql for sql in _app_sql() if marker in sql]
    if len(matches) != 1:
        raise AssertionError(f"앱 SQL을 하나로 정하지 못했습니다: {marker} ({len(matches)}개)")
    return matches[0]


class AndroidDexTest(unittest.TestCase):
    def setUp(self) -> None:
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.output = Path(folder.name) / "app.sqlite"

    def _open(self, path: Path) -> sqlite3.Connection:
        connection = sqlite3.connect(f"{path.resolve().as_uri()}?mode=ro", uri=True)
        self.addCleanup(connection.close)
        return connection

    def _broken_source(self, statement: str) -> Path:
        """정상 앱용 DB를 만든 뒤 SQL 하나로 망가뜨려 잘못된 원본으로 쓴다."""
        broken = self.output.with_name("broken.sqlite")
        build_app_dex(SOURCE, broken)
        connection = sqlite3.connect(broken)
        with connection:
            connection.execute(statement)
        connection.close()
        return broken

    def test_app_sql_reads_only_bundled_tables(self) -> None:
        used = {
            table
            for sql in _app_sql()
            for table in re.findall(r"\b(?:from|join)\s+([a-z_0-9]+)", sql)
        }
        self.assertEqual(used, set(APP_TABLES))

    def test_every_species_and_form_gives_same_app_query_result(self) -> None:
        before = _file_hash(SOURCE)
        build_app_dex(SOURCE, self.output)
        self.assertEqual(_file_hash(SOURCE), before)
        original, bundled = self._open(SOURCE), self._open(self.output)

        def check(sql: str, arguments: tuple = ()) -> None:
            expected = original.execute(sql, arguments).fetchall()
            self.assertEqual(bundled.execute(sql, arguments).fetchall(), expected, arguments)

        forms = [row[0] for row in original.execute("select form_id from pokemon_forms")]
        names = original.execute("select name_ko, lower(name_en) from pokemon_species").fetchall()
        aliases = [row[0] for row in original.execute("select distinct alias_norm from name_aliases")]
        types = [row[0] for row in original.execute("select distinct defense_type from type_chart")]

        # 후보 조회와 상세 조회는 조건이 같아서 능력치 표를 쓰는지로 구분한다.
        candidate, detail = sorted(
            (sql for sql in _app_sql() if "where f.form_id = ?" in sql),
            key=lambda sql: "pokemon_stats" in sql,
        )
        evolution = _find_sql("from evolution_rules")
        for form in forms:
            check(candidate, (form,))
            check(detail, (form,))
            check(evolution, (form, form))
        search = _find_sql("instr(s.name_ko, ?) > 0")
        for query in {name for pair in names for name in pair}:
            check(search, (query, query, query, query, 30))
        check(_find_sql("select a.alias_norm, a.form_id"))
        match = _find_sql("$placeholders").replace("$placeholders", "?,?")
        for alias in aliases:
            check(match, (alias, alias, alias, alias, alias[:2], alias[-2:], 5))
        for generation in range(1, 10):
            check(_find_sql("where s.generation = ?"), (generation,))
        for defense_type in types:
            check(_find_sql("from type_chart"), (defense_type,))
        forms_of = _find_sql("where f.pokemon_id = ?")
        for pokemon_id in range(1, 1026):
            check(forms_of, (pokemon_id,))

    def test_missing_or_empty_table_fails_and_leaves_no_output(self) -> None:
        for statement in ("drop table type_chart", "delete from evolution_rules"):
            with self.subTest(statement=statement):
                with self.assertRaises(AppDexError):
                    build_app_dex(self._broken_source(statement), self.output)
                self.assertFalse(self.output.exists())

    def test_missing_source_fails(self) -> None:
        missing = self.output.with_name("missing.sqlite")
        with self.assertRaises(sqlite3.Error):
            build_app_dex(missing, self.output)
        self.assertFalse(missing.exists())


if __name__ == "__main__":
    unittest.main()
