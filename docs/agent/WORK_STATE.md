# WORK_STATE

갱신: 2026-12-16 23:50:00 UTC+09:00

## 사용자 운영 지시
- 멀티에이전트 자율 진행. **특이·크리티컬만** 보고.
- 압축 재개 시: `docs/specs/온디바이스_무료티어_계획.md`, `docs/specs/public_love_반영_계획.md`, 본 파일, `git status` 재독.

## 현재 스냅샷
- 무힌트 Top-3 **0.9385**, stretch=true
- 필드: samples **198** / species **124** / popular-core **113/150**
- Openverse/Wiki 정체(잔여 ~37종). **가족 기여 경로 준비됨** (`89d0d4e`).
- 가이드: `docs/logs/2026-12-16.md`
- 관례: `data/raw/field_contributions/inbox/{pokemon_id}_*.jpg` → batch_ingest → approve → promote
- Git `docs/rotomu-refs` 동기화. 로컬 dex.sqlite 풀은 커밋 금지.
- **기능 매핑:** `docs/specs/로토무도감_기능매핑.md` (공식 로토무도감·폰 → 팬앱, 등록 경로 2종, Phase A, OOS)

## Phase A 체크리스트 (`로토무도감_기능매핑.md` §6)
- [x] A1 스캔→Top-3→확정 (기존 Android 흐름)
- [x] A2 Android 앱 컬렉션 등록 (`CollectionStore` SharedPreferences JSON, 재실행 유지, dex 1–1025만)
- [x] A3 자동 낭독 안정화 (cry→로컬 낭독/TTS, LLM 실패 시 `buildNarration`, 재생 generation으로 중첩 방지, 자동 낭독 토글)
- [x] A4 이름 검색 폴백 보강 (실패·저신뢰 시 «한/영 이름으로 찾아 등록» 한 탭 → 동일 확정·저장)
- [x] A5 세대별 수집률·개별 삭제 (Android UI)
- [x] A6 가족 필드 기여 루프 (CLI: `scripts/family_field_loop.py`, inbox→ingest→approve→promote)
- [x] A7 실패 팁 ≥3 + 짧은 챗 (진화·약점·타입 제안 질문, 로컬 Dex 템플릿만)

## UI 메모
- 웹/안드로이드: «이름으로 찾아 내 도감에 등록»을 기본 경로로 노출 (종은 dex에 이미 있음).
- 현장 기여 힌트: `data/raw/field_contributions/inbox/` · `docs/logs/2026-12-16.md`

## 앱 실물 사진 UX
- 스캔 확정 후, dex에는 있으나 공개·로컬 실물 사진이 없으면 로토무가 «등록하시겠습니까?» (네/아니오)
- Android: `FieldPhotoRegistry` → `filesDir/field_contributions/inbox/`
- «네» 시 inbox 저장 + `LocalFieldEmbeddingStore` (`local_embeddings.json`)에 온디바이스 임베딩 추가 → `VisualMatcher`가 번들 인덱스 ∪ 로컬로 매칭
- 웹: `{pokemon_id}_field.jpg` 다운로드 → PC inbox → `family_field_loop.py`
- 커버리지 자산: `field_covered_species.json` (124종)

## 다음 자율 작업
1. Note9에서 미커버 종 촬영 → 예 → 기기 inbox 확인. PC 승격은 `family_field_loop.py`
2. 노트9 GGUF는 차단 시만 보고
