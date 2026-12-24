"""공식 일러스트 주소가 로컬 PokeAPI 캐시에서 종·폼에 연결되는지 확인한다."""

from __future__ import annotations

import json
from pathlib import Path
import tempfile
import unittest

from app.dex.official_artwork import (
    cry_url_for_pokemon,
    find_local_cry_file,
    find_local_narration_file,
    narration_audio_url_for_pokemon,
    official_artwork_url,
)


ARTWORK_BASE_URL = (
    "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/"
    "other/official-artwork"
)


def write_pokeapi_cache(root: Path) -> None:
    """피카츄와 이상해꽃(기본·메가)만 담은 작은 PokéAPI 캐시를 만든다.

    실제 캐시(`data/raw/pokeapi`)는 Git에서 제외되므로 새로 내려받은 저장소에는 없다.
    테스트가 개발 PC의 파일에 의존하지 않도록 같은 폴더 구조와 필드를 여기서 만든다.
    이미지 파일은 만들지 않고 주소 문자열만 쓴다.
    """
    species = {
        25: ("pikachu", [(25, "pikachu", True)]),
        3: ("venusaur", [(3, "venusaur", True), (10033, "venusaur-mega", False)]),
    }
    for folder in ("pokemon-species", "pokemon", "pokemon-varieties"):
        (root / folder).mkdir()
    for pokemon_id, (species_name, varieties) in species.items():
        payload = {
            "id": pokemon_id,
            "name": species_name,
            "varieties": [
                {
                    "is_default": is_default,
                    "pokemon": {
                        "name": name,
                        "url": f"https://pokeapi.co/api/v2/pokemon/{resource_id}/",
                    },
                }
                for resource_id, name, is_default in varieties
            ],
        }
        (root / "pokemon-species" / f"{pokemon_id}.json").write_text(
            json.dumps(payload), encoding="utf-8"
        )
        for resource_id, name, is_default in varieties:
            folder = "pokemon" if is_default else "pokemon-varieties"
            artwork = f"{ARTWORK_BASE_URL}/{resource_id}.png"
            (root / folder / f"{resource_id}.json").write_text(
                json.dumps(
                    {
                        "name": name,
                        "sprites": {
                            "other": {"official-artwork": {"front_default": artwork}}
                        },
                    }
                ),
                encoding="utf-8",
            )


class OfficialArtworkTests(unittest.TestCase):
    def setUp(self) -> None:
        """테스트마다 임시 캐시를 만들고, 끝나면 지운다."""
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.cache_dir = Path(temporary.name)
        write_pokeapi_cache(self.cache_dir)

    def test_pikachu_base_uses_official_artwork(self) -> None:
        url = official_artwork_url(25, "base", cache_dir=self.cache_dir)
        self.assertIsNotNone(url)
        assert url is not None
        self.assertIn("official-artwork", url)
        self.assertTrue(url.startswith("https://"))

    def test_venusaur_mega_differs_from_base(self) -> None:
        base = official_artwork_url(3, "base", cache_dir=self.cache_dir)
        mega = official_artwork_url(3, "mega", cache_dir=self.cache_dir)
        self.assertIsNotNone(base)
        self.assertIsNotNone(mega)
        self.assertNotEqual(base, mega)

    def test_missing_cache_returns_none(self) -> None:
        missing = Path(__file__).parent / "missing-pokeapi-cache"
        self.assertIsNone(official_artwork_url(25, "base", cache_dir=missing))

    def test_cry_url_for_valid_species(self) -> None:
        # 이 컴퓨터에 가족용 울음소리 묶음이 있어도 결과가 같도록 빈 폴더를 넘긴다.
        with tempfile.TemporaryDirectory() as tmp:
            for pokemon_id in (25, 1025):
                self.assertEqual(
                    cry_url_for_pokemon(pokemon_id, cries_dir=Path(tmp)),
                    "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/"
                    f"pokemon/latest/{pokemon_id}.ogg",
                )

    def test_cry_url_for_out_of_range_returns_none(self) -> None:
        self.assertIsNone(cry_url_for_pokemon(0))
        self.assertIsNone(cry_url_for_pokemon(-5))
        self.assertIsNone(cry_url_for_pokemon(1026))

    def test_local_cry_file_overrides_pokeapi_url_and_falls_back(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            cries_dir = Path(tmp)
            local_mp3 = cries_dir / "25.mp3"
            local_mp3.write_bytes(b"ID3fake-mp3-data")

            self.assertEqual(find_local_cry_file(25, cries_dir=cries_dir), local_mp3)
            self.assertEqual(cry_url_for_pokemon(25, cries_dir=cries_dir), "/v1/voice/cry/25")
            self.assertIsNone(find_local_cry_file(6, cries_dir=cries_dir))
            self.assertEqual(
                cry_url_for_pokemon(6, cries_dir=cries_dir),
                "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon/latest/6.ogg",
            )

    def test_local_narration_file_and_url_when_present_or_absent(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            narration_dir = Path(tmp)
            local_mp3 = narration_dir / "25.mp3"
            local_mp3.write_bytes(b"ID3fake-narration-mp3")
            local_wav = narration_dir / "6.wav"
            local_wav.write_bytes(b"RIFFfake-narration-wav")

            self.assertEqual(
                find_local_narration_file(25, narration_dir=narration_dir),
                local_mp3,
            )
            self.assertEqual(
                narration_audio_url_for_pokemon(25, narration_dir=narration_dir),
                "/v1/voice/narration-audio/25",
            )
            self.assertEqual(
                find_local_narration_file(6, narration_dir=narration_dir),
                local_wav,
            )
            self.assertEqual(
                narration_audio_url_for_pokemon(6, narration_dir=narration_dir),
                "/v1/voice/narration-audio/6",
            )
            self.assertIsNone(find_local_narration_file(1, narration_dir=narration_dir))
            self.assertIsNone(
                narration_audio_url_for_pokemon(1, narration_dir=narration_dir)
            )

    def test_local_narration_out_of_range_and_missing_dir(self) -> None:
        missing = Path(__file__).parent / "missing-narration-dir"
        self.assertIsNone(find_local_narration_file(25, narration_dir=missing))
        self.assertIsNone(narration_audio_url_for_pokemon(25, narration_dir=missing))
        self.assertIsNone(find_local_narration_file(0))
        self.assertIsNone(narration_audio_url_for_pokemon(0))
        self.assertIsNone(find_local_narration_file(-3))
        self.assertIsNone(narration_audio_url_for_pokemon(1026))


if __name__ == "__main__":
    unittest.main()
