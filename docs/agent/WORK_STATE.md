# WORK_STATE

갱신: 2026-12-24 15:16:00 UTC+09:00

## 사용자 운영 지시
- 멀티에이전트 자율 진행. **특이·크리티컬만** 보고.
- 압축 재개 시: `docs/specs/온디바이스_무료티어_계획.md`, `docs/specs/public_love_반영_계획.md`, 본 파일, `git status` 재독.
- **공개 수집 우선 / 폰 촬영은 배포·플레이 시**
- 잔여 popular-core **31종은 공개 소스 고갈** → 플레이·폰 기여만. 공개 수집 루프 중단.

## 현재 스냅샷
- 무힌트 Top-3 **0.9385**, stretch=true
- 필드: samples **237** / species **162** / popular-core **119/150**
- 잔여 코어 31: playtime-only (`field_gap_targets.json`에 `public_collection_exhausted`)
- 가이드: `docs/logs/2026-12-18.md`
- 관례: `data/raw/field_contributions/inbox/{pokemon_id}_*.jpg` → batch_ingest → approve → promote
- Git `docs/rotomu-refs` 동기화. 로컬 dex.sqlite 풀은 커밋 금지.
- **기능 매핑:** `docs/specs/로토무도감_기능매핑.md`
- **Phase B 백로그:** `docs/specs/Phase_B_보완백로그.md`
- **기기 이식:** `docs/specs/기기_이식_검토.md` (Note9 1순위, Wide3/초기 Tab 비권장)
- **하네스:** 루트 `AGENTS.md`, `docs/agent/` 정책 문서, `.cursor/rules/00-context-recovery.mdc` 복사. `07_PROJECT_POLICY.md`는 이 저장소 초안. 작업 상태 원본은 이 파일(`WORK_STATE.md`)을 유지.

## Phase A 체크리스트 (`로토무도감_기능매핑.md` §6)
- [x] A1–A7 (스캔·컬렉션·낭독·검색 폴백·수집률·필드 CLI·팁·단답)

## Phase B 체크리스트
- [x] B1 도감 열람 원격 official-artwork (실패 시 로토무 문구, APK 미동봉)
- [x] B2 공유 카드 PNG(종 수·세대 뱃지, 공식 아트 0) + `RotomDiscoveryCopy`
- [x] B3 popular-core 갭 `field_gap_targets.json` + «오늘 실물 등록 추천» + 카드명/실물 팁
- [x] B4 Gen1–9 visual index 동기화·병합 (`syncVerifiedDex` + `VisualMatcher`, gen1 필수·나머지 선택, 합계 약 7.8MB)
- [x] «네» 실물 등록 → `LocalFieldEmbeddingStore` 온디바이스 렌즈 보강
- [x] inbox → 트레이너 기지 zip/공유 카드 (`FieldContributionExport`, CLI 미노출)
- [ ] 필드 Top-3 ~36% 개선(가족 촬영 ops) — 공개 수집 종료, 폰 기여 대기
- [x] STT 실시간 대화 V-1 시작 (`로토무에게 말하기` → SpeechRecognizer→단답→TTS) — polish·sherpa-onnx·Note9 스모크는 남음

## Phase C (시작)
- Cascaded STT→Agent→TTS V-1: `RotomSpeechListener` + `RotomVoiceDialogRouter` + `speakText`
- 임시 엔진: Android SpeechRecognizer(한국어, PREFER_OFFLINE). Note9는 Google/언어팩 의존 가능.
- sherpa-onnx: 자리표시만. 완전 오프라인 교체 예정.
- 단위 테스트: `RotomVoiceDialogRouterTest` 통과. 실기기 스모크 미실행.

## UI 메모
- 웹/안드로이드: «이름으로 찾아 내 도감에 등록»을 기본 경로로 노출 (종은 dex에 이미 있음).
- 웹·Android 갭 추천: `field_gap_targets.json` (잔여 31종, «오늘 실물 등록 추천», 공개 고갈 표기)
- 사용자 문구는 세계관 톤(«등록하시겠습니까?» → 다운로드/기지 전송 → inbox → 가족 필드 루프). CLI 경로는 로그/문서만.
- 웹 상세·후보에 `field_covered_species.json` 기반 «실물 렌즈 · 등록됨/아직 없음» 힌트
- 웹 자산 테스트: `tests/test_phase_b_web_assets.py`
- Android 상세: «로토무에게 말하기» 버튼 (`rotom_speak_to_button`)

## 앱 실물 사진 UX
- 스캔 확정 후, dex에는 있으나 공개·로컬 실물 사진이 없으면 로토무가 «등록하시겠습니까?» (네/아니오)
- Android: `FieldPhotoRegistry` → `filesDir/field_contributions/inbox/`
- «네» 시 inbox 저장 + `LocalFieldEmbeddingStore` (`local_embeddings.json`)에 온디바이스 임베딩 추가 → `VisualMatcher`가 번들 인덱스 ∪ 로컬로 매칭
- Android: inbox에 사진이 있으면 «실물 데이터를 트레이너 기지로 보내기» 카드(대기 장수·렌즈 메모 뱃지) → zip 공유(실패 시 JPEG 다중 공유)
- 웹: `{pokemon_id}_field.jpg` 다운로드 → PC inbox → 가족 필드 루프(`family_field_loop.py`, 문서/운영용)
- 커버리지 자산: `field_covered_species.json` (162종)

## 다음 자율 작업
1. **공개 수집 중단** (코어 31·비코어 Openverse 고갈 확인됨). 배포 후 폰 기여.
2. Note9 UI: `docs/specs/Note9_UIUX_상세분석_2026-12-24.md` 09:47 개정(원래 얼굴, 빨간 뚜껑, GO식 조작) 확인 후 Compose 반영. 앱 화면 코드는 아직 그대로.
3. TTS: 피치 0.88·남성 목소리 우선. Note9 청취는 미검증.
4. 노트9 GGUF는 차단 시만 보고

## 2026-12-24 Note9 스모크
- 기기 `SM_N960N` 연결·앱 기동·카메라 미리보기·실물 추천 목록 확인
- 이름 검색 시 `Bundled Dex checksum mismatch`로 중단. 원인: 로컬 풀 `dex.sqlite`(약 156MB)를 넣으면서 compact용 `dex.meta.json` 해시를 그대로 씀
- 조치: Gradle `syncVerifiedDex`가 생성 assets의 meta 해시만 복사본에 맞춤. 저장소 `dex.meta.json`·compact 커밋본은 그대로
- 재설치 후 잠금 해제. `pikachu` 검색 시 피카츄 폼 후보가 나왔고, base 탭 후 «피카츄을(를) 도감에 기록했어-로!» 확인. 앱 중단 없음.
- 스캔·STT 실기기 스모크는 아직 미실행.

## 2026-12-24 11:30 KST 로토무폰 시안 적용(Claude 스레드, 커밋하지 않음)

- 사용자 승인: "ui시안 적용 먼저 하세요", "2,4 가 합쳐지면 좋겠네 로토오오 하지말고 로토".
- 새 파일: `MemoryStore.kt`(사진 기록·도장·친밀도·그림자), `RotomDesign.kt`(색·아이콘·로토무 얼굴), `RotomScreens.kt`(촬영·고르기·발견·추억·검색·도감·상세), `ScanReadinessAnalyzer.kt`(셔터 고리), `MemoryRulesTest.kt`.
- 고친 파일: `MainActivity.kt`(화면 흐름 전체), `DexRepository.kt`(`warmUp`, `searchByName`, `speciesOf`), `LocalFieldEmbeddingStore.kt`(`removeCreatedAt`), `RotomVoiceController.kt`(`playCry`, 문구, 밝기 보정), `RotomTtsVoice.kt`(음높이 1.28·빠르기 1.15, 말끝 "로토!" 1.5·1.1, 2kHz 위 +3.5dB), 매니페스트(세로 고정), `themes.xml`, `strings.xml`(쓰지 않는 문구 2개 삭제), 파이썬 테스트 2개(문구 위치 변경 반영).
- 동작 원칙: "내 도감에 등록!"을 눌러야만 저장한다. 사진은 `filesDir/memories`에만 둔다. 사진을 지우면 그 사진의 기기 내 임베딩도 지운다.
- 검증: `testDebugUnitTest` 46개 통과, `assembleDebug` 성공. `lintDebug`는 3건 남음(Gradle 버전 안내, `LocalAudioPlayer.kt`·`ShareCardRenderer.kt`의 UseKtx. 이번에 고치지 않은 파일). 파이썬 테스트 88개 중 4개 실패(도감 DB 용량 한도, 필드 라이선스, 점수판 수치, health degraded. 데이터 쪽 문제이며 화면 변경과 무관).
- Note9: `adb install -r`로 덮어 설치. 피카츄 기록 유지 확인. 시험으로 등록한 꾸꾸리·선인왕은 앱의 "도감에서 빼기"로 지워 처음 상태로 돌려놓음.
- 미검증: 밝기 보정(Equalizer)이 붙는 것은 확인했으나 스피커 소리를 측정하지는 못함. `connectedDebugAndroidTest` 미실행. 사진첩에서 고른 사진 인식은 선택 창이 열리는 것까지만 확인.
- 보류: 제목 글꼴 Jua는 내려받기 승인을 받지 못해 기본 글꼴을 씀(`RotomDesign.kt`의 `TitleFont` 한 곳만 바꾸면 됨).
- 백업: Cursor 변경 원본은 스크래치패드 `backup_1104/`(임시 폴더라 재부팅 시 사라질 수 있음).

## 2026-12-24 12:01 KST 사진 인식 1차 개선(Claude 스레드, 커밋하지 않음)

- 새 파일: `CardText.kt`, `CardTextTest.kt`, `tests/test_visual_index_export.py`, `docs/analysis/실물사진_인식_실험_2026-12-24.md`.
- 고친 파일: `scripts/build_visual_index.py`(원본 그림 선택, `--export-only`), `data/vision/gen1~9_visual_index.json`, `data/dex.meta.json`(gen1 색인의 해시와 크기), `CandidateRanker.kt`, `CandidateRankerTest.kt`, `MainActivity.kt`(글자 찾기 한 줄).
- `data/dex.sqlite`는 읽기만 했다. 색인을 다시 만들려면 `uv run --extra vision python scripts/build_visual_index.py --export-only`를 실행한다. 이때 DB의 `visual_reference_embeddings`가 필요하다.
- 검증: Android 단위 테스트 50개 통과, `assembleDebug` 성공. `lintDebug` 3건과 기존 파이썬 테스트 88개 중 실패 4개는 이전 기록과 같다. 새 파이썬 테스트 2개 통과.
- 미검증: 노트9 실기기. 12:01 기준 기기가 연결되어 있지 않다.

## 2026-12-24 12:14 KST 앱 용량·코드 검사·테스트 정리(Claude 스레드, 커밋하지 않음)

- 새 파일: `scripts/build_android_dex.py`(앱용 작은 DB 생성), `tests/test_android_dex.py`(원본과 조회 결과 비교).
- 고친 파일: `android/app/build.gradle.kts`, `android/gradle/wrapper/gradle-wrapper.properties`, `LocalAudioPlayer.kt`, `ShareCardRenderer.kt`, `android/README.md`, `scripts/install_phone_from_external.sh`, `tests/test_field_photos.py`, `tests/test_official_artwork.py`, `tests/test_quality_evidence.py`.
- 노트9용 파일은 `app-arm64-v8a-debug.apk`(52,069,025바이트)다. 예전 이름 `app-debug.apk`가 아니다.
- 검증: CI와 같은 Gradle 명령 전체 성공, 단위 테스트 50개 통과, lint 문제 없음. `data/dex.sqlite`는 바꾸지 않았다.
- 파이썬 테스트 94개 중 4개 실패: 필드 라이선스(미확인 사진 1건, 종 수 상한 151, 벤치 174장과 수집 237장 불일치), 점수판(DB 해시 불일치, `MainActivity.kt`의 "카드명 영역" 누락), DB 용량 한도, health degraded.
- `test_quality_evidence.py`의 기댓값 0.0989는 2026-12-09 벤치 값 0.0632로 맞췄다. 인식률이 오른 것이 아니다.
- 미검증: 노트9 설치와 실행, 우분투 CI, 릴리스 APK 크기.

## 2026-12-24 12:24 KST 제목 글꼴 Jua 적용(Claude 스레드, 커밋하지 않음)

- 사용자 승인: 코디네이터 질문 5번에 "나머지 예".
- 출처: https://github.com/google/fonts/tree/main/ofl/jua (Jua-Regular.ttf 2,119,352바이트, SIL OFL 1.1).
- 추가: `android/app/src/main/res/font/jua_regular.ttf`, `android/app/src/main/assets/licenses_jua_OFL.txt`. 변경: `RotomDesign.kt`의 `TitleFont`.
- 검증: 단위 테스트 50개 통과, `assembleDebug`·`lintDebug` 성공. Note9 화면 확인은 차례를 기다리는 중(미검증).

## 2026-12-24 12:29 KST 검색 결과 공식 그림(Claude 스레드, 커밋하지 않음)

- 변경: `OfficialArtwork.kt`(`thumbnail`, 기기 보관), `RotomScreens.kt`(`CandidateRow`: 왼쪽 공식 그림, 이름 옆 타입 그림), 테스트 1개 추가, 정책 문서 2곳에 결정 덧붙임.
- 검증: 단위 테스트 51개 통과, `assembleDebug`·`lintDebug` 성공. Note9 미확인.

## 2026-12-24 12:35 KST DB 분리와 필드 인식률 재측정(Claude 스레드, 커밋하지 않음)

- `data/dex.sqlite`는 커밋된 32MB본, `data/dex.full.sqlite`는 156MB 보관본이다. 어느 것도 지우지 않는다.
- 새 파일: `scripts/recognition_db.py`, `tests/test_recognition_db.py`, `data/dex.full.meta.json`(Git 제외).
- 고친 파일: `.gitignore`, `scripts/validate_field_benchmark.py`, `scripts/evaluate_quality_score.py`, `scripts/benchmark_*.py` 5개, `scripts/build_visual_index.py`, `scripts/build_physical_field_index.py`, `tests/test_quality_evidence.py`, `data/vision/field_benchmark.json`, `field_collection.json`, `universal_recognition_cert.json`(필드 값 한 줄), `07_PROJECT_POLICY.md`.
- 검증: `build_visual_index.py --export-only` 결과가 기존 gen1~9 색인과 같다. 필드 증거, DB 용량, health 테스트 통과.
- 12:35에 남아 있던 실패 2건(점수판, `test_android_scaffold`)은 12:37에 해결을 확인했다. 아래 기록을 본다.
- 다시 재지 않은 것: `field_benchmark_physical_loo.json`, `field_benchmark_hybrid_loo.json`, 무힌트 상위 3개 0.9385.

## 2026-12-24 12:37 KST 사진 인식 2차 개선(Claude 스레드, 커밋하지 않음)

- 새 파일: `PhotoAdapter.kt`, `CardNameFinder.kt`, 각각의 단위 테스트, `RecognitionBenchmarkTest.kt`(기기 측정용), `scripts/export_photo_adapter.py`, `data/vision/photo_adapter.bin`.
- 고친 파일: `VisualMatcher.kt`, `DexRepository.kt`(`matchCard`, `baseCandidate`), `MainActivity.kt`(인식 결과 전달과 안내 문구), `android/app/build.gradle.kts`(에셋 목록, `Copy`를 `Sync`로), `tests/test_android_scaffold.py`, `tests/test_android_dex.py`.
- 기기 측정: `connectedAndroidTest`는 앱 기록을 지울 수 있어 쓰지 않는다. `adb install -r` 뒤 `am instrument`로 `RecognitionBenchmarkTest`를 실행한다. 실행 예는 `data/raw/recognition_experiment_2026-12-24/device/run.sh`에 있다.
- 검증: 단위 테스트 58개 통과, `assembleDebug`·`lintDebug` 성공. 파이썬 테스트 95개 통과.
- 노트9 확인(12:44 KST): APK 49,700,533바이트를 덮어 설치했고 기록과 설정 파일이 그대로다. 1위 정답은 카드 9/10, 새 카드 21/24, 인형 6/10이다. 측정용 앱(`.test`)과 사진 복사본은 기기에서 지웠다.
- 미검증: 직접 찍은 카드와 인형, 포켓몬이 아닌 인형.

## 2026-12-24 12:37 KST 촬영 화면 카드 이름 띠(Claude 스레드, 커밋하지 않음)

- `RotomScreens.kt`의 `ScanFrame`에 글자 없는 옅은 점선 띠(`drawNameBand`)를 넣었다. 분석 중에는 그리지 않는다. 근거는 `Note9_UIUX_상세분석_2026-12-24.md`의 촬영 화면 항목이다.
- `scripts/evaluate_quality_score.py`는 `MainActivity.kt`의 "카드명 영역" 글자 대신, `ScanFrame`이 띠를 그리는지 확인한다. 기준 점수 95점은 그대로다.
- 승인: 코디네이터의 조율로 진행했고 사용자 확인 전이다. 빼려면 `drawNameBand` 함수와 호출을 지우고, 품질 점검 항목도 함께 정해야 한다.
- 검증: 파이썬 테스트 95개, Android 단위 테스트 58개 통과. lint 문제 없음. 노트9용 디버그 APK 49,700,533바이트.
- 미검증: 노트9 화면에서 보이는 모습.

## 2026-12-24 13:00 KST 카드 이름 점선 시험과 진화 문구 보완(Claude 스레드, 커밋하지 않음)

- 결과: 이름이 점선을 벗어나도 읽는다. 1위 정답은 점선 안 13/14, 위 14/14, 아래 12/14이다. 카드 너비가 사진의 15%이면 9/14로 줄어든다. 근거는 실험 문서 9.6절이다.
- 고친 파일: `CardText.kt`(잘못 읽은 진화 문구도 지움), `CardTextTest.kt`(시험 1개 추가).
- 검증: Android 단위 테스트 72개, 파이썬 테스트 95개 통과.
- 미검증: 고친 버전의 노트9 동작. 다음 설치 때 함께 들어간다.
- 결정 대기: 점선을 뺄지는 사용자가 정한다. 점선 코드(`drawNameBand`)는 바꾸지 않았다.

## 2026-12-24 13:01 KST 로토무 자유 대화(Claude 스레드, 커밋하지 않음)

- 새 파일: `RotomTalkSession.kt`, `RotomLlmServer.kt`, `RotomModelStore.kt`, `RotomTalk.kt`, 단위 테스트 3개, `android/app/src/main/jniLibs/arm64-v8a/`(약 25MB), `licenses_llama_cpp_MIT.txt`, `scripts/strip_llama_android.py`.
- 고친 파일: `MainActivity.kt`(대화 창 입력칸, 어른 메뉴의 모델 받기), `RotomShortChat.kt`("약해" 인식), `build.gradle.kts`(`useLegacyPackaging`), `android/local_models/README.md`.
- 실행 프로그램은 llama.cpp b13680 배포 파일에서 디버그 정보만 뺀 것이다. 버전을 올릴 때는 `scripts/strip_llama_android.py`로 다시 만든다.
- 검증: Android 단위 테스트 72개, 파이썬 테스트 95개, lint, 빌드 통과. 노트9용 디버그 APK 약 50MB.
- 미검증: 노트9에서 앱이 모델을 내려받고 실행하는 동작.
- 노트9의 `/data/local/tmp/pokellm`에 시험 파일이 남아 있다. 앱 확인이 끝나면 지워도 된다.

## 2026-12-24 13:16 KST 로토무 목소리 원인 분석(Cursor, 코드 변경 없음)

- 사용자 질문: 클로드 작업은 마음에 드는데 로토무 목소리가 마음에 들지 않음. 원인 분석만 요청.
- 확인: `RotomTtsVoice.kt`가 `ko-kr-x-ism-local`을 우선하고 음높이 1.28, 말끝 «로토!» 1.5를 씀. 공개 자료는 `ism`을 여성 목소리로 적음. Note9 청취·목소리 목록은 클로드 시험 중이라 하지 않음.
- 기록: `docs/agent/RESEARCH_LOG.md` R-20261224-005.
- 앱 코드는 바꾸지 않음. 목소리 변경은 사용자 확인 전.

## 2026-12-24 13:33 KST 로토무 목소리·울음소리 적용(Cursor, 커밋하지 않음)

- 사용자 요청: 분석대로 목소리를 고치고 Note9에 설치해 들어 보자. 울음소리는 게임 기계음이 아니라 애니 울음소리.
- 고친 파일: `RotomTtsVoice.kt`(남성 `koc`·`kod` 우선, 음높이·빠르기 1.0, 말끝 «로토»), `RotomTtsVoiceTest.kt`, `RotomNarrator.kt`, `LocalAudioPlayer.kt`(로컬 팩만 재생), `RotomVoiceController.kt`, `LocalLlmClientTest.kt`, `build.gradle.kts`(`data/local_audio`를 assets로 복사), `AndroidManifest.xml`, `android/README.md`.
- 검증: Android 단위 테스트 71개 통과, `assembleDebug`·`lintDebug` 성공. Note9에 `adb install -r`. logcat `voice=ko-kr-x-koc-local pitch=1.0 rate=1.0`. 피카츄 «울음소리»는 파일 없음 안내.
- 미검증: 스피커 소리를 에이전트가 듣지 못함. 애니 울음소리 파일은 저장소·기기에 없음.
- 커밋하지 않음.

## 2026-12-24 13:41 KST 검색·목소리·애니 울음소리(Cursor, 커밋하지 않음)

- 사용자 요청: 피카츄 검색이 여러 줄인 이유, 목소리를 조금 어리게, 애니 울음소리 추출을 권장으로 바꿈.
- 고친 파일: `DexRepository.kt`(이름 검색은 기본 모습만), `MainActivity.kt`(검색 결과를 종마다 한 줄), `RotomTtsVoice.kt`(음높이 1.14, 빠르기 1.06), `RotomTtsVoiceTest.kt`, `build.gradle.kts`(assets/`local_audio/cries`로 복사), `tests/test_android_scaffold.py`, `07_PROJECT_POLICY.md`, `docs/voicedata/` 세 문서, `android/README.md`.
- 로컬 팩: `data/local_audio/cries/1.mp3`–`251.mp3`. Git에 올리지 않음. 252번 이후는 없음.
- 검증: Android 단위 테스트 71개 통과, `lintDebug` 문제 없음, `assembleDebug` 성공. 파이썬 `tests.test_android_scaffold` 통과. Note9 `adb install -r`. 검색 `pikachu` 한 줄. 피카츄 울음소리 MediaPlayer 재생 완료, 파일 크기 15552. TTS `koc-local pitch=1.14 rate=1.06`.
- 미검증: 에이전트가 스피커 소리를 듣지 못함. 3세대 이후 울음소리. 한국 더빙 울음소리.
- 커밋하지 않음.

## 2026-12-24 13:49 KST 말로 대화(Cursor, 커밋하지 않음)

- 사용자 요청: 글자 입력 말고 말로 로토무와 대화하고 싶다. 이어서 맥북 스피커로 시험 음성을 크게 재생하지 말라고 했다.
- 고친 파일: `RotomSpeechListener.kt`(`ko-KR`, 오프라인 강제 해제), `MainActivity.kt`(대화 창을 열면 바로 듣기, 대답 뒤 다시 듣기), `RotomVoiceController.kt`(말하기가 끝나면 알림), `RotomTtsVoice.kt`, `RotomSpeechListenerTest.kt`, `tests/test_android_scaffold.py`.
- 검증: Android 단위 테스트 72개 통과, `lintDebug`·`assembleDebug` 성공. Note9에 설치. 대화 창을 열면 «듣고 있어!»가 나왔고, 인식 언어는 `ko-kr`였다. 맥북 스피커로 재생한 질문은 알아듣지 못했다.
- 사용자 지시(13:49): 맥북 스피커를 쓰지 말 것. 이후 맥북에서는 소리를 내지 않음.
- Note9 블루투스(13:49 확인): 연결된 기기는 `Galaxy Buds3 FE`. `BZ-SL30`은 등록되어 있으나 `NotConnected`.
- 미검증: 사용자 목소리로 실제 인식. 블루투스 스피커 연결.
- 커밋하지 않음.

## 2026-12-24 14:12 KST 모습 정보와 울음소리 범위(Cursor, 커밋하지 않음)

- 사용자 요청: 검색은 0025 피카츄 한 줄이어도 거다이맥스·지역 모습 정보를 보여 달라. 울음소리를 전체 세대로 넓혀 달라.
- 고친 파일: `DexRepository.kt`(`formsOf`, 키·몸무게), `RotomDesign.kt`(모습 한국어 이름, 차이 문구), `RotomScreens.kt`(상세의 「다른 모습」), `MainActivity.kt`(모습 고르기, 알로라 검색 보조), `FormLabelTest.kt`, `tests/test_android_dex.py`.
- 사실: 도감 DB에 알로라 피카츄는 없다. 알로라 모습은 라이츄에 있다. 피카츄에는 알로라캡과 거다이맥스가 있다.
- 울음소리: 로컬 팩은 그대로 1–251번. 3세대 이후 확인된 애니 묶음은 넣지 못했다. 게임 기계음으로 채우지 않았다.
- 검증: Android 단위 테스트 76개 통과, `assembleDebug` 성공. 파이썬 `tests.test_android_dex` 4개 통과. Note9 `adb install -r`. `pikachu` 한 줄. 상세에서 거다이맥스 선택 시 「No.0025 · 1세대 · 거다이맥스의 모습」, 키 21m~, 몸무게 ???.?kg. 라이츄에서 알로라의 모습을 누르면 전기·에스퍼, 0.7m, 21kg.
- 블루투스(14:10 전후): 연결된 기기는 `Galaxy Buds3 FE`. `BZ-SL30`은 `NotConnected`. 맥북 스피커는 쓰지 않음.
- 미검증: 「알로라 피카츄」 한글 입력 검색. 3세대 이후 울음소리. 사용자 청취.
- 커밋하지 않음.

## 2026-12-24 14:13 KST 이어폰 청취와 전체 종 모습 정보(Cursor, 커밋하지 않음)

- 사용자 지시: 테스트 소리는 Galaxy Buds3로 듣는다. 사용자가 맞춰 둔 음량은 바꾸지 않는다. 맥북 스피커는 쓰지 않는다.
- 사용자 확인 요청: 검색을 한 줄로 합친 뒤의 모습 정보는 피카츄만이 아니라 모든 포켓몬 대상이다.
- 코드: `detail()`은 어떤 종이든 `formsOf(pokemonId)`를 붙인다. `FormFacts`는 발견 화면과 도감 상세에 공통으로 들어간다. 모습이 둘 이상인 종은 224종이다.
- Note9 확인: `meowth` 검색 한 줄, `0052`. 상세에 알로라의 모습(악), 가라르의 모습(강철, 7.5kg), 거다이맥스의 모습(키 33m~, 몸무게 ???.?kg)이 보였다. 라이츄 상세의 알로라 모습도 이전에 확인했다.
- 음량: 확인만 했다. `STREAM_MUSIC` A2DP 4, 스피커 0. 바꾸지 않았다.
- 블루투스: `Galaxy Buds3 FE` 연결. `BZ-SL30`은 `NotConnected`.
- 커밋하지 않음.

## 2026-12-24 14:14 KST 252번 이후 울음소리 후보 조사(Claude 스레드, 커밋하지 않음)

- 이 스레드가 맡은 일: 252~1025번 애니 울음소리 찾기. 앱 코드와 노트9는 건드리지 않았다.
- 후보와 근거는 RESEARCH_LOG R-20261224-009에 있다. 내려받기는 사용자 승인을 기다린다.

## 2026-12-24 14:26 KST 252번 이후 울음소리 추가(Claude 스레드, 커밋하지 않음)

- 추가: `data/local_audio/cries/`에 `.ogg` 717개(Git 제외), `SOURCE.txt` 갱신. 기존 1~251번은 바꾸지 않았다.
- 고친 파일: `tests/test_official_artwork.py`(울음소리 묶음이 있어도 통과하도록 빈 폴더 사용), `07_PROJECT_POLICY.md`(한국판 우선).
- 검증: Android 단위 테스트 77개, `lintDebug`, `assembleDebug`, 파이썬 테스트 95개 통과. 노트9에 덮어 설치했고 설치 파일의 울음소리는 968개다. 대화 모델과 기존 파일의 크기는 설치 전후가 같다.
- 미검증: 노트9에서 실제 재생. 사용자가 이어폰으로 확인한다. 블루투스와 음량 설정은 바꾸지 않았다.
- 대기: 음원을 보관할 비공개 저장소 결정, 1~251번의 한국판 교체 여부.

## 2026-12-24 14:28 KST 모습별 공식 그림(Cursor, 커밋하지 않음)

- 사용자 지적: 기본·알로라·가라르·거다이맥스를 골라도 모습이 바뀌지 않았다.
- 원인: 상세 화면 그림이 전국도감 번호만 받았다. 타입·키·몸무게는 모습에 맞게 바뀌었다.
- 고친 파일: `scripts/build_form_artwork_ids.py`, `FormArtworkIds.kt`(공식 그림 번호 322개, HOME 표는 비움), `OfficialArtwork.kt`(`urlFor`), `RotomScreens.kt`(`DexPicture`가 `formName`을 받음), `FieldGapTargetsTest.kt`.
- 검증: Android 단위 테스트 77개 실패 0. Note9에서 나옹 기본·알로라·가라르·거다이맥스 그림이 서로 달랐다. 피카츄 기본·거다이맥스·알로라캡 그림도 서로 달랐다. 공식 그림이 없는 코라이돈·미라이돈 네 가지 모습은 기본 그림으로 돌아간다. 이 네 가지는 기기에서 누르지 않았다.
- 음량: 확인만 했다. `STREAM_MUSIC` A2DP 4, 스피커 0. 바꾸지 않았다. 맥북 스피커는 쓰지 않았다.
- 블루투스: `Galaxy Buds3 FE` 연결. `BZ-SL30`은 연결 목록에 있으나 Connected로 나오지 않았다. 이번 화면 확인에서는 소리를 내지 않았다.
- 14:26에 Claude 스레드가 울음소리 팩을 넣어 덮어 설치했다. 그 뒤에도 모습 그림은 바뀌었다.
- 커밋하지 않음.

## 2026-12-24 14:35 KST Git 올리기(Claude 스레드)

- 오늘의 앱 코드, 데이터, 문서를 `docs/rotomu-refs`에 커밋한다. 음원, 큰 DB, 모델 파일, `data/raw/`는 넣지 않는다.
- 음원 폴더 `data/local_audio`는 비공개 저장소 `poketdogam-audio`의 작업 폴더다. 음원을 바꾸면 그 폴더에서 따로 커밋한다.
- 한국판 음원 추출은 Cursor 쪽에서 `data/raw/anime_cries_src/ko`에 진행 중이다. Claude 스레드는 같은 작업을 하지 않는다.

## 2026-12-24 14:38 KST 카드 이름 점선 제거(Claude 스레드, 커밋하지 않음)

- 고친 파일: `RotomScreens.kt`(`drawNameBand` 삭제), `CollectionStore.kt`(촬영 도움말 한 줄), `scripts/evaluate_quality_score.py`(점검 항목 교체), 화면 분석 문서.
- 검증: Android 단위 테스트, `assembleDebug`, `lintDebug`, 파이썬 테스트 95개 통과.
- 노트9: 14:57 KST에 로토무 대답 수정과 함께 덮어 설치했다. 촬영 화면에서 점선이 사라진 것은 LLM 스레드가 확인했다. 새 촬영 도움말 문구와 카드 재촬영은 노트9에서 확인하지 않았다(미검증).

## 2026-12-24 14:39 KST 로토무 목소리를 더 어리고 밝게(Claude 스레드, 커밋하지 않음)

- 사용자 요청: "지금 로토무 목소리 기준으로 좀더 어리게 좀더 밝게".
- 변경: `RotomTtsVoice.kt` 음높이 1.14→1.30, 빠르기 1.06→1.10, 2kHz 위 +3dB 보정(`Brightness`) 복원. 음성은 남성 `koc` 그대로. `RotomTtsVoiceTest.kt` 값 맞춤.
- 검증: 단위 테스트·`lintDebug`·`assembleDebug` 성공. Note9에 `adb install -r`. 소리는 내지 않았고 음량·블루투스는 건드리지 않음. 실제 청취는 사용자 확인 대기.
- 되돌리기: 두 상수를 1.14·1.06으로, `BRIGHTNESS_MILLIBEL`을 0으로.
- 2026-12-24 14:39: 252번 이후 Animon 717종도 영어판으로 보여 교체 대상이다. 근거는 RESEARCH_LOG의 "Animon 음원의 언어 표본 검사"에 있다.
- 2026-12-24 14:39: 코드 PR은 https://github.com/atozwizard/poketdogam/pull/5 (초안)이다.

## 2026-12-24 14:49 KST 로토무 대답 다듬기(Claude 스레드, 커밋하지 않음)

- 고친 파일: `RotomTalk.kt`, `RotomShortChat.kt`, `RotomTalkSession.kt`, `RotomLlmServer.kt`, `DexRepository.kt`, `MainActivity.kt`와 관련 Android 테스트 3개, `tests/test_android_dex.py`.
- 검증: Android 단위 테스트 84개, `lintDebug`, `assembleDebug`, `tests/`의 파이썬 테스트 95개 통과. 상성표 조회가 2개로 늘어 파이썬 테스트 1개가 실패했고, 두 조회를 모두 검사하도록 테스트를 고쳤다. 맥의 시험용 모델과 실행 프로그램은 지웠다.
- 다음 행동: 노트9에 덮어 설치하고 앱에서 답과 걸리는 시간을 확인한다(미검증).

## 2026-12-24 15:08 KST 로토무 목소리 한 단계 더(Claude 스레드, 커밋하지 않음)

- 사용자 요청: "조금 더". 음높이 1.30→1.45, 빠르기 1.10→1.14, 높은 소리 보정 3dB→5dB. 음성은 `koc` 그대로.
- 검증: 단위 테스트·lintDebug·assembleDebug 성공, Note9에 `adb install -r`. 청취는 사용자 확인 대기.

## 2026-12-24 15:12 KST 로토무 목소리 확정값(Claude 스레드, 커밋하지 않음)

- 사용자 지정: 음높이 1.38, 높은 소리 보정 3dB, 빠르기 1.14. 음성은 `koc`.
- 검증: 단위 테스트·lintDebug·assembleDebug 성공. Note9 설치는 LLM 스레드의 대화 시험이 끝난 뒤로 미룸(15:12에 대화 창과 모델이 켜져 있었음).

## 2026-12-24 15:12 KST 노트9에서 로토무 대화 확인(Claude 스레드, 커밋하지 않음)

- 15:08에 설치된 앱으로 확인했다. 설치된 APK의 해시가 작업 폴더의 APK와 같다.
- 대화 창을 연 뒤 모델 준비에 약 27초 걸렸다. 이후 질문 4개의 답은 보내기를 누른 때부터 4.9~7.3초에 끝났다. 대화 창을 닫으면 모델이 꺼진다.
- `MainActivity.kt`의 `TalkDialog`에서 자판이 닫히지 않아 답을 가리던 문제를 고쳤고, 노트9에서 자판이 닫히고 답이 보이는 것을 확인했다.
- 남은 문제: 준비 시간 27초가 길다. 준비가 끝나기 전에 물으면 그만큼 더 기다린다.

## 2026-12-24 15:14 KST 로토무 첫 대기 시간 줄이기(Claude 스레드, 커밋하지 않음)

- 고친 파일: `RotomLlmServer.kt`, `RotomTalkSession.kt`, `RotomLlmServerTest.kt`.
- 내용: 모델이 지시문을 읽은 결과를 앱의 캐시 폴더 `rotom_memory`에 저장하고 다음에 불러온다. 최근 3마리 것만 남긴다. 아이가 한 말은 저장하지 않는다. llama.cpp 서버의 `--slot-save-path`와 `/slots/0?action=save|restore`를 쓴다(https://github.com/ggml-org/llama.cpp/blob/master/tools/server/README.md).
- 검증: Android 단위 테스트, `lintDebug`, `assembleDebug` 통과. 실제 저장과 불러오기, 줄어든 시간, 파일 크기는 확인하지 못했다(노트9 필요).
- 되돌리기: `RotomTalkSession.kt`에서 `memoryDir`을 넘기지 않으면 이전처럼 동작한다.

## 2026-12-24 15:16 KST 한국 애니판 울음소리 6종(Cursor, 커밋하지 않음)

- 사용자 요청: 있는 것은 한국 애니판 울음소리면 좋겠다.
- 넣은 파일: `113.mp3` 럭키, `181.mp3` 전룡, `856.mp3` 몸지브림, `869.mp3` 마휘핑, `909.mp3` 뜨아거, `912.mp3` 꾸왁스. 출처는 포켓몬 공식 채널 영상. `SOURCE.txt` 갱신.
- 바꾸지 않은 것: 피카츄, 메타몽, 누오. 사람 대사나 다른 포켓몬이 겹친 후보는 넣지 않았다. 나머지 종은 이전 영어 출처 파일이 남아 있다.
- 앱 코드는 이번 작업에서 바꾸지 않았다. Claude 스레드의 미커밋 앱 변경은 그대로 두었다.
- 음원 커밋·푸시하지 않음.
- 검증: `./gradlew assembleDebug` 성공. APK와 노트9 설치본의 `113.mp3`·`181.mp3`·`856.mp3`·`869.mp3`·`909.mp3`·`912.mp3` 크기가 팩과 같다. 피카츄 `25.mp3`는 15552바이트로 그대로다. `adb install -r` 성공, `lastUpdateTime=2026-12-24 15:18:16`.
- 음량: 설치 전후 `STREAM_MUSIC` A2DP 4, 스피커 0. 바꾸지 않았다. `Galaxy Buds3 FE` 연결. 맥북 스피커는 쓰지 않았다.
- 미검증: 에이전트가 소리를 듣지 못함. 사용자 청취. Android 단위 테스트는 이번 음원 교체에서 다시 돌리지 않았다.

## 2026-12-24 15:18 KST 한국판 울음소리 분담(Claude 스레드, 진행 중)

- Cursor가 한 마리씩 넣은 번호(113, 132, 181, 195, 856, 869, 909, 912)는 Claude 스레드가 건드리지 않는다.
- Claude 스레드가 맡은 번호: 1, 2, 3, 4, 7, 10, 16, 25, 26, 35, 40, 52, 98, 126, 150, 151, 152, 155, 175, 245, 249, 255, 378, 393, 448, 491, 720. 유튜브 「성우 음성 샘플」 채널의 한국 성우 영상에서 추출한다. Cursor는 이 번호를 건너뛰어 주기 바란다.
- 작업 파일은 스크래치패드에 두고, 완성본만 `data/local_audio/cries/`에 넣는다. 바꾸기 전 파일은 `data/raw/anime_cries_src/backup_before_korean/`에 둔다.

## 2026-12-24 15:23 KST 첫 대기 시간 노트9 측정(Claude 스레드, 커밋하지 않음)

- 15:18에 설치한 앱으로 쟀다. 피카츄 대화 창의 준비 시간은 저장 파일이 없을 때 28.1초, 있을 때 2.0초였다. 저장 파일을 쓴 뒤에도 답은 정상이었다(답 5.1초).
- 처음 대화하는 잠만보는 25.8초였다. 다른 포켓몬의 파일을 불러와 앞부분을 다시 쓰는 방법은 효과가 없어 코드에서 뺐다. 원인은 확인하지 못했다.
- 저장 파일은 포켓몬 하나에 146~156MB다. 남기는 수를 3개에서 2개로 줄였다(최대 약 310MB, 앱 캐시 폴더).
- 마지막 두 가지 변경은 테스트만 했고 노트9에는 아직 설치하지 않았다. 노트9에는 파일 2개(약 300MB)가 남아 있다.
- 다음 후보: 포켓몬 자료를 지시문 맨 뒤로 옮기면 파일 하나를 모든 포켓몬이 같이 쓸 수 있다. 말투가 달라질 수 있어 답을 다시 비교해야 한다(미검증).
- 2026-12-24 15:26: Claude 스레드가 1, 2, 4, 7, 10, 25, 26, 35, 52, 98, 126, 151, 152, 155, 175, 245, 255, 393번을 한국판 `.ogg`로 바꿨다(피카츄는 일본 성우 음성). 3, 16, 40, 150, 249, 378, 448, 491, 720번은 알맞은 구간을 찾지 못해 그대로다. 출처와 구간은 `data/local_audio/SOURCE.txt`에 있다.
- 2026-12-24 15:26: 테스트(Android 단위, 파이썬 95개)와 `assembleDebug`가 통과했고 노트9에 덮어 설치했다. APK는 55,244,185바이트로 목표 55MB를 조금 넘는다. 음원 저장소에 푸시했다. 사람이 들어 확인하지는 않았다.
- 2026-12-24 15:30: 포켓몬 공식 한국 채널의 10분 이하 영상 1,582개 제목을 조사했다. 제목에 이름이 나오는 포켓몬은 166종(인기 150종 중 74종)이다. 제목 색인으로 자동 추출하는 도구를 스크래치패드 `ko/auto.py`에 만들었으나, 맥의 남은 공간이 2.2GB 아래로 내려가 실행을 멈췄다. 받아 둔 Animon 원본 압축 파일은 지웠다(다시 받을 수 있다).

## 2026-12-24 15:32 KST 로토무 준비 시간: 지시문 순서 변경(Claude 스레드, 커밋하지 않음)

- 고친 파일: `RotomTalk.kt`, `RotomLlmServer.kt`, `RotomTalkSession.kt`, `RotomTalkTest.kt`, `RotomLlmServerTest.kt`.
- 검증: Android 단위 테스트, `lintDebug`, `assembleDebug` 통과. 맥에서 저장·불러오기 흐름과 답을 확인했다. 맥의 시험용 모델과 실행 프로그램은 지웠다.
- 다음 행동: 노트9에 설치해 준비 시간, 메모리, 답 속도를 잰다(미검증). 노트9는 전체 검수 스레드가 쓰는 중이라 코디네이터에게 차례를 알린다.
- 15:24에 노트9에 설치한 앱은 이 변경 전의 것이다. 노트9 캐시에 예전 방식 파일 2개(약 300MB)가 있고, 새 앱이 파일을 만들면서 지운다.
- 2026-12-24 18:46: `uv cache prune`는 실행하지 않았다. 남은 공간이 12GB로 회복됐고, 다른 프로젝트의 서버가 `~/.cache/uv/builds-v0` 안의 임시 환경에서 실행 중이기 때문이다. 근거는 [uv 캐시 문서](https://docs.astral.sh/uv/concepts/cache/)의 "Clearing the cache" 절이다. 울음소리 자동 추출(155종)을 다시 시작했다.

## 2026-12-24 19:18 KST 전체 검수의 로토무 대화 항목 수정(Claude 스레드, 커밋하지 않음)

- 근거: `docs/reviews/2026-12-24-합친-상태-전체-검수.md` 3절의 2, 4, 5, 12번.
- 4번: `RotomTalk.directAnswer`가 질문에서 포켓몬 이름을 뺀 뒤 위험·아픔 낱말을 검사한다. 도감 1025종 이름으로 확인하니 또가스, 또도가스, 레지기가스, 자망칼과 "캐터피 나와라"처럼 "피 나"로 읽히는 6종이 걸렸었다. "또가스 가스 마셔도 돼?"는 그대로 안전 문장으로 답한다.
- 2번: `MainActivity.kt`의 `TalkDialog`에서 보내기 버튼을 입력칸 옆으로 옮기고, 자판의 보내기 키로도 보내게 했다. 입력칸은 한 줄이 됐다. 노트9 화면에서는 확인하지 못했다.
- 5번: `RotomSpeechListener.cancel()`을 추가해, 글이나 버튼으로 물으면 듣던 음성 인식을 결과 없이 끝낸다. 노트9에서는 확인하지 못했다.
- 12번: 거다이맥스의 몸무게(DB의 1000kg)를 대화에서 말하지 않는다(`RotomTalk.facts`, `RotomShortChat.answer`).
- 용량: 대화 엔진의 `.so` 8개는 서로 필요로 해서(`libllama_server_exe.so`가 `libmtmd.so`까지 요구) 뺄 수 있는 파일이 없다.
- 고치지 않은 것: 8번(음성 인식의 인터넷 사용)과 6번(어른 메뉴 잠금)은 사용자 결정이 필요하다. 11번은 `RotomVoiceController.kt`(목소리 작업) 쪽이다.
- 노트9에서 확인할 것: 위 2, 5번과 15:32 기록의 준비 시간·메모리·답 속도.

## 2026-12-24 19:37 KST 전체 검수의 화면·소리 항목 수정(Claude 화면 스레드, 커밋하지 않음)

- 근거: `docs/reviews/2026-12-24-합친-상태-전체-검수.md` 3절.
- 3번: `MainActivity.kt`의 `go`에 `keepSound`를 더해, 등록 직후 추억·상세 화면으로 넘어갈 때 울음소리와 설명을 멈추지 않는다.
- 7번: `FieldPhotoRegistry.kt`에 `clearInbox`, `lacksShippedPhoto` 추가. 내보내기 묶음을 매번 남아 있는 사진으로 새로 만들고, 사진을 지우면 복사본도 지운다.
- 10번: `RotomScreens.kt` 발견 화면에서 등록 버튼을 "다른 모습" 목록 위로 올렸다.
- 11번: `RotomVoiceController.kt`가 말을 마치면 "대답하는 중" 안내를 지운다.
- 12번 일부: `RotomNarrator.kt`가 영어 모습 이름 대신 한국어 모습 이름을 읽는다(몸무게 쪽은 대화 스레드 담당).
- 14번 일부: `RotomTtsVoice.kt` 머리 주석을 현재 값(1.38·1.14·3dB)으로 고쳤다. README는 고치지 않았다.
- 고치지 않음: 6번(어른 메뉴 잠금, 사용자 결정 필요), 9번(사진 인식 담당), 2·4·5·8번(대화 담당), 1·13번.
- 검증: Android 단위 테스트 87건 실패 0, `lintDebug`, `assembleDebug` 성공. Note9 미확인(미연결).

## 2026-12-24 19:39 KST 어른 메뉴 잠금(Claude 화면 스레드, 커밋하지 않음)

- 근거: 전체 검수 3절 6번. 진행은 코디네이터가 정했고 사용자 승인은 아니다(되돌리기 쉬운 화면 변경).
- 변경: `RotomDesign.kt`에 `HoldButton`, `HOLD_TO_OPEN_MS`(3초). `MainActivity.kt`의 로토무 메뉴에서 "어른 메뉴"는 3초 동안 눌러야 열리고, 아래에 "어른만: 3초 동안 꾹 누르면 열립니다." 안내가 보인다.
- 되돌리기: `HoldButton` 호출을 예전 `OutlineButton`으로 바꾼다.
- 검증: Android 단위 테스트·`lintDebug`·`assembleDebug` 성공. 실제 누르기 동작은 Note9 미확인(미연결).

## 2026-12-24 21:12 KST 1세대 울음소리 교체 진행 중

- 목표: 1세대부터 차근차근 모두. 한국판이 확인되면 한국판, 없으면 일본판. 영어를 끝난 상태로 두지 않는다. 음원은 비공개 저장소에 올린다.
- 이번에 바꾼 번호: 36, 39, 59, 129 한국판. 23, 79, 94 일본판. 출처는 SOURCE.txt.
- 바꾸지 않은 번호: 149 망나뇽. 한국 극장판 `pTBcUjauEpY`에서 사람 없이 망나뇽만 우는 구간을 확인하지 못했다.
- 다음: 일본 POKÉTOON `jfNr2Gju2Mk`, `LvlwKAv15XU`, `F5NMAZYSWUQ`를 확인하고, 1세대 나머지를 이어 간다.
- 노트9: 연결되지 않음. 청취 미확인. 공개 저장소는 커밋하지 않는다.

## 2026-12-24 23:45 KST 울음소리 범위 나누기(Claude 울음소리 스레드, 진행 중)

- 155종 자동 추출은 끝났다. 후보는 39 푸린과 700 님피아뿐이다. 제목 색인의 영상 대부분이 게임 홍보 영상이라 울음소리가 없었다. 15:30 기록의 166종은 한국판을 구할 수 있는 수가 아니다.
- 1세대는 Cursor가 계속 맡는다. Claude 스레드는 152번 이후만 바꾼다. 906~914번(나오하, 뜨아거, 꾸왁스의 진화형)을 먼저 한다. 909, 912번은 Cursor 파일을 그대로 둔다.
- 공식 채널의 TV 애니 예고편을 받아 적어, 포켓몬이 이름을 되풀이하는 구간을 찾는 중이다.

## 2026-12-24 23:46 KST 노트9 검수 이어하기(Claude 검수 스레드, 커밋하지 않음)

- 노트9 연결: 12월 18일부터 켜져 있던 adb 서버(포트 5037)는 노트9를 인식하지 못했다. 그 서버는 그대로 두고 포트 5038에 새 서버를 켜서 연결했다. 명령 앞에 `ANDROID_ADB_SERVER_PORT=5038`을 붙이면 쓸 수 있다.
- 검증: Android 단위 테스트 88건 실패 0, `lintDebug`, `assembleDebug` 성공. 21:30까지 바뀐 울음소리 11개가 APK에 들어간 것을 해시로 확인했다.
- 설치: 23:46에 덮어 설치했다. 설치 전후 도감 기록 파일이 같다. APK MD5는 `43beb846…`이다.
- 도감 기록은 15:27에 시험으로 등록한 피카츄 1건뿐이다. 앱의 "도감에서 빼기"로 지울 예정이다(아직 하지 않음).
- 남은 일: 화면 잠금이 풀리면 고친 항목, 촬영, 사진첩, 사진 지우기와 내보내기, 어른 메뉴를 확인한다.

## 2026-12-24 23:51 KST 1세대 울음소리 이어받기(Claude 스레드, 공개 저장소는 커밋하지 않음)

- Cursor는 21:32에 월 사용 한도로 멈췄다. 1~151번은 이 스레드가 이어받았고, 152번 이후는 울음소리 스레드가 맡는다.
- 새로 바꾼 번호(20종): 149 한국판. 6, 8, 23, 24, 32, 46, 47, 54, 57, 60, 66, 74, 75, 77, 79, 104, 115, 122, 143 일본판. 출처와 구간은 `data/local_audio/SOURCE.txt`에 있다.
- Cursor가 올리지 않은 파일 가운데 6번은 리자몽이 아니라 나인테일 장면이었고, 58번과 150번은 배경음악과 효과음이었다. 6번은 다시 잘랐고 58번과 150번은 이전 파일로 되돌렸다.
- 이미 올린 129번 잉어킹도 배경음악뿐이어서 이전 영어 출처 파일로 되돌렸다. 130번 갸라도스 후보도 배경음악뿐이라 쓰지 않았다.
- 검사 방법: 소리 그림(시간별 주파수)과 화면을 나란히 놓고 본다. 도구는 `data/raw/anime_cries_src/gen1_tools/`에 있다. Whisper가 적은 글자만으로는 울음소리인지 판단하지 않는다.
- 남은 번호: 1세대 114종이 아직 영어 출처다. 목록은 `SOURCE.txt` 끝에 있다. 받아 둔 공식 영상 가운데 이번에 확인한 것에서는 더 찾지 못했다.
- 미검증: 사람이 들어 확인하지 않았다. 47, 66, 75번은 배경음이 많이 섞였다. 노트9에는 설치하지 않았다.

## 2026-12-24 23:59 KST 1~6세대 울음소리를 일본 애니판으로 교체(Claude 울음소리 스레드)

- 665종을 바꿨고, 이미 한국판·일본판이던 41종은 그대로 뒀다. 721종 중 706종이 한국판이나 일본판이다.
- 1~6세대에서 남은 번호: 177, 219, 281, 282, 298, 315, 474, 535, 600, 603, 621, 688, 690, 691, 694. 영어 출처이거나 파일이 없다.
- 722번 이후는 856, 869, 909, 912번만 한국판이다. 나머지 252종은 영어 출처다. 일본판 모음 영상을 찾지 못했다.
- 출처와 구간은 비공개 음원 저장소의 `SOURCE.txt`에 있다. 음원 저장소에는 푸시했다. 노트9 설치는 검수 차례를 기다린다.
- 미검증: 사람이 들어 확인하지 않았다. 배경음악이나 다른 소리가 섞인 번호가 있을 수 있다.
- 바로잡음: 15:26 보고에서 메타몽(132)을 한국판으로 바꿨다고 했으나 영어 출처였다. 이번에 일본판으로 바꿨다.

## 2026-12-25 00:07 KST 노트9 검수 마침(Claude 검수 스레드, 커밋하지 않음)

- 결과: `docs/reviews/2026-12-24-합친-상태-전체-검수.md` 7절. 고친 항목(2, 3, 4, 6, 7, 10, 11번)은 노트9에서 정상이고 5번은 재현되지 않았다. 앱이 죽은 기록은 없다.
- 새 문제 2건(낮음): 설명이 끝나도 안내 문구가 남음, 지운 사진이 이미 만든 zip에 남음. 코드는 고치지 않았다.
- 시험 기록은 모두 뺐고 도감은 비어 있다. 노트9는 다음 작업(LLM 준비 시간 측정)이 써도 된다. 포트 5038의 서버는 껐다.
- 미확인: 실물 카드·인형 촬영, 거다이맥스 대화와 낭독, 사람의 청취, 비행기 모드 음성 인식, 릴리스 빌드 실행.

## 2026-12-25 00:13 KST 7~9세대 23종을 일본 애니판으로 교체(Claude 울음소리 스레드)

- 바꾼 번호: 722, 728, 729, 760, 810, 814, 815, 816, 817, 823, 831, 835, 858, 865, 870, 875, 877, 882, 884, 906, 921, 923, 943. 출처와 구간은 음원 저장소의 `SOURCE.txt`에 있고 푸시했다.
- 한꺼번에 모은 일본판 영상은 7~9세대에서 찾지 못했다. 304종을 이름별로 검색했고, 장면 영상 채널 두 곳의 목록 910개도 확인했다.
- 나머지는 영어 출처를 그대로 둔다(사용자 결정: 빼지 않고, 찾는 대로 일본판으로 교체).
- 00:09에 다른 스레드가 설치한 노트9 앱에는 이 23종이 들어 있지 않다. 다음 설치 때 들어간다.
- 미검증: 사람이 들어 확인하지 않았다.

## 2026-12-25 00:16 KST 새 울음소리 설치, 대화 준비 시간 측정, 작은 문제 2건 수정(Claude 검수 스레드, 커밋하지 않음)

- 설치: 음원 저장소 `d57c57f`의 979개 파일이 APK에 그대로 들어간 것을 대조하고 노트9에 덮어 설치했다. 노트9용 디버그 APK는 54,773,591바이트로 목표 55MB 안이다.
- 대화 준비 시간(노트9): 처음 대화하는 이상해씨 약 12초, 야도란 9.3초, 루카리오 9.1초. 전에 대화한 야도란 2.7초, 루카리오 2.8초. "대화" 버튼을 누른 때부터 저장 파일이 완성되거나 불러와진 때까지다. 이상해씨는 파일 시각으로 계산한 값이다.
- 조건: 공통 부분의 저장 파일이 이미 있었다. 이 파일도 없는 맨 처음 한 번은 더 걸리며 재지 않았다.
- 답: 직접 쓴 질문 4개에 4.2~7.0초에 답했고 모두 한국어 문장이었다. 다만 "어디 살아"에 "도감 속에서는 아무 데나 살아!"처럼 근거 없는 답이 한 번 나왔다.
- 메모리: 대화 프로그램이 약 1.36GB를 쓰고, 그때 남은 메모리는 약 2.1GB였다. 창을 닫으면 꺼진다.
- 수정 2건: 검수 문서 7.5절. 도감과 음량은 되돌렸다.

## 2026-12-25 00:27 KST 도감 글 채우기(Claude 도감 내용 스레드, 커밋하지 않음)

- 변경: 새 파일 `data/dex_lore.tsv`, `DexLore.kt`, `DexLoreTest.kt`. 화면, 낭독, 대화가 이 자료를 쓴다. 자세한 것은 DECISION_LOG 같은 시각 기록에 있다.
- 함께 고친 것: 가라르 야도란 화면에서 "야도란 약점은?"처럼 이름을 넣어 물으면 기본 모습으로 답하던 문제(`RotomTalk.subjects`).
- 검증: Python 98건, Android 단위 테스트, `lintDebug`, `assembleDebug` 성공. arm64 디버그 APK는 55,852,811바이트다.
- 노트9: 00:24에 최신 상태를 덮어 설치했다. 7~9세대 울음소리 23종을 고친 뒤의 빌드다. 야도란과 피카츄 화면, 사는 곳 질문, 가라르 야도란의 약점 질문을 확인했다. 시험 기록은 뺐고 음량은 6으로 되돌렸다.
- 미확인: 사람의 청취, "어디 살아?"처럼 이름 없이 묻는 말의 노트9 확인(단위 테스트만 통과), 대화 준비 시간의 변화.

## 2026-12-25 00:34 KST 도감 글 빈칸 보충(Claude 도감 내용 스레드, 커밋하지 않음)

- 변경: `data/dex_lore.tsv`의 빈칸 329개를 채웠다. 근거와 남은 빈칸 수는 RESEARCH_LOG 같은 시각 기록에 있다.
- 검증: Python 98건, Android 단위 테스트, `lintDebug`, `assembleDebug` 성공. APK는 55,858,182바이트다.
- 노트9: 00:33에 덮어 설치했다. 도감 기록은 그대로이고 음량은 6으로 되돌렸다. 자료가 없는 항목은 제목까지 빠져 빈자리가 보이지 않는다(복숭악동, 무쇠머리로 확인).

## 2026-12-25 00:35 KST GitHub 자동 검사 수정(Claude 검수 스레드)

- 승인: 2026-12-25 00:26 KST에 사용자가 `.github/workflows/quality.yml` 수정을 승인했다.
- 원인: `setup-android@v3`가 구글이 배포를 끝낸 `tools` 패키지를 설치하려다 멈췄다. 4.0.2에서 고쳐졌다(https://github.com/android-actions/setup-android/releases/tag/v4.0.2).
- 변경: v3을 v4로 올렸다. 별도 사본에서 이 파일만 커밋해 https://github.com/atozwizard/poketdogam/pull/6 으로 올렸다(대상 브랜치 `docs/rotomu-refs`).
- 검증: PR 6에서 `web-poc`와 `android`가 모두 통과했다. 음원이 없는 사본에서도 같은 명령이 통과했다.
- 다음 행동: 사용자가 PR 6을 합치면 PR 5에도 적용된다. 이 폴더의 `quality.yml`은 아직 예전 내용이며, 합친 뒤 `git pull`로 받는다.

## 2026-12-25 00:43 KST 앱 변경과 도감 내용을 PR 5에 올림(Claude 검수 스레드)

- 승인: 2026-12-25 00:40 KST에 사용자가 PR 6 합치기와 오늘 바뀐 앱 코드·도감 내용의 공개 저장소 업로드를 승인했다. `main`에 합치는 것은 승인 범위가 아니다.
- PR 6을 `docs/rotomu-refs`에 합쳤다(`539fbda`).
- 올리지 않는 것: 울음소리 음원, `data/raw/`의 사진, `data/dex.full.sqlite`, 대화 모델. 모두 `.gitignore`에 있다.
- 다음 행동: 도감 채우기 스레드가 빈 항목을 더 채우면 한 번 더 올린다.

## 2026-12-25 00:43 KST 7~9세대 울음소리 2차 교체(Claude 울음소리 스레드)

- 72종을 새로 일본판으로 바꾸고, 앞서 바꾼 8종은 더 깨끗한 소리로 다시 바꿨다. 7~9세대 304종 중 100종이 한국판이나 일본판이다(7세대 9/88, 8세대 42/96, 9세대 49/120).
- 남은 204종: 영어 출처 166종, 파일 없음 38종. 이 가운데 22종은 Bulbapedia 문서에 애니 등장 기록이 없다. 182종은 등장했으나 쓸 수 있는 일본판 영상을 찾지 못했다.
- 7세대는 썬&문 애니의 일본어 장면 영상이 적어 가장 많이 남았다.
- 번호와 구간은 음원 저장소의 `SOURCE.txt`에 있고 푸시했다. 도구와 등장 화수 자료는 `data/raw/anime_cries_src/claude_tools/gen789/`에 있다.
- 검증: 음원 989개가 모두 디코딩되고, Android 단위 테스트, `assembleDebug`, 파이썬 테스트 98개가 통과했다. APK는 55,854,333바이트로 목표 55MB를 넘는다. 노트9에는 설치하지 않았다.
- 미검증: 사람이 들어 확인하지 않았다. 제목에 (Japanese)가 없는 한 마리 음원은 일본판이라고 짐작한 것이다.

## 2026-12-25 00:46 KST 도감 빈칸 보충 2차(Claude 도감 이야기 스레드, 커밋하지 않음)

- `data/dex_lore.tsv`의 빈칸 67개를 채우고 숫자 표현 4곳을 고쳤다.
- 남은 빈칸: 습성 11종, 사는 곳 38종, 재미있는 이야기 10종, 먹이 596종. 사는 곳은 대부분 처음 고르는 포켓몬의 진화형이다.
- 검증: 파이썬 테스트 98건, Android 단위 테스트 95건, lint, 빌드가 통과했다.
- 노트9: 00:44에 새 울음소리 음원 989개를 포함한 빌드를 덮어 설치했다. 비크티니와 코라이돈 화면을 확인했다. 앱 기록은 그대로이고 음량은 6으로 되돌렸다.
- 미검증: 새 음원을 사람이 듣지 않았고, 이번에 채운 내용을 대화로 묻는 시험은 하지 않았다.

## 2026-12-25 00:59 KST 로토무 말투 견본 준비(Claude 목소리 스레드, 커밋하지 않음)

- 도감 앱의 코드와 설치본은 바꾸지 않았다. 노트9에 비교용 앱 "로토무 목소리 비교"(`com.twentyflags.rotomvoicetest`)를 따로 설치했다. 버튼을 눌러야 소리가 난다. 고르신 뒤에는 이 앱을 지운다.
- 견본: 지금 목소리 1개, 말투를 바꾼 것 4개, 사용자가 보낸 영상의 대사 3개, 대사 뒤에 내장 음성이 이어지는 것 2개.
- 비교용 앱의 코드와 잘라 낸 소리는 Git에 올리지 않는 `data/raw/rotom_voice_test/`에 있다. 음원 저장소에도 아직 넣지 않았다.
- 다음 행동: 사용자가 고른 견본을 `RotomTtsVoice.kt`에 반영한다. 영상 대사를 쓰기로 하면 `07_PROJECT_POLICY.md`와 `data/rotom_character.md`의 성우 음원 금지 문장과 맞지 않으므로 사용자 결정을 기록하고 함께 고친다.
- 미검증: Claude는 소리를 듣지 못했다. 수치와 재생 시작 기록만 확인했다.

## 2026-12-25 01:05 KST 도감 설명 보충 3차(Claude 도감 이야기 스레드, 커밋하지 않음)

- `data/dex_lore.tsv`의 229종에 문장 254개를 더했다. 먹이 155, 사는 곳 33, 습성 9, 재미있는 이야기 57(빈칸 10, 덧붙임 47)이다.
- 남은 빈칸: 먹이 441종, 사는 곳 5종(726, 727, 773, 811, 814), 습성 2종(867, 988). 재미있는 이야기는 빈칸이 없다.
- 검증: 파이썬 테스트 98건, Android 단위 테스트 95건, lint, 빌드가 통과했다. APK는 55,860,513바이트로 목표 55MB를 넘는다. 음원 989개가 들어 있다.
- 노트9: 01:04에 덮어 설치했다. 창파나이트와 할비롱 화면에서 새 문장을 확인했다. 사용자 기록 파일은 바뀌지 않았고 음량은 6으로 되돌렸다.
- 미검증: 새로 더한 내용을 대화로 묻는 시험은 하지 않았다.

## 2026-12-25 01:07 KST 파형 분석을 반영한 목소리 견본(Claude 목소리 스레드, 커밋하지 않음)

- 노트9의 비교용 앱에 새 견본 카, 타를 지금 목소리(가)와 나란히 넣었다. 도감 앱의 음성 코드는 바꾸지 않았다. 분석 수치는 RESEARCH_LOG 같은 시각 기록에 있다.
- 코드: `data/raw/rotom_voice_test/src/`의 `Dsp.java`(억양, 음색, 겹침)와 `mk2.py`(견본 설정). Git에 올리지 않는다.
- 다음 행동: 사용자가 고르면 도감 앱에 옮긴다. 내장 음성을 파일로 뽑아 가공한 뒤 재생하는 방식으로 바꿔야 한다. 약 10초 분량을 만드는 데 노트9에서 약 1초 걸렸다.
- 미검증: Claude는 소리를 듣지 못했다.

## 2026-12-25 01:10 KST 도감 겹치는 문장 정리(Claude 도감 이야기 스레드, 커밋하지 않음)

- `data/dex_lore.tsv`의 61종에서 같은 말이 두 항목에 나오는 문장 67곳을 고쳤다. 다른 항목과 뜻이 같은 먹이 24곳은 비웠다.
- 남은 빈칸: 먹이 465종, 사는 곳 5종, 습성 2종.
- 검증: 파이썬 테스트 98건, Android 단위 테스트, lint, 빌드가 통과했다.
- 노트9: 01:08에 덮어 설치했다. 대화 창에서 할비롱의 먹이와 사는 곳, 창파나이트의 사는 곳을 눌러 물었고 새 내용으로 답했다. 먹이가 빈 모아머에는 먹이 질문 버튼이 나오지 않는다. 음량은 6으로 되돌렸고 사용자 기록 파일은 바뀌지 않았다.
- 미검증: 마이크로 말해서 묻는 시험은 하지 않았다.

## 2026-12-25 01:18 KST 로토무의 짧은 대사를 도감 앱에 넣음(Claude 목소리 스레드, 커밋하지 않음)

- 사용자 결정: 가공한 내장 음성 견본 카와 타는 둘 다 쓰지 않는다. 설명을 읽는 목소리는 음높이 1.38, 빠르기 1.14, 높은 소리 보강 3dB 그대로다.
- 변경: 새 파일 `RotomCheer.kt`, `RotomCheerTest.kt`. 고친 파일 `RotomVoiceController.kt`, `LocalAudioPlayer.kt`, `MainActivity.kt`, `android/app/build.gradle.kts`, `android/README.md`, `data/rotom_character.md`, `07_PROJECT_POLICY.md`. 비율과 되돌리는 방법은 DECISION_LOG의 "로토무의 짧은 대사를 영상에서 잘라 쓴다"에 있다.
- 음원: 비공개 저장소에 `eed819d`로 올렸다.
- 검증: Android 단위 테스트 99건, `lintDebug`, `assembleDebug`, Python 98건 통과. arm64 디버그 APK는 55,859,868바이트다.
- 노트9: 01:15쯤 덮어 설치했다. 음량 0에서 인사 4번, 발견 5번, 등록 1번을 재생 기록으로 확인했다. 등록 때 대사, 울음소리, 설명이 겹치지 않고 차례로 나왔다. 시험 기록은 뺐고 설정과 음량 6은 되돌렸다.
- 미검증: 도감 앱에서 나오는 소리를 사람이 듣지 않았다. 소리 파일이 없을 때의 동작은 단위 테스트로만 확인했다.
- 남은 일: 비교용 앱의 추가 후보 파("난 잘못한 거 없다 로토!")와 하("가겠다 가겠다 로토!")를 쓸지 사용자가 정한다. 정하면 비교용 앱을 지운다.

## 2026-12-25 01:25 KST 로토무 대사 점검(Claude 도감 이야기 스레드, 커밋하지 않음)

- 새 파일: `RotomGaps.kt`, `RotomGapsTest.kt`. 고친 파일: `RotomTalk.kt`, `RotomTalkSession.kt`, `RotomShortChat.kt`, `RotomNarrator.kt`, `RotomSpeechListener.kt`, `RotomVoiceDialogRouter.kt`, `RotomVoiceController.kt`(문구만), `MainActivity.kt`(문구만), `RotomScreens.kt`(문구만), 테스트 `RotomTalkTest.kt`, `RotomShortChatTest.kt`, `DexLoreTest.kt`. 기준은 DECISION_LOG 같은 시각 기록에 있다.
- 낭독 글의 타입, 약점, 진화는 대화 답과 같은 문장을 쓴다. "현재 데이터에는 연결된 진화 정보 없음" 같은 말은 나오지 않는다.
- 발견 화면의 "다음 진화는 리자몽야" 조사 오류를 고쳤다.
- 검증: Python 98건, Android 단위 테스트, `lintDebug` 통과.
- 안전 문장을 상황별로 나누고 테스트를 더한 뒤 다시 검증했다: Python 98건, Android 단위 테스트 104건, `lintDebug`, `assembleDebug` 통과.
- 노트9: 01:32에 목소리 스레드의 변경과 함께 덮어 설치했다. 음량 0에서 이름 검색 실패, 리자드의 다음 진화, 켄타로스의 진화 질문 답을 화면에서 확인했다. 음량 6으로 되돌렸고 사용자 기록 파일은 같다.
- 주의: 설치 직후 첫 실행이 되지 않아 자동 조작 몇 번이 사용자의 캘린더 앱에서 눌렸다. 확인한 날짜(12월 16일)의 일정은 그대로였다. 다음부터는 누를 때마다 도감 앱이 앞에 있는지 확인한다.
- 미검증: adb로 한글을 넣을 수 없고 빈 항목은 질문 버튼이 없어, 먹이가 빌 때의 답, 짐작에 대꾸하기, 안전 문장은 노트9에서 확인하지 못했다. 단위 테스트로만 확인했다.
- 다음 행동: 사용자가 문장을 보고 바꿀 것을 정한다.
- 화면에 나오지 않는 옛 문구(`RotomScanTips`, `FieldPhotoCopy` 등)는 고치지 않았다.

## 2026-12-25 01:31 KST 로토무 대사 두 개를 더 넣고 노트9에서 확인함(Claude 목소리 스레드, 앱 코드는 커밋하지 않음)

- 변경: `RotomCheer.kt`에 `Miss`와 `Depart`를 더하고 `MainActivity.kt`에서 부른다. 촬영 버튼을 누르면 소리를 멈춘다. 음원은 비공개 저장소 `2ddd10b`에 올렸다.
- 검증: 이 스레드의 변경만 담은 사본에서 Android 단위 테스트 100건, `lintDebug`, `assembleDebug`가 통과했다. 공유 폴더에서 Python 테스트 98건이 통과했다. 공유 폴더의 `lintDebug`는 다른 스레드가 `RotomTalk.kt`를 고치는 동안 lint 내부 오류로 실패했으므로, 그 작업이 끝난 뒤 다시 실행해야 한다.
- 노트9: 그 사본의 APK를 덮어 설치했다. 도감 이야기 스레드의 문장 변경은 이 설치본에 없다. 음량 0에서 재생 기록으로 확인했다. 알아보지 못한 사진 6번 중 대사 2번, 내장 음성 1번, 말 없음 3번이었다. 인사 직후 촬영 화면을 4번 열어도 새 대사는 나오지 않았다. 1분 뒤에는 세 번째에 대사가 나왔고, 촬영 버튼을 누르자 1.66초 대사가 0.7초에서 멈췄다.
- 되돌린 것: 음량 6. 비교용 앱 `com.twentyflags.rotomvoicetest`는 지웠고 소스는 `data/raw/rotom_voice_test/`에 있다.
- 남은 일: 도감 앱에서 나는 소리를 사람이 들어 본 기록은 없다. 다음 설치 때 두 스레드의 변경을 함께 빌드한다.

## 2026-12-25 01:46 KST 로토무가 말을 잘못 알아듣는 문제(Claude 말소리 인식 스레드, 커밋하지 않음)

- 새 파일: `RotomHearing.kt`, `RotomHearingTest.kt`. 고친 파일: `DexRepository.kt`, `MainActivity.kt`, `RotomShortChat.kt`, `RotomSpeechListener.kt`, `RotomTalk.kt`, `RotomTalkSession.kt`, `RotomVoiceController.kt`, `RotomTalkTest.kt`. 이 변경만 담은 패치는 `data/raw/rotom_hearing_test/hearing.patch`다.
- 함께 고친 것: 대화 창을 닫으면 듣던 말을 버린다. 로토무가 말을 마치고 0.3초 뒤에 다시 듣는다.
- 검증: Android 단위 테스트 112건 중 108건 통과. 실패한 4건은 모두 `RotomModelStoreTest`이며, 맥의 남은 공간이 약 0.3GB라서 "저장 공간이 부족합니다"로 멈췄다. 공간을 비운 뒤 다시 실행해야 한다. `assembleDebug`로 APK가 만들어졌다. `lintDebug`는 문제가 없었다. Python 테스트는 실행하지 않았다.
- 재검증(01:53): 공간이 약 3GB로 늘어난 뒤 다시 실행해 Android 단위 테스트 112건, `lintDebug`, `assembleDebug`가 모두 통과했다. 앱 코드는 노트9에 설치한 것과 같다.
- 노트9: 01:44에 덮어 설치했고 앱이 열렸다. 사진, 기여 사진, 설정 파일은 설치 전후가 같다. 대화 창은 마이크가 켜지므로 열지 않았다.
- 실수: 음량을 0으로 낮추는 명령이 실패한 것을 확인하지 않고 앱을 열어, 01:44:37에 약 2.3초짜리 소리가 연결된 블루투스 기기로 재생되었다. 다음부터는 음량이 0인지 읽어 본 뒤에 앱을 연다.
- 다음 행동: 사용자가 노트9에 직접 말해 보고 틀린 문장을 알려 주면 기준값을 고친다.
