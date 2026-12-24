"""도감의 모습 이름을 PokeAPI 공식 그림 번호에 연결한 Kotlin 표를 만든다.

그림 파일은 저장소에 넣지 않는다. 앱은 이 표로 원격 주소만 고른다.
로컬 캐시 `data/raw/pokeapi`가 필요하다.

사용 예: python3 scripts/build_form_artwork_ids.py
"""

from __future__ import annotations

import json
import sys
import urllib.error
import urllib.request
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from scripts.build_local_dex.normalize_pokeapi import _form_name, _url_resource_id

CACHE = PROJECT_ROOT / "data" / "raw" / "pokeapi"
OUTPUT = (
    PROJECT_ROOT
    / "android"
    / "app"
    / "src"
    / "main"
    / "java"
    / "com"
    / "twentyflags"
    / "poketdogam"
    / "FormArtworkIds.kt"
)


def _official_url(resource_id: int) -> str:
    return (
        "https://raw.githubusercontent.com/PokeAPI/sprites/master/"
        f"sprites/pokemon/other/official-artwork/{resource_id}.png"
    )


def _remote_exists(url: str) -> bool:
    """캐시에 주소가 없어도 원격 파일이 있으면 표에 넣는다. 확인에 실패하면 넣지 않는다."""
    request = urllib.request.Request(url, method="HEAD")
    try:
        with urllib.request.urlopen(request, timeout=8) as response:
            return 200 <= response.status < 300
    except (urllib.error.URLError, TimeoutError, ValueError):
        return False


def artwork_maps(cache_dir: Path) -> tuple[dict[str, int], dict[str, str]]:
    """(종:모습) → 공식 그림 번호, 공식 그림이 없으면 HOME 주소."""
    official: dict[str, int] = {}
    home: dict[str, str] = {}
    species_dir = cache_dir / "pokemon-species"
    if not species_dir.is_dir():
        raise FileNotFoundError(f"PokéAPI cache missing under {cache_dir}")
    for species_path in sorted(species_dir.glob("*.json")):
        species = json.loads(species_path.read_text(encoding="utf-8"))
        pokemon_id = int(species.get("id") or 0)
        species_name = str(species.get("name") or "")
        if pokemon_id not in range(1, 1026):
            continue
        for variety in species.get("varieties") or []:
            if not isinstance(variety, dict) or variety.get("is_default"):
                continue
            pokemon_ref = variety.get("pokemon")
            if not isinstance(pokemon_ref, dict):
                continue
            resource_id = _url_resource_id(str(pokemon_ref.get("url") or ""))
            variety_path = cache_dir / "pokemon-varieties" / f"{resource_id}.json"
            if not variety_path.exists():
                continue
            pokemon = json.loads(variety_path.read_text(encoding="utf-8"))
            form_name = _form_name(species_name, str(pokemon.get("name") or pokemon_ref.get("name") or ""))
            if not form_name:
                continue
            sprites = pokemon.get("sprites") if isinstance(pokemon.get("sprites"), dict) else {}
            other = sprites.get("other") if isinstance(sprites.get("other"), dict) else {}
            artwork = other.get("official-artwork") if isinstance(other.get("official-artwork"), dict) else {}
            home_art = other.get("home") if isinstance(other.get("home"), dict) else {}
            key = f"{pokemon_id}:{form_name}"
            art_url = str(artwork.get("front_default") or "")
            if art_url.startswith("https://") or _remote_exists(_official_url(resource_id)):
                official[key] = resource_id
                continue
            home_url = str(home_art.get("front_default") or "")
            if home_url.startswith("https://") and _remote_exists(home_url):
                home[key] = home_url
    return official, home


def render(official: dict[str, int], home: dict[str, str]) -> str:
    """앱이 읽는 Kotlin 표를 만든다. 그림 파일 경로는 넣지 않는다."""
    official_lines = ",\n".join(
        f'        "{key}" to {official[key]}' for key in sorted(official)
    ) or ""
    home_lines = ",\n".join(
        f'        "{key}" to "{home[key]}"' for key in sorted(home)
    )
    official_block = (
        "emptyMap<String, Int>()"
        if not official
        else f"mapOf(\n{official_lines}\n    )"
    )
    home_block = (
        "emptyMap<String, String>()"
        if not home
        else f"mapOf(\n{home_lines}\n    )"
    )
    return f"""package com.twentyflags.poketdogam

/**
 * 모습마다 다른 공식 그림 번호.
 * `scripts/build_form_artwork_ids.py`가 만든다. 그림 파일은 여기에 없다.
 */
internal object FormArtworkIds {{
    fun officialId(pokemonId: Int, formName: String): Int? = OFFICIAL["$pokemonId:$formName"]

    fun homeUrl(pokemonId: Int, formName: String): String? = HOME["$pokemonId:$formName"]

    private val OFFICIAL = {official_block}

    private val HOME = {home_block}
}}
"""


def main() -> None:
    official, home = artwork_maps(CACHE)
    OUTPUT.write_text(render(official, home), encoding="utf-8")
    print(f"wrote {OUTPUT} official={len(official)} home={len(home)}")


if __name__ == "__main__":
    main()
