"""공식 일러스트 주소가 로컬 PokeAPI 캐시에서 종·폼에 연결되는지 확인한다."""

from __future__ import annotations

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


class OfficialArtworkTests(unittest.TestCase):
    def test_pikachu_base_uses_official_artwork(self) -> None:
        url = official_artwork_url(25, "base")
        self.assertIsNotNone(url)
        assert url is not None
        self.assertIn("official-artwork", url)
        self.assertTrue(url.startswith("https://"))

    def test_venusaur_mega_differs_from_base(self) -> None:
        base = official_artwork_url(3, "base")
        mega = official_artwork_url(3, "mega")
        self.assertIsNotNone(base)
        self.assertIsNotNone(mega)
        self.assertNotEqual(base, mega)

    def test_missing_cache_returns_none(self) -> None:
        missing = Path(__file__).parent / "missing-pokeapi-cache"
        self.assertIsNone(official_artwork_url(25, "base", cache_dir=missing))

    def test_cry_url_for_valid_species(self) -> None:
        self.assertEqual(
            cry_url_for_pokemon(25),
            "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon/latest/25.ogg",
        )
        self.assertEqual(
            cry_url_for_pokemon(1025),
            "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon/latest/1025.ogg",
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
