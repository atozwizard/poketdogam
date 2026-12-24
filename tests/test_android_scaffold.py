from __future__ import annotations

from pathlib import Path
import unittest


PROJECT_ROOT = Path(__file__).resolve().parents[1]


class AndroidScaffoldTest(unittest.TestCase):
    def test_android_vertical_slice_is_offline_and_bundles_verified_dex(self) -> None:
        build_file = (PROJECT_ROOT / "android/app/build.gradle.kts").read_text(encoding="utf-8")
        manifest = (PROJECT_ROOT / "android/app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        activity = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/MainActivity.kt"
        ).read_text(encoding="utf-8")
        visual_matcher = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/VisualMatcher.kt"
        ).read_text(encoding="utf-8")
        narrator = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/RotomNarrator.kt"
        ).read_text(encoding="utf-8")
        ranker = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/CandidateRanker.kt"
        ).read_text(encoding="utf-8")
        ranker_test = (
            PROJECT_ROOT
            / "android/app/src/test/java/com/twentyflags/poketdogam/CandidateRankerTest.kt"
        ).read_text(encoding="utf-8")
        asset_integrity = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/AssetIntegrity.kt"
        ).read_text(encoding="utf-8")

        self.assertIn("text-recognition-korean:16.0.1", build_file)
        self.assertIn("tasks-vision:0.10.29", build_file)
        self.assertIn("camera-view:1.6.1", build_file)
        self.assertIn("../data/dex.sqlite", build_file)
        self.assertIn('into("local_audio")', build_file)
        self.assertIn("../data/dex.meta.json", build_file)
        self.assertIn("로컬 풀 dex.sqlite는 compact 커밋본과 해시가 다르다", build_file)
        self.assertIn('visionDir.resolve("photo_adapter.bin")', build_file)
        self.assertIn('visionDir.resolve("mobilenet_v3_small.tflite")', build_file)
        self.assertIn("../data/vision", build_file)
        self.assertIn('assets.open("photo_adapter.bin")', visual_matcher)
        self.assertIn("android.permission.CAMERA", manifest)
        # 선택 HTTP(Termux LLM·원격 cry)용. 스캔 핫패스는 오프라인.
        self.assertIn("android.permission.INTERNET", manifest)
        self.assertNotIn("ACCESS_NETWORK_STATE", manifest)
        self.assertIn("temporaryImage.delete()", activity)
        self.assertIn("repository.fuse", activity)
        screens = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/RotomScreens.kt"
        ).read_text(encoding="utf-8")
        # 후보를 보여 준 뒤 등록 버튼을 눌러야만 저장한다.
        self.assertIn("이름으로 찾기", screens)
        self.assertIn("register_button", screens)
        self.assertIn("onRegister = ::register", activity)
        self.assertEqual(activity.count("collectionStore.addConfirmed"), 1)
        self.assertIn("TextToSpeech", activity)
        speech = (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/RotomSpeechListener.kt"
        ).read_text(encoding="utf-8")
        self.assertIn('LANGUAGE_TAG = "ko-KR"', speech)
        self.assertIn("EXTRA_PREFER_OFFLINE, false", speech)
        self.assertIn("로토무에게 말해 봐!", activity)
        self.assertIn("PhotoAdapter.parse", visual_matcher)
        self.assertIn("buildNarration", narrator)
        self.assertIn('assetIntegrity.fileMatches("dex.sqlite", target)', (
            PROJECT_ROOT
            / "android/app/src/main/java/com/twentyflags/poketdogam/DexRepository.kt"
        ).read_text(encoding="utf-8"))
        self.assertIn('it.formName != "base"', ranker)
        self.assertIn("equalOcrScoresPreferBaseForm", ranker_test)
        self.assertIn("Bundled $name checksum mismatch", asset_integrity)
        self.assertIn('requireVerified("mobilenet_v3_small.tflite")', visual_matcher)
        self.assertIn("listOf(centerSquare(bitmap), paddedSquare(bitmap))", visual_matcher)
        self.assertIn("downscaleForEmbedding", visual_matcher)


if __name__ == "__main__":
    unittest.main()
