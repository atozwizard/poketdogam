# 07. 프로젝트별 변경 범위 및 운영 정책 — 포켓도감(poketdogam)

> 템플릿의 `[확인 필요]`는 저장소 코드·설정·로그로 채웠다. 사용자 미승인 항목은 초안으로 둔다.

## 프로젝트 기본 정보

- 프로젝트명: 포켓도감(poketdogam) · 팬앱 표기 Rotom Dex OS
- 주요 사용자·비즈니스 목표: 아버지와 아들이 Galaxy Note 9에서 오프라인으로 카드·인형·굿즈를 찍거나 이름을 검색해 로컬 도감에 등록하고, 로토무 톤으로 짧게 낭독하는 비상업 장난감 루프
- 기술 스택과 버전(확인: `pyproject.toml`, `android/app/build.gradle.kts`, CI):
  - Python `>=3.11`, FastAPI, Pillow, uv
  - Android: Kotlin + Compose, `minSdk 26`, `targetSdk/compileSdk 37`, CameraX 1.6.1, ML Kit 한국어 OCR 16.0.1, MediaPipe tasks-vision 0.10.29
  - 로컬 SQLite 도감 `data/dex.sqlite`, 세대별 visual index, MobileNetV3
- 현재 기준 브랜치/커밋: 작업 브랜치 `docs/rotomu-refs`. 2026-12-24 09:00 KST 확인 커밋 `33f3e50`. 원격 기본 브랜치는 `origin/main`(HEAD `d5d1e71`)이며 아직 `docs/rotomu-refs`를 합치지 않음
- 공식 요구사항/아키텍처 파일:
  - `docs/specs/MVP_기능_명세서.md`
  - `docs/specs/로토무도감_기능매핑.md`
  - `docs/specs/온디바이스_무료티어_계획.md`
  - `docs/specs/public_love_반영_계획.md`
  - `docs/specs/기기_이식_검토.md`
  - `docs/agent/WORK_STATE.md`

## 서비스/모듈 경계

| 영역 | 경로/서비스 | 목적 | 변경 권한 | 의존/호환성 계약 |
| --- | --- | --- | --- | --- |
| 웹 PoC | `app/`, `app/ui/` | 로컬 스캔·도감·챗·컬렉션 | 허용(요청 범위) | `/v1/*` 로컬 API, 확정 전 저장 금지 |
| 도감 DB | `data/dex.sqlite`, `scripts/build_local_dex/` | 종·폼·타입·임베딩 | 스키마 파괴는 승인 필요 | 종 ID 1–1025. 신종 행 발명 금지 |
| 시각 인식 | `app/vision/`, `data/vision/` | 임베딩·필드 인덱스·벤치 | 허용. cert 수치는 실측 후에만 갱신 | open-search Top-3 게이트와 필드 LOO 분리 |
| 필드 기여 | `scripts/*field*`, `data/raw/` | 실물 사진 inbox→검토→승격 | 허용. `data/raw/`는 gitignore | 기존 `pokemon_id`만. ≥320px, 단일 피사체 |
| Android Note9 | `android/` | 온디바이스 스캔·컬렉션·TTS·STT V-1 | 허용 | CameraX+ML Kit+MediaPipe. Wide3/초기 Tab 비권장 |
| 로토무 페르소나 | `data/rotom_character.md` | 말투·IP 경계 | 허용 | 공식 음색·아트 복제 금지 |
| CI | `.github/workflows/quality.yml` | web `quality_gate.sh`, Android gradle | 워크플로 변경은 승인 필요 | PR 및 `main` push |

## 필수 불변조건(invariants)

- 도감 신종 번호를 만들지 않는다. 앱 컬렉션과 필드 사진 기여는 목적·저장소가 다르다.
- 후보 확정 전에는 컬렉션에 저장하지 않는다. 후보 점수는 확률이 아니다.
- 공식 스프라이트·아트·성우 음색을 APK/저장소에 동봉하지 않는다. 웹은 원격 URL만 표시할 수 있다.
  - (2026-12-24 12:29 KST 사용자 결정) 가족끼리만 쓰는 앱이므로 Android 앱도 검색 결과·발견·도감 상세에서 공식 그림을 원격 URL로 받아 보여 준다. 받은 그림은 기기의 임시 보관함(`cacheDir/artwork`)에만 두고 APK와 저장소에는 넣지 않는다. 앱을 공개하게 되면 이 항목을 다시 검토한다.
  - (2026-12-25 01:14 KST 사용자 요청) 로토무의 짧은 대사는 사용자가 고른 영상에서 잘라 그대로 재생할 수 있다. 소리 파일은 비공개 저장소 `poketdogam-audio`의 `lines/`에만 두고 이 저장소에는 넣지 않는다. 대사를 이어 붙여 새 말을 만들거나, 음성 모델의 학습과 참고 음성으로 쓰거나, 음색을 변환해 복제하는 것은 계속 금지한다. 앱을 공개하게 되면 이 항목을 다시 검토한다.
- 인식 자료를 늘린 큰 DB는 `data/dex.full.sqlite`(약 156MB)에 둔다. GitHub 100MB 제한 때문에 커밋하지 않는다. `data/dex.sqlite`는 커밋된 32MB본이며 앱 빌드·웹·테스트가 쓴다. 인식 자료를 만들거나 재는 스크립트는 큰 DB가 있으면 그것을 쓴다(`scripts/recognition_db.py`).
- `data/raw/` 원본 JPEG·가족 기여 inbox는 커밋하지 않는다(`.gitignore`).
- 개인용 오디오 바이너리(`*.mp3` 등)는 gitignore. 넣을 때는 빌드 전 로컬 팩으로 채운다.
  - (2026-12-24 13:34 KST 사용자 결정) Android 울음소리는 `data/local_audio/cries/`의 개인용 팩만 재생한다. 게임 기계음(PokeAPI)으로 대신 재생하지 않는다. 가족용 앱에서는 일본·한국 애니에서 포켓몬 울음소리를 추출해 이 로컬 팩에 넣는 것을 권장한다. 오디오 파일은 Git에 올리지 않는다. 로토무 성우 음색 복제와 TTS 학습용 추출은 계속 금지한다.
  - (2026-12-24 14:22 KST 사용자 결정) 구할 수 있는 포켓몬은 한국 애니판 울음소리를 우선한다. 한국판이 없으면 일본판을 쓰고 영어판은 쓰지 않는다. 음원은 공개 저장소인 이 저장소에 올리지 않고 비공개 저장소 `poketdogam-audio`에 둔다.
- Note 9가 주력 기기다. Galaxy Wide 3·초창기 Tab은 `docs/specs/기기_이식_검토.md` 기준으로 비권장.
- 영향 범위 검증: 웹은 `uv run python -m unittest discover -s tests`. Android는 `./gradlew testDebugUnitTest`. 인식 수치는 벤치 JSON과 cert를 실측 후에만 바꾼다.

## 테스트·품질 명령

- 단위 테스트(Python): `uv run --extra vision python -m unittest discover -s tests -v`
- 웹 품질 게이트: `bash scripts/quality_gate.sh`
- Android 단위 테스트: `cd android && ./gradlew testDebugUnitTest`
- Android 빌드: `cd android && ./gradlew assembleDebug` (`JAVA_HOME`은 Homebrew OpenJDK 경로를 쓸 수 있음)
- Android lint/CI: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest bundleRelease`
- 인식 벤치: `scripts/benchmark_universal_recognition.py`, `scripts/benchmark_field_photos.py --reference-mode hybrid_loo --ocr-text-kinds-only`
- 관측/로그: `docs/logs/YYYY-MM-DD.md`, `data/vision/*_benchmark*.json`, `universal_recognition_cert.json`
- 실패 시: 실패한 명령과 로그를 남기고, `data/dex.sqlite`와 `data/dex.full.sqlite`를 임의로 바꾸거나 지우지 않는다.

## Git·배포 승인 경계

- 로컬 커밋: 사용자 명시 요청 또는 기존 허가 범위에서만. 비밀키·raw 사진·풀 dex.sqlite 제외
- 원격 푸시/PR: 코드 수정만으로 푸시를 허가받은 것으로 보지 않는다. 사용자가 요청하면 `docs/rotomu-refs` 등 지정 브랜치에 푸시
- 보호 브랜치: CI는 PR과 `main` push에 `quality-gate`를 돌린다. `main` 병합은 사용자 결정
- 배포: Play 스토어 검토는 별도 승인. 가족용은 USB 사이드로드. 실기기 설치·데이터 삭제는 사용자 기기에서 수행
- 운영 데이터: 컬렉션은 기기 로컬. 필드 기여 원본은 `data/raw/`에만 두고 공개 저장소에 올리지 않는다

## 기록

- 프로젝트 정책 검토일(KST): 2026-12-24 13:41
- 확인 근거: `pyproject.toml`, `android/app/build.gradle.kts`, `.gitignore`, `.github/workflows/quality.yml`, `README.md`, `docs/agent/WORK_STATE.md`, `git status`/`git log`
- 승인 상태: 초안 (저장소 사실로 초안 작성. 사용자 확정 전)
