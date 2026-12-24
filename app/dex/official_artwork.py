"""로컬 PokeAPI 캐시에 들어 있는 공식 일러스트 주소를 폼에 연결한다.

이미지 파일은 저장소에 복사하지 않는다. 화면은 이 주소만 표시한다.
캐시가 없으면 빈 값을 돌려주고, 도감 문장 조회는 그대로 동작한다.
"""

from __future__ import annotations

from functools import lru_cache
import json
from pathlib import Path

from scripts.build_local_dex.normalize_pokeapi import _form_name, _url_resource_id

POKEAPI_CRY_BASE_URL = (
    "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon/latest"
)
MAX_NATIONAL_DEX_ID = 1025
LOCAL_CRY_EXTENSIONS = (".mp3", ".wav", ".ogg", ".m4a")


def local_cries_dir() -> Path:
    """개인용 커스텀 울음소리 오디오 팩이 놓이는 로컬 디렉터리 경로를 돌려준다."""
    return project_root() / "data" / "local_audio" / "cries"


def local_narration_dir() -> Path:
    """개인용 사전 렌더링 한국어 낭독 오디오 팩이 놓이는 로컬 디렉터리 경로를 돌려준다."""
    return project_root() / "data" / "local_audio" / "narration"


def find_local_cry_file(
    pokemon_id: int,
    *,
    cries_dir: Path | None = None,
) -> Path | None:
    """로컬 개인용 오디오 팩에서 해당 전국도감 번호의 울음소리 파일을 찾는다.

    지원 확장자(.mp3, .wav, .ogg, .m4a) 순서대로 탐색해 첫 번째 일치 파일을 반환한다.
    번호가 유효 범위를 벗어나거나 파일이 없으면 None을 반환한다.
    """
    pid = int(pokemon_id)
    if pid < 1 or pid > MAX_NATIONAL_DEX_ID:
        return None
    directory = cries_dir or local_cries_dir()
    if not directory.is_dir():
        return None
    for ext in LOCAL_CRY_EXTENSIONS:
        candidate = directory / f"{pid}{ext}"
        if candidate.is_file():
            return candidate
    return None


def find_local_narration_file(
    pokemon_id: int,
    *,
    narration_dir: Path | None = None,
) -> Path | None:
    """로컬 낭독 오디오 팩에서 해당 전국도감 번호의 사전 렌더링 낭독 파일을 찾는다.

    지원 확장자(.mp3, .wav, .ogg, .m4a) 순서대로 탐색해 첫 번째 일치 파일을 반환한다.
    번호가 유효 범위를 벗어나거나 파일이 없으면 None을 반환한다.
    """
    pid = int(pokemon_id)
    if pid < 1 or pid > MAX_NATIONAL_DEX_ID:
        return None
    directory = narration_dir or local_narration_dir()
    if not directory.is_dir():
        return None
    for ext in LOCAL_CRY_EXTENSIONS:
        candidate = directory / f"{pid}{ext}"
        if candidate.is_file():
            return candidate
    return None


def narration_audio_url_for_pokemon(
    pokemon_id: int,
    *,
    narration_dir: Path | None = None,
) -> str | None:
    """전국도감 번호(1~1025)에 해당하는 로컬 사전 렌더링 낭독 오디오 URL을 돌려준다.

    data/local_audio/narration/{id}.{mp3,wav,ogg,m4a} 파일이 존재하면
    로컬 API 경로(/v1/voice/narration-audio/{id})를 반환하고, 없으면 None을 반환한다.
    """
    pid = int(pokemon_id)
    if pid < 1 or pid > MAX_NATIONAL_DEX_ID:
        return None
    if find_local_narration_file(pid, narration_dir=narration_dir) is not None:
        return f"/v1/voice/narration-audio/{pid}"
    return None


def cry_url_for_pokemon(
    pokemon_id: int,
    *,
    cries_dir: Path | None = None,
) -> str | None:
    """전국도감 번호(1~1025)에 해당하는 울음소리 재생 URL을 돌려준다.

    로컬 개인용 오디오 팩(data/local_audio/cries/{id}.{mp3,wav,ogg,m4a})에 파일이 있으면
    로컬 API 경로(/v1/voice/cry/{id})를 우선 반환하고, 없으면 PokeAPI 외부 .ogg URL로 폴백한다.
    번호가 유효 범위를 벗어나면 None을 반환한다.
    """
    pid = int(pokemon_id)
    if pid < 1 or pid > MAX_NATIONAL_DEX_ID:
        return None
    if find_local_cry_file(pid, cries_dir=cries_dir) is not None:
        return f"/v1/voice/cry/{pid}"
    return f"{POKEAPI_CRY_BASE_URL}/{pid}.ogg"


def project_root() -> Path:
    """저장소 루트. 이 파일은 app/dex/ 아래에 있다."""
    return Path(__file__).resolve().parents[2]


def official_artwork_url(
    pokemon_id: int,
    form_name: str = "base",
    *,
    cache_dir: Path | None = None,
) -> str | None:
    """종 번호와 폼 이름에 해당하는 공식 일러스트 URL을 돌려준다."""
    index = _artwork_index(str(cache_dir or (project_root() / "data" / "raw" / "pokeapi")))
    key = (int(pokemon_id), form_name or "base")
    url = index.get(key) or index.get((int(pokemon_id), "base"))
    return url or None


@lru_cache(maxsize=4)
def _artwork_index(cache_dir: str) -> dict[tuple[int, str], str]:
    """캐시를 한 번 읽어 (종 번호, 폼) → 일러스트 URL 표를 만든다."""
    root = Path(cache_dir)
    species_dir = root / "pokemon-species"
    if not species_dir.is_dir():
        return {}

    index: dict[tuple[int, str], str] = {}
    for species_path in species_dir.glob("*.json"):
        try:
            species = json.loads(species_path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            continue
        pokemon_id = int(species.get("id") or 0)
        species_name = str(species.get("name") or "")
        if pokemon_id <= 0:
            continue
        seen: set[str] = set()
        for variety in species.get("varieties") or []:
            if not isinstance(variety, dict):
                continue
            pokemon_ref = variety.get("pokemon")
            if not isinstance(pokemon_ref, dict):
                continue
            resource_id = _url_resource_id(str(pokemon_ref.get("url") or ""))
            resource_path = (
                root / "pokemon" / f"{resource_id}.json"
                if variety.get("is_default")
                else root / "pokemon-varieties" / f"{resource_id}.json"
            )
            if not resource_path.exists() and variety.get("is_default"):
                resource_path = root / "pokemon" / f"{pokemon_id}.json"
            if not resource_path.exists():
                continue
            try:
                pokemon = json.loads(resource_path.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError):
                continue
            url = _preferred_artwork_url(pokemon)
            if not url:
                continue
            if variety.get("is_default"):
                form_name = "base"
            else:
                variety_name = str(pokemon.get("name") or pokemon_ref.get("name") or "")
                form_name = _form_name(species_name, variety_name)
                if not form_name or form_name in seen:
                    form_name = f"{form_name or 'variant'}-{resource_id}"
            seen.add(form_name)
            index[(pokemon_id, form_name)] = url
    return index


def _preferred_artwork_url(pokemon: dict[str, object]) -> str:
    """공식 일러스트, 홈 이미지, 정면 스프라이트 순으로 첫 HTTPS 주소를 고른다."""
    sprites = pokemon.get("sprites") if isinstance(pokemon.get("sprites"), dict) else {}
    other = sprites.get("other") if isinstance(sprites.get("other"), dict) else {}
    artwork = other.get("official-artwork") if isinstance(other.get("official-artwork"), dict) else {}
    home = other.get("home") if isinstance(other.get("home"), dict) else {}
    for candidate in (
        artwork.get("front_default"),
        home.get("front_default"),
        sprites.get("front_default"),
    ):
        url = str(candidate or "")
        if url.startswith("https://"):
            return url
    return ""
