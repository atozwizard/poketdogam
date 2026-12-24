# Android PoC vertical slice

This module is the offline Android path for the validated PoC:

1. CameraX still capture.
2. Bundled Korean ML Kit Text Recognition v2 plus MediaPipe MobileNetV3 embedding.
3. EXIF correction and full/68%/56% center-view visual matching.
4. OCR/visual score fusion into a maximum of three candidates.
5. Explicit exact-form confirmation and local read-only `dex.sqlite` detail.
6. Recognition feedback audio: local cry pack only. Game cries from PokeAPI are
   not played. Local narration pack → Android TextToSpeech with `buildNarration`.
   Free talk runs a bundled `llama.cpp` process with a model the app downloads
   (`RotomTalkSession`).
7. Temporary capture deletion after both recognizers finish.

Local audio packs (optional, not committed as binaries):

- `data/local_audio/cries/{nationalDexId}.{mp3,wav,ogg,m4a}` (빌드 때 assets로 복사)
- `data/local_audio/lines/{greet,found,register,miss,depart}.{mp3,wav,ogg,m4a}` (로토무 한마디. 없으면 내장 음성으로 말한다)
- `app/src/main/assets/local_audio/cries/{nationalDexId}.{mp3,wav,ogg,m4a}`
- `app/src/main/assets/local_audio/narration/{nationalDexId}.{mp3,wav,ogg,m4a}`
- or the same paths under the app `filesDir` after on-device install/download.

울음소리는 일본·한국 애니에서 쓰는 소리를 개인용 팩에 넣었을 때만 재생한다.
구할 수 있으면 한국 애니판을 먼저 넣고, 없으면 일본판을 넣는다. 영어판은 쓰지 않는 것이 목표다.
가족용 앱에서는 애니에서 울음소리를 추출해 `data/local_audio/cries/`에 넣는 것을 권장한다.
게임의 기계음 울음소리로 대신 재생하지 않는다. 오디오 파일은 이 저장소에 올리지 않는다.

다른 컴퓨터에서는 저장소 폴더에서 아래 명령으로 비공개 음원 저장소를 받는다. 권한이 있는 GitHub 계정이 필요하다.
음원이 없어도 앱은 빌드되며, 울음소리만 나오지 않는다.

```bash
git clone https://github.com/atozwizard/poketdogam-audio.git data/local_audio
```

On-device GGUF weights stay outside git (`android/local_models/`, see README there).

The build task copies the validated Dex, the 1.3MB Generation 1 derived numeric
embedding index (151 species/238 forms), and its public MobileNetV3 runtime model
into generated assets. Reference images, official audio, flavor text, network
APIs, and product-license assets are not included.

Prerequisites: Android SDK Platform 37.0, Build Tools 36.0.0+, JDK 17+, `python3`
(standard library only), and the committed Gradle wrapper.

APK에는 앱이 조회하는 표만 담은 작은 도감 DB(`scripts/build_android_dex.py`)가 들어간다. 습성, 사는 곳 같은 도감 글은 `data/dex_lore.tsv`에서 읽어 이 DB에 넣는다.
APK는 ABI별로 나뉜다. 노트9에는 `app-arm64-v8a-debug.apk`를 설치한다.
32비트 전용 기기용 APK는 만들지 않는다.

```bash
cd android
./gradlew assembleDebug
```
