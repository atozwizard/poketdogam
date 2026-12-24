# WORK_STATE

갱신: 2026-12-24 09:47:00 UTC+09:00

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
- 다음 행동: 노트9에 덮어 설치한다. 사용자가 노트9를 쓰고 있어 기다리는 중이다(미검증).

## 2026-12-24 14:39 KST 로토무 목소리를 더 어리고 밝게(Claude 스레드, 커밋하지 않음)

- 사용자 요청: "지금 로토무 목소리 기준으로 좀더 어리게 좀더 밝게".
- 변경: `RotomTtsVoice.kt` 음높이 1.14→1.30, 빠르기 1.06→1.10, 2kHz 위 +3dB 보정(`Brightness`) 복원. 음성은 남성 `koc` 그대로. `RotomTtsVoiceTest.kt` 값 맞춤.
- 검증: 단위 테스트·`lintDebug`·`assembleDebug` 성공. Note9에 `adb install -r`. 소리는 내지 않았고 음량·블루투스는 건드리지 않음. 실제 청취는 사용자 확인 대기.
- 되돌리기: 두 상수를 1.14·1.06으로, `BRIGHTNESS_MILLIBEL`을 0으로.
- 2026-12-24 14:39: 252번 이후 Animon 717종도 영어판으로 보여 교체 대상이다. 근거는 RESEARCH_LOG의 "Animon 음원의 언어 표본 검사"에 있다.
- 2026-12-24 14:39: 코드 PR은 https://github.com/atozwizard/poketdogam/pull/5 (초안)이다.
