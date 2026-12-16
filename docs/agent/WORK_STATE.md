# WORK_STATE

갱신: 2026-12-16 11:35:00 UTC+09:00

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
- [ ] A3 자동 낭독 안정화
- [ ] A4 이름 검색 폴백 보강
- [x] A5 세대별 수집률·개별 삭제 (Android UI)
- [ ] A6 가족 필드 기여 루프 (CLI)
- [~] A7 실패 팁 ≥3 (Android `RotomScanTips` low_confidence/error 노출; 짧은 챗은 미완)

## UI 메모
- 웹/안드로이드: «이름으로 찾아 내 도감에 등록»을 기본 경로로 노출 (종은 dex에 이미 있음).
- 현장 기여 힌트: `data/raw/field_contributions/inbox/` · `docs/logs/2026-12-16.md`

## 다음 자율 작업
1. 사용자가 inbox에 사진을 넣으면 인제스트·검토·승격 자동화
2. 노트9 GGUF는 차단 시만 보고
3. Phase A 남은 항: A3 낭독 안정화 → A4 검색 폴백 → A6 필드 기여 → A7 짧은 챗
