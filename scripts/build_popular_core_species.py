#!/usr/bin/env python3
"""인기 코어 150종 목록을 도감에서 고정 생성한다.

스타터·이브이 라인·대표 마스코트·전설/환상을 우선하고, 부족분은 전설 위주로 채운다.
필드 캠페인(PL1)이 이 목록을 주간 타깃으로 쓴다.
"""

from __future__ import annotations

from contextlib import closing
from pathlib import Path
import argparse
import json
import sqlite3


PROJECT_ROOT = Path(__file__).resolve().parents[1]

STARTER_IDS = [
    *range(1, 10),
    *range(152, 161),
    *range(252, 261),
    *range(387, 396),
    *range(495, 504),
    *range(650, 659),
    *range(722, 731),
    *range(810, 819),
    *range(906, 915),
]
EEVEE_LINE = [133, 134, 135, 136, 196, 197, 470, 471, 700]
ICONIC = [
    25,
    26,
    39,
    52,
    54,
    58,
    59,
    94,
    104,
    113,
    129,
    130,
    131,
    143,
    172,
    173,
    174,
    175,
    183,
    185,
    202,
    212,
    225,
    242,
    246,
    247,
    248,
    280,
    281,
    282,
    303,
    359,
    448,
    658,
    700,
    778,
    813,
    890,
    1008,
]


def build_popular_core(*, db_path: Path, limit: int = 150) -> dict[str, object]:
    """우선순위 집합을 합쳐 정확히 limit종의 코어 목록을 만든다."""
    with closing(sqlite3.connect(db_path)) as conn:
        rows = {
            int(row[0]): {
                "pokemon_id": int(row[0]),
                "name_en": str(row[1]),
                "name_ko": str(row[2]),
                "generation": int(row[3]),
                "is_legendary": bool(row[4]),
            }
            for row in conn.execute(
                """
                select pokemon_id, name_en, name_ko, generation, is_legendary
                from pokemon_species
                where generation between 1 and 9
                order by pokemon_id
                """
            )
        }
        legendaries = [
            pokemon_id
            for pokemon_id, row in rows.items()
            if row["is_legendary"]
        ]

    ordered: list[int] = []
    for pokemon_id in [*STARTER_IDS, *EEVEE_LINE, *ICONIC, *legendaries]:
        if pokemon_id in rows and pokemon_id not in ordered:
            ordered.append(pokemon_id)
        if len(ordered) >= limit:
            break
    if len(ordered) < limit:
        for pokemon_id in rows:
            if pokemon_id not in ordered:
                ordered.append(pokemon_id)
            if len(ordered) >= limit:
                break

    species = [rows[pokemon_id] for pokemon_id in ordered[:limit]]
    return {
        "schema_version": 1,
        "purpose": "public_love_pl1_popular_core",
        "target_count": limit,
        "species_count": len(species),
        "species": species,
        "pokemon_ids": [row["pokemon_id"] for row in species],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--db-path", default="data/dex.sqlite")
    parser.add_argument("--output", default="data/vision/popular_core_species.json")
    parser.add_argument("--limit", type=int, default=150)
    args = parser.parse_args()
    payload = build_popular_core(
        db_path=PROJECT_ROOT / args.db_path,
        limit=max(1, args.limit),
    )
    output = PROJECT_ROOT / args.output
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"output": str(output), "species_count": payload["species_count"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
