# WORK_STATE

갱신: 2026-12-18 10:40:00 UTC+09:00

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
2. Note9: «로토무에게 말하기» 실기기 스모크 + (선택) sherpa-onnx 모델 배선
3. Note9 Gen2+ 스캔 스모크(수동, 배포 전)
4. 노트9 GGUF는 차단 시만 보고
