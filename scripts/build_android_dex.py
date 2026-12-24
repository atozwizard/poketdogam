"""원본 도감 DB에서 안드로이드 앱이 조회하는 표만 골라 작은 DB를 만든다.

원본 `data/dex.sqlite`의 대부분은 웹 서버용 사진 특징값과 설명 검색 자료다.
앱은 이 자료를 읽지 않으므로 APK에 넣지 않는다. 원본은 읽기 전용으로만 연다.
습성·사는 곳·먹이 같은 도감 글은 `data/dex_lore.tsv`에서 읽어 `pokemon_lore` 표로 넣는다.
Gradle의 `buildAppDex` 작업이 이 파일을 실행하며, 파이썬 표준 라이브러리만 쓴다.

사용 예: python3 scripts/build_android_dex.py data/dex.sqlite 출력경로/dex.sqlite [data/dex_lore.tsv]
"""

from __future__ import annotations

from pathlib import Path
import csv
import os
import sqlite3
import sys

# DexRepository.kt가 조회하는 표. 다른 표가 참조하는 표를 먼저 적는다.
# 앱의 SQL에 새 표를 쓰면 여기에도 추가한다(tests/test_android_dex.py가 검사한다).
APP_TABLES = (
    "pokemon_species",
    "pokemon_forms",
    "pokemon_stats",
    "name_aliases",
    "type_chart",
    "evolution_rules",
)

# 도감 글 자료. 사람이 읽고 고칠 수 있게 탭으로 칸을 나눈 글 파일로 둔다.
LORE_SOURCE = Path(__file__).resolve().parents[1] / "data/dex_lore.tsv"
LORE_TABLE = "pokemon_lore"
LORE_COLUMNS = (
    "pokemon_id", "genus", "habit", "place", "food", "fun_fact", "color", "gender_rate", "rarity",
)
LORE_RARITIES = ("", "baby", "legendary", "mythical")
LAST_POKEMON_ID = 1025

# 앱의 조회 조건에 쓰이는 색인. 기본 키와 unique 색인은 표를 만들 때 자동으로 생긴다.
APP_INDEXES = (
    "idx_pokemon_forms_pokemon",
    "idx_name_aliases_norm",
    "idx_evolution_from",
    "idx_evolution_to",
)


class AppDexError(RuntimeError):
    """원본 DB가 앱에 필요한 조건을 갖추지 못했을 때 발생한다."""


def _schema_sql(connection: sqlite3.Connection, kind: str, name: str) -> str:
    """원본에서 표나 색인의 생성 SQL을 읽는다. 없으면 AppDexError를 낸다."""
    row = connection.execute(
        "select sql from source.sqlite_master where type = ? and name = ?", (kind, name)
    ).fetchone()
    if row is None:
        raise AppDexError(f"원본 도감 DB에 필요한 항목이 없습니다: {kind} {name}")
    return row[0]


def _copy_table(connection: sqlite3.Connection, table: str) -> None:
    """표 하나를 복사한다. 표가 비어 있거나 복사한 행 수가 다르면 AppDexError를 낸다."""
    connection.execute(_schema_sql(connection, "table", table))
    columns = [row[1] for row in connection.execute(f"pragma main.table_info({table})")]
    # rowid까지 복사해야 정렬 값이 같은 행도 원본과 같은 순서로 나온다.
    names = ", ".join(["rowid", *columns])
    connection.execute(
        f"insert into main.{table} ({names}) select {names} from source.{table} order by rowid"
    )
    copied, original = (
        connection.execute(f"select count(*) from {schema}.{table}").fetchone()[0]
        for schema in ("main", "source")
    )
    if original == 0:
        raise AppDexError(f"원본 도감 DB의 표가 비어 있습니다: {table}")
    if copied != original:
        raise AppDexError(f"복사한 행 수가 다릅니다: {table} {copied} != {original}")


def read_lore(path: Path) -> list[tuple]:
    """도감 글 파일을 읽어 검사한다.

    자료가 없는 칸은 빈 문자열이 아니라 None으로 돌려준다. 앱은 None인 항목을 보여 주지 않는다.
    gender_rate는 암컷 비율(8분의 몇)이고, 성별이 없으면 -1이다.

    Raises:
        AppDexError: 칸 이름이 다르거나, 1~1025번이 한 줄씩 있지 않거나, 값이 정해진 범위를 벗어난 경우.
        OSError: 파일을 열 수 없는 경우.
    """
    with path.open(encoding="utf-8", newline="") as file:
        lines = list(csv.reader(file, delimiter="\t", quoting=csv.QUOTE_NONE))
    if not lines or tuple(lines[0]) != LORE_COLUMNS:
        raise AppDexError(f"도감 글 파일의 칸 이름이 다릅니다: {path}")
    rows = []
    for number, line in enumerate(lines[1:], start=1):
        if len(line) != len(LORE_COLUMNS) or line[0] != str(number):
            raise AppDexError(f"도감 글 파일의 {number}번 줄이 잘못되었습니다.")
        record = dict(zip(LORE_COLUMNS, line))
        if not record["genus"] or not record["color"] or record["rarity"] not in LORE_RARITIES:
            raise AppDexError(f"도감 글 파일의 {number}번에 분류·색·희귀도가 잘못되었습니다.")
        if record["gender_rate"] not in {str(rate) for rate in range(-1, 9)}:
            raise AppDexError(f"도감 글 파일의 {number}번 암컷 비율이 잘못되었습니다.")
        rows.append((number, *(value or None for value in line[1:7]), int(line[7]), line[8] or None))
    if len(rows) != LAST_POKEMON_ID:
        raise AppDexError(f"도감 글이 {LAST_POKEMON_ID}종이 아닙니다: {len(rows)}종")
    return rows


def _add_lore(connection: sqlite3.Connection, rows: list[tuple]) -> None:
    """도감 글 표를 앱용 DB에만 만든다. 원본 도감 DB의 구조는 바꾸지 않는다."""
    connection.execute(
        f"""create table main.{LORE_TABLE} (
            pokemon_id integer primary key references pokemon_species(pokemon_id),
            genus text not null,
            habit text,
            place text,
            food text,
            fun_fact text,
            color text not null,
            gender_rate integer not null,
            rarity text
        )"""
    )
    connection.executemany(
        f"insert into main.{LORE_TABLE} values ({', '.join('?' * len(LORE_COLUMNS))})", rows
    )


def build_app_dex(source: Path, output: Path, lore: Path = LORE_SOURCE) -> None:
    """앱용 DB를 만든다.

    Args:
        source: 원본 도감 DB. 읽기 전용으로 열며 바꾸지 않는다.
        output: 만들 파일. 모든 검사를 통과한 뒤에만 기존 파일을 바꾼다.
        lore: 도감 글 파일.

    Raises:
        AppDexError: 필요한 표·색인이 없거나, 표가 비었거나, 도감 글이 잘못되었거나, 결과 검사가 실패한 경우.
        sqlite3.Error: 원본을 열 수 없거나 DB 파일이 손상된 경우.
    """
    if source.resolve() == output.resolve():
        raise AppDexError("원본 도감 DB와 출력 경로가 같습니다.")
    lore_rows = read_lore(lore)
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_name(f".{output.name}.tmp")
    temporary.unlink(missing_ok=True)
    try:
        connection = sqlite3.connect(
            temporary.resolve().as_uri(), uri=True, isolation_level=None
        )
        try:
            connection.execute("attach database ? as source", (f"{source.resolve().as_uri()}?mode=ro",))
            connection.execute("begin")
            for table in APP_TABLES:
                _copy_table(connection, table)
            _add_lore(connection, lore_rows)
            for index in APP_INDEXES:
                connection.execute(_schema_sql(connection, "index", index))
            version = connection.execute("pragma source.user_version").fetchone()[0]
            connection.execute(f"pragma main.user_version = {version}")
            connection.execute("commit")
            connection.execute("detach database source")
            # 색인 선택에 쓰는 통계를 만들고 빈 공간을 정리한다.
            connection.execute("analyze")
            connection.execute("vacuum")
            if connection.execute("pragma integrity_check").fetchone()[0] != "ok":
                raise AppDexError("앱용 도감 DB의 무결성 검사가 실패했습니다.")
            if connection.execute("pragma foreign_key_check").fetchone() is not None:
                raise AppDexError("앱용 도감 DB에 참조 대상이 없는 행이 있습니다.")
        finally:
            connection.close()
        os.replace(temporary, output)
    finally:
        temporary.unlink(missing_ok=True)


def main(arguments: list[str]) -> int:
    """명령줄 인자로 앱용 DB를 만들고, 실패하면 1을 돌려줘 빌드를 멈춘다."""
    if len(arguments) not in (2, 3):
        print("사용법: build_android_dex.py <원본 DB> <출력 DB> [도감 글 파일]", file=sys.stderr)
        return 2
    source, output, *lore = map(Path, arguments)
    try:
        build_app_dex(source, output, *lore)
    except (AppDexError, sqlite3.Error, OSError, UnicodeDecodeError) as error:
        print(f"앱용 도감 DB를 만들지 못했습니다: {error}", file=sys.stderr)
        return 1
    print(f"앱용 도감 DB: {source.stat().st_size} -> {output.stat().st_size} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
