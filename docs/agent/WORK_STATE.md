# WORK_STATE

갱신: 2026-12-16 09:12:02 KST

## 사용자 운영 지시
- 멀티에이전트로 자율 진행한다.
- **특이사항·크리티컬만** 사용자에게 보고한다. 일상 완료 알림은 줄인다.
- 컨텍스트 압축/세션 재개 시: `docs/specs/온디바이스_무료티어_계획.md`, `docs/specs/public_love_반영_계획.md`, 본 WORK_STATE, `git status`를 다시 읽고 이어서 진행한다.

## 현재 스냅샷
- 브랜치: `docs/rotomu-refs`
- 제품 무힌트 Top-3: **0.9385**, stretch=true
- 필드 eligible: **198** / 종 **124** / popular-core **113/150** / creators 32 / pending **0**
- 직전 pending 6 검토: 승인 1(Sylveon #700), 거절 5(다중 피사체·종 불일치·불명확)
- physical_loo fused@3: **0.3604** (재벤치 미실행, 수치 유지)
- 로컬 `data/dex.sqlite` 풀 임베딩(~156MB). Git 커밋 금지.
- Android 오디오·TTS·LLM 훅 연결됨. GGUF/노트9 실기 벤치 미완.

## 크리티컬로 올릴 조건
- 푸시/원격 거부, 데이터 손실, 테스트 스위트 대량 실패
- PL-D1 무힌트 0.90 미만 회귀, stretch 붕괴
- 라이선스/배포 정책 위반 위험

## 다음 자율 작업
1. Openverse 소배치 지속 (320px 미만 필터로 Lapras 등 막힘 — 필요 시 Wikimedia/기여 경로)
2. popular-core 150/300 목표 잔여 보강
3. 노트9 GGUF/실기 벤치는 별도 차단 요인 있을 때만 보고
