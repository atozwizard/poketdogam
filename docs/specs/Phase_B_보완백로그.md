# Phase B 보완 백로그 (로토무 세계관 정합)

작성일: 2026-12-17  
근거: 사용자 대화에서 에이전트가 지적·약속한 보완점 + `로토무도감_기능매핑.md` 보류 항

## 1. 결론

Phase A(스캔·컬렉션·낭독·검색 폴백·수집률·필드 CLI·단답)는 끝났다.  
Phase B는 **도감답게 보이게**, **실물 렌즈를 키우고**, **Note9에서 전세대 벡터가 실제로 쓰이게** 하는 구간이다.

신종 번호를 만들지 않는다. 로토로또·지도·배틀 버프는 계속 OOS다.

## 2. 대화에서 나온 보완 항목 → 상태

| ID | 사용자가 들은 보완점 | 세계관 해석 | 상태 |
| --- | --- | --- | --- |
| B-UX1 | 실물 사진 없으면 로토무가 예/아니오 | «도감엔 있으나 실물 데이터 없음» | `done` (`580fd6d`) |
| B-UX2 | 정보 보여줄 때 이미지가 필요 | 도감 열람 시 원격 official-artwork URL (파일 미동봉) | `done` |
| B-UX3 | CLI만으로는 세계관 붕괴 | 앱 팝업·추천·카피 우선, CLI는 승격만 | `done` (기지 전송 카드·웹 갭/렌즈 안내) |
| B-VIS1 | Android가 Gen1 인덱스만 로드 | Gen1–9 `gen*_visual_index.json` 병합 | `done` |
| B-VIS2 | 실물 필드 Top-3 ~36% | 인형·카드 렌즈 약함 → `hybrid_loo`(plush∪인게임)로 39.4% | `partial` |
| B-VIS3 | 실물 사진 901종 공백 | popular-core 37종부터 가족 촬영 (`field_gap_targets.json`) | `ops` (사진 필요) |
| B-LAB1 | 벡터 검색은 인게임 변형 93.85% | 제품 open-search 게이트 유지 | `done` (벤치) |
| B-LAB2 | 인증 certified=false (미디어 4종) | 필드·카드 등 실측 레인 별도 | `open` |
| B-AND1 | 공유 카드 Android 미이식 | 종 수·세대 뱃지 PNG (공식 아트 0) | `done` |
| B-AND2 | 오프라인 시 원격 일러 실패 | 로토무 안내 + 로컬 이름·타입 유지 | `done` |
| B-AND3 | 확정 시 발견 카피 | `RotomDiscoveryCopy` (-로) | `done` |
| B-AND4 | 오늘 실물 등록 추천 | popular-core 갭 Top~10 UI | `done` |
| B-AND5 | «네» 후 온디바이스 렌즈 보강 | `LocalFieldEmbeddingStore` ∪ `VisualMatcher` | `done` |
| B-OOS1 | STT 실시간 대화 | Phase C V-1 시작: `로토무에게 말하기` → SpeechRecognizer→RotomShortChat→TTS | `started` |
| B-OOS2 | QR·지도·1B GGUF 상시 | Phase C / OOS | `deferred` |

## 3. 이번 스프린트 완료 기준

1. Android 상세에 일러스트 URL(실패 시 로토무 문구) — **완료**
2. Gen1–9 visual index를 매처가 병합(용량·누락 시 문서화) — **완료** (합계 약 7.8MB JSON)
3. «네» 실물 등록 시 온디바이스 임베딩을 로컬 렌즈에 추가 — **완료**
4. popular-core 갭 «오늘 실물 등록 추천» UI — **완료**
5. 공유 카드(이름·세대 뱃지, 공식 아트 0) — **완료**
6. WORK_STATE에 Phase B 체크리스트 반영 — **완료**

## 4. 추가 점검에서 더 볼 것

- [x] 웹·Android 로토무 카피(`-로`) 통일 잔여 — 웹 갭 추천·실물 팝업·렌즈 안내를 Android `FieldGapTargets` / `FieldPhotoCopy`와 맞춤
- [x] 기기 inbox → PC 승격: Android «실물 데이터를 트레이너 기지로 보내기» 카드·zip 공유; 웹은 «등록하시겠습니까?» → 다운로드 → inbox → 가족 필드 루프(사용자 문구에서 경로·스크립트명 제거)
- Note9 실기기: Gen2+ 스캔 1회 이상 스모크(수동)
- 필드 Top-3: `physical_loo` 36.0% → `hybrid_loo` 39.4%(2026-12-17). plush는 7.4%→22.2%. 나머지 갭은 가족 촬영(`field_gap_targets.json`)으로 축소

## 5. B-VIS2 레버 (2026-12-17)

선택: **하이브리드 갤러리 + object-kind 라우팅** (후보 1·3 결합).

근거:
- plush 27건 중 동종 필드 LOO 피어는 9건뿐 → 필드만으로는 상한이 낮다.
- 제품 open-search의 갤러리 평균 중심화는 `physical_loo` 경로에 빠져 있었고, 필드·인게임을 한 평균으로 섞으면 figure가 소폭 하락했다.
- figure는 필드 피어가 충분해 필드-only LOO(+출처별 중심화)가 낫다. plush만 인게임 derived를 UNION한다.

결과 (`--reference-mode hybrid_loo --ocr-text-kinds-only`, n=198):

| 지표 | physical_loo | hybrid_loo |
| --- | ---: | ---: |
| fused Top-3 | 0.3604 | **0.3939** |
| visual Top-3 | 0.335 | 0.3586 |
| plush fused Top-3 | 0.0741 | **0.2222** |
| figure fused Top-3 | 0.391 | 0.4076 |

산출물: `data/vision/field_benchmark_hybrid_loo.json`, CLI `--reference-mode hybrid_loo`.

## 6. 변경 이력

| 수정일자 | 요약 |
| --- | --- |
| 2026-12-17 | 초안: 대화 보완점 → Phase B 매핑 |
| 2026-12-17 | B1–B4 구현 반영(일러스트·공유·갭 추천·Gen1–9 병합·발견 카피) |
| 2026-12-17 | B-VIS2: hybrid_loo(plush∪인게임, 출처별 중심화) fused 39.4% |
| 2026-12-17 | 웹 `field_gap_targets` UI·실물 렌즈 카피·커버 힌트·자산 테스트 반영 |
