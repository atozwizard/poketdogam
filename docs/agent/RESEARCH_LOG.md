# 조사 근거 기록

> 근거 없는 기술적 선택 금지. 연구·문서 기록은 실행 사실과 추정을 구분한다.

### R-20261029-001 — 개발 에이전트 하네스 문서 구조 조사

- 조사일(KST): 2026-10-29
- 조사 범위: AGENTS.md, 다중 규칙 파일, 컨텍스트 관리, PR 품질 게이트
- 검색/열람: 공개 공식 문서를 웹 검색으로 확인(해당 문서의 최신 상태는 도입 시 재확인 필요)
- 근거 1: [OpenAI — Harness engineering: leveraging Codex in an agent-first world](https://openai.com/index/harness-engineering/) — 거대한 AGENTS.md의 유지보수/컨텍스트 비용과 짧은 진입 문서·구조화한 docs의 장점 설명, 2026-02-11 게시.
- 근거 2: [Cursor — Rules](https://cursor.com/docs/rules) — AGENTS.md 및 프로젝트 규칙 `.cursor/rules/*.mdc`, 세부 폴더 규칙 지원 안내(도구 버전 따라 확인 필요).
- 근거 3: [OpenAI — Iterating Development Workflows with Codex](https://developers.openai.com/cookbook/examples/codex/iterating-development-workflows-with-codex) — AGENTS.md를 상시 안내에 사용하고 단계별 계획·작업 기록을 별도로 유지하는 권장 예시(2026-08-03).
- 근거 4: [GitHub — Managing protected branches](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches) — 브랜치 보호, 필수 검사, 승인 리뷰로 실제 강제 가능.
- 근거 5: [Cursor — Summarization](https://docs.cursor.com/en/agent/chat/summarization) — 긴 대화의 자동 요약과 파일 컨텍스트 축약에 대한 설명.
- 결론: 공통 규칙은 간결한 AGENTS.md, 상세 지침과 사실·결정·작업 상태는 분리한 문서 구조를 선택.
- 미확인: 개별 IDE/에이전트 빌드에서 압축 이벤트 후 자동 파일 재독해가 가능한지 여부. 사용 도구별 검증 필요.
- 연결 결정: D-20261029-001

---

### R-20261224-001 — Note9 로토무폰 UI 색감·촬영 버튼·최신 게임 기기

- 조사일(KST): 2026-12-24 09:29
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `docs/uiux/uiux 설계서.md`, `app/ui/styles.css`, `docs/specs/Note9_와이어프레임_2026-12-24.md`
- 판단해야 하는 사항: 와이어프레임 색이 맞는지, 촬영 버튼 위치가 맞는지, 최신 게임·애니 기준으로 UI를 다시 잡아야 하는지
- 검색/열람 수행 여부: 실제 확인
- 근거 1: [Pokémon.com Rotom Pokédex](https://www.pokemon.com/us/pokedex/rotom) — 공식 도감. 확인일 2026-12-24. 페이지 본문은 전기·기계 빙의를 설명. 공식 일러스트 `https://www.pokemon.com/static-assets/content-assets/cms2/img/pokedex/full/479.png`를 내려받아 확인: 주황 몸, 청록 전기 테두리, 푸른 눈.
- 근거 2: [Bulbapedia Rotom](https://bulbapedia.bulbagarden.net/wiki/Rotom_(Pok%C3%A9mon)) — 커뮤니티. "small, orange Pokémon", 청백 전기 오라.
- 근거 3: [Bulbapedia Rotom Dex](https://bulbapedia.bulbagarden.net/wiki/Rotom_Pok%C3%A9dex) — 기기는 빨간 태블릿형. 화면은 흰·연한 파랑, 눈은 흰 바탕에 파란 눈동자. 공식 아트 파일 직접 다운로드는 403으로 실패.
- 근거 4: [공식 SV スマホロトム](https://www.pokemon.co.jp/ex/sv/ja/features/220803_02/) — 도감·지도가 로토무폰 앱. 페이지 텍스트만 확인. OG 이미지는 전설 포켓몬 키비주얼이라 폰 UI 색 근거로 쓰지 않음.
- 근거 5: [Pokémon.com SV Paldea](https://scarletviolet.pokemon.com/en-us/news/the_paldea_region/) — 로토무폰에 도감·지도 앱.
- 근거 6: [Bulbapedia Rotom Phone](https://bulbapedia.bulbagarden.net/wiki/Rotom_Phone) — SV 카메라 앱은 A 버튼으로 촬영. Z-A에도 로토무폰.
- 근거 7: [공식 Z-A Adventuring in Your Own Style](https://legends.pokemon.com/en-us/news/adventure-in-style) — 2025-07-22. 로토무폰 카메라로 사진.
- 근거 8: [공식 Winds/Waves](https://windswaves.pokemon.com/en-us/) — 2027 Switch 2. 페이지에 로토무폰·새 도감 기기 문구 없음.
- 근거 9: [Pokémon.com Loading the Dex!](https://www.pokemon.com/us/animation/seasons/20/episode-3-loading-the-dex) — 애니에서 Rotom Dex 소개. 화면 UI 색은 이 페이지에서 확인하지 못함.
- 근거 10: 저장소 `docs/uiux/uiux 설계서.md` §1 — 주황/코랄, 청록 전기, 밝은 크림/오렌지 OS. `app/ui/styles.css` `:root`에 `--orange #ff7a25`, `--cyan #00aeb5`, `--bg #fff1df`. 촬영 버튼 `.capture-command`는 청록.
- 코드 증거: 직전 와이어프레임 시각화는 베이지 배경·남색 `#3d4cff` 버튼·가로로 긴 «촬영하기»를 씀. 기존 설계서·웹 토큰과 다름.
- 서로 다른 주장: Rotom 본체는 주황, Rotom Dex 기기는 빨강, Rotom Phone은 스마트폰. 셋을 한 색으로 섞으면 안 됨.
- 결론: (사실) 이전 와이어프레임 색은 프로젝트 설계서와도, 공식 Rotom 색과도 맞지 않음. (사실) 웹은 이미 로토무 토큰을 가짐. (추정) Note9 한 손 촬영은 원형 셔터가 가로 막대 버튼보다 엄지 위치에 맞음. 실기 사용성 시험은 미실시. (미확인) Winds/Waves 도감 기기, 애니 화면의 정확한 UI 팔레트.
- 미확인 항목: Z-A 도감 앱의 정확한 hex. 애니 로토무 도감 UI 캡처. Note9에서 원형 셔터 실사용.
- 연결 결정: D-20261224-001

---

### R-20261224-002 — 로토무 도감·로토무폰 화면 습관 상세

- 조사일(KST): 2026-12-24 09:36
- 판단해야 하는 사항: Note9 다섯 화면에 게임 UI의 어떤 습관을 옮길지
- 검색/열람 수행 여부: 실제 확인. 공식 인게임 스크린샷 파일은 받지 못함
- 근거 1: [공식 포켓파인더](https://www.pokemon.co.jp/ex/sun_moon/collect/160906_01.html) — 로토무 도감 촬영, 사진 평가
- 근거 2: [Bulbapedia Rotom Dex](https://bulbapedia.bulbagarden.net/wiki/Rotom_Pok%C3%A9dex) — 하단 화면에서 말하고, 눈으로 반응
- 근거 3: [공식 SwSh スマホロトム](https://www.pokemon.co.jp/ex/sword_shield/story/190605_03.html) — 도감이 폰 안
- 근거 4: [The Verge SV](https://www.theverge.com/games/2022/11/18/23461245/pokemon-scarlet-and-violet-rotom-phone-review-pokedex) — 도감이 가로 책장, 생태 사진, 스크롤 지연
- 근거 5: [공식 Z-A](https://legends.pokemon.com/en-us/news/adventure) — 도감 앱에서 울음·서식·상세
- 근거 6: [The Verge Z-A](https://www.theverge.com/games/801113/pokemon-legends-za-rotom-phone-pokedex-review) — UI가 더 단순, SV 스케우어모피즘을 줄임
- 근거 7: `app/ui/index.html` — 촬영 후 확인, 상세 등록, 실물 네/아니오
- 결론: 세로 Note9에는 Z-A식 단순 도감 + 로토무 도감식 말하는 얼굴 + 웹의 촬영 확인 순서가 맞다. SV 책장은 가로 화면용이라 쓰지 않는다.
- 미확인: 인게임 UI hex, 애니 방송 화면
- 연결: `docs/specs/Note9_UIUX_상세분석_2026-12-24.md`

---

### R-20261224-003 — 촬영 가이드 필요성, 원래 얼굴, 포켓몬 GO 조작

- 조사일(KST): 2026-12-24 09:47
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `app/ui/assets/rotom-core.svg`, `app/ui/index.html`, `app/agents/pokedex_agent/tools/tool_ocr_ondevice.py`, `android/.../MainActivity.kt`
- 판단해야 하는 사항: 웃는 네모 대신 원래 얼굴을 쓸지, 노란 칸·카드명 영역·«준비» 표시가 필요한지, UI 조작을 포켓몬 GO에 맞출지
- 검색/열람 수행 여부: 실제 확인. 포켓몬 GO 인게임 화면 hex와 픽셀 배치는 공식 스크린샷 파일을 받지 못해 미검증
- 근거 1: `app/ui/assets/rotom-core.svg` — 웹 헤더가 쓰는 원래 추상 얼굴. 둥근 기기, 크림 화면, 검은 눈, 청록 눈동자
- 근거 2: `app/ui/index.html` 85–87행 lens-readout은 «준비»와 «후보 점수 --». 직전 와이어프레임의 «채움 --»은 웹 문구를 잘못 옮긴 것
- 근거 3: `tool_ocr_ondevice.py` 55–62, 83–91행 — 웹 OCR은 전체 사진과 상단 이름 띠(왼쪽 10%, 위 8%, 너비 80%, 높이 18%)를 따로 읽어 합친다
- 근거 4: `MainActivity.kt` 986–997행 — Android ML Kit은 촬영 파일 전체를 읽는다. 이름 띠를 자르지 않는다. 노란 칸·«카드명 영역»은 조준용 그림이다
- 근거 5: [Pokémon GO Help — Map View](https://niantic.helpshift.com/hc/en/6-pokemon-go/faq/84-what-is-the-map-view/?hl=en.) — 첫 화면은 지도. 도감은 메인 메뉴 안
- 근거 6: [Pokémon GO Help — Catch](https://niantic.helpshift.com/hc/en/6-pokemon-go/faq/102-finding-catching-wild-pokemon/?p=ios) — 조우 화면은 대상이 가운데, 주 동작이 아래 가운데. 튜토리얼 문구를 화면에 계속 두지 않음
- 근거 7: [Pokémon GO Help — Pokédex](https://niantic.helpshift.com/hc/en/6-pokemon-go/faq/124-viewing-the-pokedex/) — 잡은 종은 색, 본 종은 실루엣, 못 본 종은 번호. 검색은 돋보기
- 근거 8: [Pokémon GO Hub 2025-02-07](https://pokemongohub.net/post/news/new-pokemon-go-pokedex-update-live/) — 2025 도감 개편. 지역 진행 막대, 미등록 실루엣. 공식 도움말은 격자 열 수를 적지 않음
- 근거 9: [Dittobase Pokédex V2](https://www.dittobase.com/pokemon-go/guides/pokedex-v2-now-live-in-pokemon-go) — 지역 목록, 잡은 수, 종 상세
- 서로 다른 주장: 빨간 뚜껑은 고전 도감·직전 와이어프레임과 맞고, 크림·주황·청록은 웹 토큰과 맞다. GO 지도 초록·파랑은 이 앱 테마가 아니다
- 결론: (사실) 웃는 크림 네모는 저장소 원래 얼굴이 아니다. (사실) Android는 노란 칸을 잘라 OCR하지 않는다. (사실) «준비 / 채움 --»과 상시 안내 말은 조우 화면에 필요 없다. (추정) GO처럼 카메라가 화면을 채우고 셔터가 엄지 자리에 있으면 Note9 한 손이 편하다. 실기 시험은 미실시
- 미확인 항목: GO 인게임 hex, 2025 도감 격자 열 수 공식 수치, Note9에서 새 배치 실사용
- 연결 결정: D-20261224-002

---

### R-20261224-004 — 노트9 안에서 실행할 대화 모델과 실행 프로그램

- 조사일(KST): 2026-12-24 13:01
- 조사자/실행 모델: Claude (claude-opus-5-6, 설정 기준)
- 대상 환경: 노트9 SM-N960N, Android 10, Exynos 9810, 메모리 5.5GB. CPU 기능 목록에 dotprod와 fp16이 없다(`/proc/cpuinfo`)
- 판단해야 하는 사항: 앱이 직접 실행할 수 있는 방법, 한국어 소형 모델, 실제 속도
- 근거 1: [llama.cpp b13680](https://github.com/ggml-org/llama.cpp/releases/tag/b13680) — 안드로이드 arm64 배포 파일에 dotprod 없는 CPU용 라이브러리(`android_armv8.0_1`)가 있다. 노트9에서 이 파일이 선택되는 것을 확인했다
- 근거 2: [llama.cpp PR 32142](https://github.com/ggml-org/llama.cpp/pull/32142) — dotprod 없는 CPU의 Q4_0, Q8_0 속도 개선. 2026-11-24 병합
- 근거 3: [LiteRT-LM 1847](https://github.com/google-ai-edge/LiteRT-LM/issues/1847) — 비슷한 CPU에서 강제 종료되는 문제가 열려 있다. 노트9에서는 시험하지 않았다
- 근거 4: [Kanana 라이선스](https://huggingface.co/kakaocorp/kanana-2-1.3b-instruct/blob/main/LICENSE) — 기기에 넣어 제3자에게 제공하려면 별도 허가가 필요하다
- 측정 조건: 빠른 코어 4개, 질문 12개, 예시를 넣은 지시문. 메모리는 프로세스 최고값(VmHWM)

| 모델 | 입력 처리(토큰/초) | 생성(토큰/초) | 첫 질문 뒤 답이 끝날 때까지 | 메모리 | 한국어 답변 |
| --- | ---: | ---: | ---: | ---: | --- |
| Qwen3.5 0.8B Q4_0 | 60.1 | 14.0 | 1.3~3.6초 | 0.95GB | 부족 |
| LFM2.5 1.2B Q4_0 | 25.0 | 8.1 | 11~20초 | 1.3GB | 부족. 콘센트 질문에 안전하다고 답함 |
| Kanana 2-o 1.3B Q4_K_M | 12.4 | 4.7 | 4.4~7.6초(긴 이야기 14.9초) | 1.4GB | 쓸 만함 |
| 위 모델을 Q4_0으로 변환 | 21.0 | 7.2 | 3.0~5.6초 | 1.8GB | 쓸 만하나 약점 질문을 틀림 |

- 미확인: 앱 안에서의 속도, 카메라나 낭독과 함께 쓸 때의 속도, 12개 이외의 질문, 어린이의 실제 말투
- 연결 결정: DECISION_LOG의 "로토무 자유 대화를 앱 안에서 실행"

---

### R-20261224-005 — 로토무 TTS가 마음에 들지 않는 원인

- 조사일(KST): 2026-12-24 13:16
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `RotomTtsVoice.kt`, `RotomVoiceController.kt`, `RotomNarrator.kt`, `RotomTtsVoiceTest.kt`. Note9는 Claude 시험 중이라 기기 소리와 목소리 목록은 조회하지 않음
- 판단해야 하는 사항: 지금 앱이 고르는 목소리, 음높이, 말끝, 낭독 문장이 왜 로토무답게 들리지 않는지
- 검색/열람 수행 여부: 실제 확인. Note9 스피커 청취는 미실시
- 근거 1: `RotomTtsVoice.kt` 18–31, 90–96행 — 우선 목소리 `ko-kr-x-ism-local`, 음높이 1.28, 빠르기 1.15, 말끝 «로토!» 음높이 1.5. 이름에 `female`이 없으면 여성 감점이 없다
- 근거 2: 같은 파일 점수 규칙을 이름만으로 다시 계산함. `ism-local` 77점, `koc-local`·`kod-local` 17점. Google 한국어 이름에는 `male` 글자가 없어 남성 가점이 붙지 않음
- 근거 3: [Google TTS v2 voices-list-r1.proto](https://dl.google.com/dl/android/tts/v2/voices-list-r1.proto) — 2026-12-24 내려받음. `ko-kr-x-ism-phone-hmm` 옆에 `female`이 있음
- 근거 4: [XDA 2014](https://xdaforums.com/t/q-google-tts-voices-download-link.2969700/) — `ko-kr-x-ism-phone-hmm-r2.zvoice`를 Korean female로 적음
- 근거 5: [클리앙 2019](https://www.clien.net/service/board/park/13223734) — `ko-KR-ism-wavenet-female_1`, `koc` male_1, `kob` female_2, `kod` male_2. 2019 Actions 샘플 mp3는 2026-12-24에 404
- 근거 6: [flutter_tts 예시 2023](https://luvris2.tistory.com/807) — `ko-kr-x-ism-local`을 한국어 여성 음성으로 적음
- 근거 7: [Android TextToSpeech.setPitch](https://developer.android.com/reference/android/speech/tts/TextToSpeech#setPitch(float)) — 1.0이 보통 높이. 1보다 크면 소리를 높임
- 근거 8: `RotomNarrator.kt` 40–45행 — «정보를 읽는다-로», «~이다», «~다». `pieces()`가 `-로`를 «로토!»로 바꿈. 시험 입력 한 줄에 «로토!»가 두 번 나옴
- 근거 9: `data/rotom_character.md` — 남성 톤 더빙 이미지, `-로`는 자연스러울 때만, `~로토`는 가끔, 강의체 금지. 공식 성우 복제 금지
- 서로 다른 주장: 일부 엔진 목록에는 `ko-kr-x-ism#male_1-local`도 있다. 앱이 고정한 이름은 접미사 없는 `ism-local`이다. Note9에 실제로 깔린 이름과 성별 표지는 이번에 확인하지 못함
- 결론: (사실) 코드는 여성으로 기록된 `ism` 목소리를 최우선으로 고르고, 그 위에 음높이를 올린다. (사실) 남성 가점은 Google 한국어 이름에 적용되지 않는다. (사실) 낭독 문장은 캐릭터 문서의 말투와 다르다. (추정) 그래서 높은 여성 안내 방송처럼 들릴 가능성이 크다. 실제 소리는 듣지 못함
- 미확인 항목: Note9 `getVoices()` 목록과 `gender=` 표지, 스피커 청취, 견본 2·4번의 원래 소리 파일
- 연결 결정: 없음. 목소리 변경은 사용자 확인 전

---

### R-20261224-006 — 남성 TTS 적용과 애니 울음소리 파일 유무

- 조사일(KST): 2026-12-24 13:33
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: Note9 `SM_N960N`, Google TTS `googletts.google-speech-apk_20261123.02_p0.1028560934`, 앱 `ko-kr-x-koc-local`
- 판단해야 하는 사항: 고친 앱이 Note9에서 남성 한국어 목소리를 고르는지, 애니 울음소리 파일이 있는지
- 검색/열람 수행 여부: 실제 확인. 스피커 소리는 에이전트가 듣지 못함
- 근거 1: Note9 logcat `RotomTtsVoice: voice=ko-kr-x-koc-local pitch=1.0 rate=1.0` (2026-12-24 13:33:17). `dumpsys audio`에서 `CONTENT_TYPE_SPEECH` 재생이 `started`
- 근거 2: 저장소 `data/local_audio/cries`, 앱 assets, Note9 `filesDir`에 울음소리 파일 없음
- 근거 3: [PokeAPI/cries README](https://github.com/PokeAPI/cries) — 2026-12-24 확인. 게임 울음소리이며 애니 울음소리가 아님
- 근거 4: Note9 피카츄 발견 화면에서 «울음소리»를 누르면 «애니 울음소리 파일이 아직 없어-로.»가 표시됨. 게임 기계음은 재생되지 않음
- 결론: (사실) 고친 앱은 Note9에서 `koc-local`을 고르고 음높이·빠르기 1.0으로 읽는다. (사실) 애니 울음소리 파일은 아직 없다. (미확인) 사용자 청취 평가
- 미확인 항목: 사용자가 들은 목소리 느낌, 넣을 애니 울음소리 파일의 권리와 출처
- 연결 결정: DECISION_LOG 2026-12-24 13:33 목소리·울음소리

---

### R-20261224-007 — 피카츄 검색 중복, 애니 울음소리 팩, 빌드 경로

- 조사일(KST): 2026-12-24 13:41
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `data/dex.sqlite`, `DexRepository.searchByName`, `MainActivity.search`, Note9 `SM_N960N`
- 판단해야 하는 사항: 피카츄 검색이 여러 줄인 이유, 넣을 수 있는 애니 울음소리 범위, 앱이 그 파일을 읽는지
- 검색/열람 수행 여부: 실제 확인. 스피커 소리는 에이전트가 듣지 못함
- 근거 1: `data/dex.sqlite`에서 `pokemon_id=25` 모습이 17개. 이름은 모두 피카츄. `searchByName`이 종 이름으로 모든 모습을 돌려줌
- 근거 2: `name_aliases`의 `pikachu`·`피카츄`도 모습마다 한 줄씩 있음. `MainActivity.search`가 `match` 결과를 모습 ID로만 합침
- 근거 3: [Faz540 README](https://raw.githubusercontent.com/Faz540/pokemon-anime-cries-recomp-mod/main/README.md) — 2026-12-24 확인. 영어 애니에서 추출했다고 적음. 1·2세대 완료, 3세대는 개발 중. MIT는 코드에만 해당하고 음원 권리는 원 권리자에게 있음
- 근거 4: [Leoocast README](https://raw.githubusercontent.com/Leoocast/cry-manager-gen1recomp-mod/main/README.md) — Anime Cries Gen 1, 151개. 이번 팩은 Faz540을 씀
- 근거 5: 로컬 팩 `data/local_audio/cries`에 `1.mp3`–`251.mp3` 251개. 피카츄 파일 15,552바이트, 길이 약 1.81초
- 근거 6: 첫 빌드 APK는 `assets/cries/25.mp3`만 있었고 플레이어는 `local_audio/cries/{id}`를 읽음. Gradle 복사 경로를 고친 뒤 APK에 `assets/local_audio/cries` 251개
- 근거 7: Note9 검색 `pikachu` 결과 한 줄, `0025`. 울음소리 버튼 뒤 MediaPlayer가 크기 15552 파일을 열고 재생을 마침. 없음 안내는 없음. TTS 로그 `voice=ko-kr-x-koc-local pitch=1.14 rate=1.06`
- 서로 다른 주장: Leoocast 팩이 더 깨끗하다는 Faz540 작성자 말이 있으나, 이번 청취 비교는 하지 않음
- 결론: (사실) 검색 중복은 모습 단위 조회 때문이다. (사실) 1–251번 애니 울음소리를 가족용 팩에 넣었고 피카츄는 Note9에서 재생됐다. (사실) 252–1025번은 확인된 묶음이 없다. (미확인) 사용자 청취 평가
- 미확인 항목: 한국 더빙 울음소리 묶음, 3세대 이후 애니 울음소리 묶음, 사용자가 들은 목소리와 울음소리
- 연결 결정: DECISION_LOG 2026-12-24 13:41

---

### R-20261224-008 — 피카츄 모습 정보와 3세대 이후 애니 울음소리

- 조사일(KST): 2026-12-24 14:12
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `data/dex.sqlite`, Note9 `SM_N960N`, 로컬 울음소리 팩 `data/local_audio/cries`
- 판단해야 하는 사항: 검색을 종마다 한 줄로 둔 뒤에도 거다이맥스·지역 모습을 보여 줄 수 있는지, 알로라 피카츄가 게임에 있는지, 3세대 이후 애니 울음소리를 넣을 수 있는지
- 검색/열람 수행 여부: 실제 확인. 스피커 소리는 에이전트가 듣지 못함
- 근거 1: `data/dex.sqlite`에서 피카츄 모습은 17개다. 기본, 옷 6개, 모자 8개, 파트너, 거다이맥스. 알로라 피카츄 행은 없다. 알로라 모습은 라이츄(`alola`, 전기·에스퍼, 0.7m, 21kg)에 있다
- 근거 2: [포켓몬코리아 도감 피카츄 거다이맥스](https://www.pokemonkorea.co.kr/pokedex/view/38) — 2026-12-24 확인. 공식 표기는 「거다이맥스의 모습」, 키 21.0m~, 몸무게 ???.?kg. 도감 DB의 1000kg는 이 공식 표기와 다르다
- 근거 3: [포켓몬코리아 라이츄 알로라의 모습](https://www.pokemonkorea.co.kr/sun_moon/menu80?mode=view&number=1628&stype1=&stype2=) — 2026-12-24 확인. 알로라 라이츄는 전기·에스퍼 타입이다
- 근거 4: [PokeAPI pokemon-form/zarude-dada](https://pokeapi.co/api/v2/pokemon-form/zarude-dada/) — 2026-12-24 확인. 한국어 모습 이름은 「아빠」
- 근거 5: [Faz540 저장소](https://github.com/Faz540/pokemon-anime-cries-recomp-mod)와 [릴리스 API](https://api.github.com/repos/Faz540/pokemon-anime-cries-recomp-mod/releases) — 2026-12-24 14:08 전후 확인. 최신 배포는 v2.0.0이며 1·2세대만 들어 있다. 3세대는 개발 중이라고 README에 적혀 있다
- 근거 6: [thoru72/Pokemon-cries-anime](https://github.com/thoru72/Pokemon-cries-anime) Gen3 `1-Treecko.wav`를 내려받아 확인. 8비트, 모노, 11025Hz, 0.502초. README는 GBA 삽입용이라고 적는다. 애니 원음으로 보지 않았다
- 근거 7: Note9에서 `pikachu` 검색 결과는 피카츄 한 줄, `0025`. 상세에 알로라 안내, 알로라캡, 거다이맥스의 모습(키 21m~, 몸무게 ???.?kg), 파트너의 종족값 차이가 보였다. 라이츄 상세에서 알로라의 모습을 누르면 전기·에스퍼, 키 0.7m, 몸무게 21kg로 바뀌었다
- 근거 8: APK `assets/local_audio/cries` 파일 251개. `25.mp3` 15552바이트, `251.mp3` 있음, `252` 없음
- 서로 다른 주장: 포켓몬코리아 거다이맥스 페이지 본문 일부는 기본 피카츄 키·몸무게를 보여 주었다. 같은 확인에서 view/38은 거다이맥스 키 21.0m~와 몸무게 ???.?kg를 보여 주었다. 화면에는 view/38 표기를 썼다
- 결론: (사실) 게임 자료에 알로라 피카츄는 없다. (사실) 상세 화면에서 피카츄의 다른 모습과 라이츄의 알로라 모습을 확인할 수 있다. (사실) 확인된 애니 울음소리 팩은 여전히 1–251번이다. (미확인) 「알로라 피카츄」 한글 검색, 사용자 청취, 3세대 이후 애니 원음 묶음
- 미확인 항목: 한국 더빙 울음소리, 로그인 없이 받을 수 없는 포켓몬 3D 애니 울음소리 묶음, 일부 모습 한국어 이름의 공식 페이지 대조
- 연결 결정: DECISION_LOG 2026-12-24 14:12

---

### R-20261224-009 — 252번 이후 애니 울음소리 묶음 후보

- 조사일(KST): 2026-12-24 14:14
- 조사자: Claude 스레드
- 판단해야 하는 사항: 252~1025번 울음소리를 채울 애니 음성 묶음이 있는지
- 확인 방법: Modrinth API로 설명을 읽고, 압축 파일의 목차만 읽어 `data/dex.sqlite`의 영어 이름과 맞췄다. 음원은 내려받지 않았고 듣지도 않았다.
- 근거 1: [Animon](https://modrinth.com/resourcepack/animon) 0.6.4(2026-07-07), `Animon.zip` 18,374,165바이트, CC BY-NC-SA 4.0 표기. 252번 이후 774종 중 712종의 파일이 있다. 세대별로 3세대 135/135, 4세대 107/107, 5세대 153/156, 6세대 66/72, 7세대 67/88, 8세대 88/96, 9세대 96/120이다.
- 근거 2: [Original Anime Cries for Cobblemon](https://modrinth.com/resourcepack/original-anime-cries-for-cobblemon) 1.0.0(2026-04-11), `Cobblemon_Sounds.zip` 11,864,753바이트, All Rights Reserved 표기. 1~5세대만 있다. Animon에 없는 5세대 3종이 여기에 있다.
- 근거 3: [Pokémon3D Anime Cries](https://forum.pokemon3d.net/resources/70/) 1.345. 로그인이 필요하고, 팬이 직접 녹음한 소리가 섞여 있다고 적혀 있다.
- 근거 4: 현재 팩의 `233.mp3`(폴리곤2)는 `137.mp3`(폴리곤)와 같은 파일이다.
- 결론: (사실) 파일 이름 기준으로 252번 이후를 대부분 채울 수 있는 후보가 있다. (미확인) 각 파일이 실제 애니 음성인지, 게임 소리나 팬 녹음이 섞였는지, 일본판인지 영어판인지. 묶음에 적힌 이용 조건이 원 음원의 권리까지 허락하는 것은 아니다.
- 다음 단계: 사용자가 내려받기를 승인하면 받아서 소리를 검사한 뒤 팩에 넣는다.

---

### R-20261224-010 — Animon 음원 검사, 한국판 울음소리, 저장소 공개 여부

- 조사일(KST): 2026-12-24 14:26
- 조사자: Claude 스레드
- 근거 1: Animon.zip을 내려받아 SHA-512가 Modrinth 표기와 같음을 확인했다. 철자가 다른 폴더 5개를 이어 252번 이후 717종을 찾았다.
- 근거 2: PokeAPI 게임 울음소리와 두 방법으로 비교했다. 스펙트로그램 상관값은 717종 최고 0.868이고, 같은 소리를 다시 압축한 대조 시험은 최저 0.939다. 파형 상관값은 1~251번과 717종을 합쳐 최고 0.314이고, 대조 시험은 최저 0.446이다. 같은 게임 녹음은 찾지 못했다. 게임 소리를 크게 변형한 경우는 이 방법으로 놓칠 수 있다.
- 근거 3: Animon 배포 페이지는 CC BY-NC-SA 4.0, 압축 파일 안 README는 개인 사용만 허용하고 수정을 금지한다. 두 표기가 서로 다르다.
- 근거 4: `gh repo view` 결과 `atozwizard/poketdogam`은 공개 저장소다.
- 근거 5: [Bulbapedia 한국의 포켓몬](https://bulbapedia.bulbagarden.net/wiki/Pokémon_in_South_Korea) 검색 요약은 한국판이 일본판을 바탕으로 만들어진다고 적는다. 나무위키 검색 요약에는 리자몽과 뮤츠의 한국판 소리가 따로 있다는 설명이 있다. 원문은 열어 보지 않았다.
- 결론: (사실) 한국판 울음소리 묶음은 찾지 못했다. (추정) 한국판이 일본판 소리를 그대로 쓰는 포켓몬이 있을 수 있어 우선순위는 한국판, 일본판, 영어판 순서가 알맞다. (미확인) 포켓몬별 한국판 재녹음 목록, Animon이 어느 나라 판인지, 사용자 청취.

---

### R-20261224-011 — 모습별 공식 그림이 Android 상세에서 바뀌지 않던 원인

- 조사일(KST): 2026-12-24 14:28
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `OfficialArtwork.kt`, `RotomScreens.kt`, `data/dex.sqlite`, 로컬 캐시 `data/raw/pokeapi`, Note9 `SM_N960N`
- 판단해야 하는 사항: 검색을 종마다 한 줄로 둔 뒤, 기본·알로라·가라르·거다이맥스를 골라도 그림이 같은 이유와, 모습마다 다른 공식 그림 주소가 있는지
- 검색/열람 수행 여부: 실제 확인. GitHub 공식 그림 주소는 2026-12-24 14:26 전후 HEAD로 확인
- 근거 1: 수정 전 `OfficialArtwork.url(pokemonId)`와 `DexPicture`는 전국도감 번호만 받았다. 발견 화면과 도감 상세가 `detail.pokemonId`만 넘겨서, 모습을 골라도 같은 그림을 받았다. 웹은 이미 `official_artwork_url(pokemon_id, form_name)`로 모습을 구분한다(`app/dex/official_artwork.py`)
- 근거 2: PokeAPI sprites 공식 그림. [52.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/52.png) 115809바이트, [10107.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10107.png) 111563바이트, [10161.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10161.png) 104418바이트, [10200.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10200.png) 73018바이트. 피카츄 [25.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/25.png), 거다이맥스 [10199.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10199.png), 알로라캡 [10099.png](https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10099.png). 모두 HTTP 200
- 근거 3: `data/dex.sqlite`의 `pokemon_forms`에서 1–1025번 모습은 1351개, 기본이 아닌 모습은 326개다. `FormArtworkIds.kt`는 그중 322개에 공식 그림 번호를 둔다. 표에 없는 모습은 코라이돈 `limited-build`·`swimming-build`, 미라이돈 `aquatic-mode`·`low-power-mode` 네 가지다. 이 네 가지는 공식 그림 주소가 없어 기본 모습 그림으로 돌아간다. 이전에 만들었던 HOME 주소는 원격 확인에서 404라서 표에 넣지 않았다
- 근거 4: Note9 화면. 나옹 기본은 크림색, 알로라의 모습은 회색, 가라르의 모습은 강철 타입 그림, 거다이맥스의 모습은 긴 나옹 그림이었다. 피카츄 기본은 서 있는 그림, 거다이맥스의 모습은 앉은 거다이맥스 그림, 알로라캡은 모자를 쓴 그림이었다
- 코드/실험 증거: `OfficialArtwork.urlFor`, `DexPicture(..., formName)`, `FieldGapTargetsTest.formArtworkUrlChangesWithAlolaGalarAndGmax`. `./gradlew testDebugUnitTest` 77개 실패 0
- 서로 다른 주장: 없음
- 결론: (사실) 그림이 바뀌지 않은 이유는 상세 화면이 종 번호 그림만 받았기 때문이다. (사실) 나옹의 알로라·가라르·거다이맥스와 피카츄의 거다이맥스·알로라캡은 Note9에서 그림이 바뀌었다. (사실) 공식 그림이 없는 네 가지 모습은 기본 그림이 남는다
- 미확인 항목: 322개 모습 전부를 Note9에서 하나씩 눌러 보지는 않았다. 검색 목록 작은 그림은 종마다 기본 모습만 보여 준다
- 연결 결정: DECISION_LOG 2026-12-24 14:28

---

### Animon 음원의 언어 표본 검사

- 조사일(KST): 2026-12-24 14:39
- 조사자: Claude 스레드
- 방법: 이름이 언어마다 다른 19종을 Whisper small로 받아 적었다. 소리는 재생하지 않았다.
- 결과: 나무지기 "Trico"(Treecko), 아차모 "Torchy"(Torchic), 도치마론 "CHECK PAN"(Chespin), 울머기 "Dabble"(Sobble)처럼 영어 이름에 가까운 결과가 여러 개 나왔다. 일본 이름에 가까운 결과는 없었다.
- 결론: (추정) Animon은 주로 영어판이다. 사용자가 영어판을 쓰지 말라고 했으므로 252번 이후 717종도 교체 대상이다. 울음소리가 짧아 받아 적기가 부정확하므로 종마다 확정한 것은 아니다.
- 음량: 1~251번 파일의 소리 크기는 가장 작은 것과 큰 것이 약 14dB 차이 난다. 교체할 때 252번 이후처럼 맞춰야 한다.

---

### 로토무 대화의 지시문과 생성 설정 비교

- 조사일(KST): 2026-12-24 14:49
- 조사자: Claude 스레드
- 방법: 맥에서 앱과 같은 버전(llama.cpp b13680)과 같은 모델(Kanana 2 1.3B Q4_K_M)로 답을 만들었다. 아이가 물을 만한 질문 40개를 3번씩, 지시문마다 답 120개를 정규식으로 셌다. 고른 지시문은 다른 질문 40개와 포켓몬 19종(답 228개)으로도 확인했다.
- 결과(답 120개 기준): 이전 지시문은 "피쿠치"처럼 깨진 이름 2건, 끊긴 답 1건이었다. 이전 지시문에서 반복 억제만 끄면 깨진 이름 6건, 끊긴 답 3건이었다. 고른 지시문은 깨진 이름, 존댓말, 끊긴 답이 모두 0건이었다.
- 짧게 줄인 지시문은 깨진 이름 25건, 존댓말 3건이어서 쓰지 않았다. 문장 길이와 예시 순서가 결과를 크게 바꾼다.
- 남은 한계: 도감에 없는 이야기를 지어낼 때가 있다(예: 이름의 유래, 바닷물이 짠 까닭). 끝말잇기와 퀴즈는 규칙을 지키지 못한다. 같은 질문에도 답이 매번 다르다.
- 미확인: 노트9에서 새 지시문의 답과 걸리는 시간은 재지 않았다. 입력은 약 373토큰이다. 정규식 검사는 놓친 것이 있을 수 있다.
- 연결 결정: DECISION_LOG 2026-12-24 14:49

---

### R-20261224-012 — 공식 한국 애니 영상에서 고른 울음소리

- 조사일(KST): 2026-12-24 15:16
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `data/local_audio/cries`, `LocalAudioPlayer.kt`, 포켓몬 공식 채널 `UCAhmOb9JWkI2HV_KIe9X_3A`, Whisper small, Note9는 이번 조사에서 재생하지 않음
- 판단해야 하는 사항: 공식 한국 영상에서 사람 대사 없이 해당 포켓몬이 우는 구간을 고를 수 있는지
- 검색/열람 수행 여부: 실제 확인. YouTube 채널 검색과 `yt-dlp` 메타데이터, 내려받은 화면 프레임, Whisper small 한국어 받아쓰기
- 근거 1: 채널 영상은 모두 `포켓몬 공식 채널 Pokémon Korea, Inc.`이다. `XraPyZW4_tY`는 언어 태그 `ko`다. 매력 모음 여러 편은 언어 태그가 비어 있으나 Whisper가 한국어로 받아 적었다. 확인한 주소는 SOURCE.txt에 적었다.
- 근거 2: `LocalAudioPlayer`는 `.mp3`, `.wav`, `.ogg`, `.m4a` 순서로 찾는다. 같은 번호에 `.mp3`를 두면 기존 `.ogg`보다 먼저 재생한다.
- 근거 3: 화면과 받아쓰기. 럭키 `9hc5GjSlcOE` 1.22–2.14초 「럭키!」, 1.2초와 1.6초에 입이 열려 있다. 전룡 `XraPyZW4_tY` 17.36–17.98초 「전룡!」, 17.4–18.2초에 전룡이 있고 사람 자막은 없다. 마휘핑 `vI9nJvw0aR0` 12.00–14.00초 「마휘!」, 12.4–13.0초에 마휘핑만 있고 입이 열려 있다. 뜨아거 `RC4_vfF21mk` 24.16–26.38초, 24.0–25.4초에 뜨아거가 입을 크게 벌리고 노래한다. 몸지브림 `T3iOmb2bWAs` 24.5–25.5초에 입이 열려 있고 25.7초부터는 리코 얼굴이다. 꾸왁스 `E4Eg-_iykzc` 0.00–2.54초 「구악쇼!」, 1.2초에 입이 열려 있다.
- 근거 4: 잘라 낸 파일의 Whisper 결과는 럭키 「야쥬이이 it's」, 전룡 빈 결과, 마휘핑 「많이」, 뜨아거 「와아」, 몸지브림 빈 결과, 꾸왁스 「액션!」이다. 짧은 울음소리는 받아쓰기가 맞지 않는다.
- 서로 다른 주장과 반례: 전룡 10.86–11.26초와 메타몽 58초대는 사람 자막이나 대사가 있어 쓰지 않았다. 누오·수댕이·나오하·빠모트는 사람 말이나 다른 포켓몬이 겹쳐 바꾸지 않았다. 테라파고스 매력 모음은 「하하!」만 받아 적혔고 입이 열린 고립 구간을 확인하지 못했다.
- 결론: (사실) 위 6종은 공식 한국 채널 영상에서 해당 포켓몬이 화면에 있는 구간을 잘랐다. (추정) 한국 더빙에서 이름을 외치는 울음이다. (미확인) 사용자 청취, 배경음 분리, 나머지 종의 한국판 구간.
- 미확인 항목 및 다음 확인 방법: 노트9에서 Galaxy Buds3 FE로 6종을 듣는다. 음량은 바꾸지 않는다. 맥북 스피커는 쓰지 않는다.
- 연결 결정: DECISION_LOG 2026-12-24 15:16

---

### 로토무 대화 준비 시간과 저장 파일

- 조사일(KST): 2026-12-24 15:32
- 조사자: Claude 스레드(계획 담당 보조 에이전트의 검토를 받음)
- 대상: llama.cpp b13680 서버, Kanana 2 1.3B Q4_K_M. 노트9와 맥에서 실제 실행.
- 근거 1(노트9): 대화 창을 열 때 지시문 약 373토큰을 읽는 데 28.1초 걸렸다. 읽은 결과를 `/slots/0?action=save`로 저장하고 `restore`로 불러오면 같은 포켓몬은 2.0초였다. 다른 포켓몬은 25.8초로 줄지 않았다. 파일은 146~156MB였다.
- 근거 2(맥, 서버 로그): 다른 포켓몬에서 줄지 않은 까닭은 이 모델이 SWA(최근 토큰만 기억에 남기는 방식, `n_swa = 1024`)이기 때문이다. 로그에 "forcing full prompt re-processing due to lack of cache data (likely due to SWA…)"가 나왔다. 파일 160MB 가운데 107MB는 중간 저장(context checkpoint) 4개였다.
- 근거 3(맥): `--swa-full --ctx-checkpoints 0`으로 실행하면 앞부분이 같은 만큼 다시 썼고(372토큰 중 121토큰), 파일은 49MB였다. 설명: [llama.cpp PR 13194](https://github.com/ggml-org/llama.cpp/pull/13194), [서버 설명서](https://github.com/ggml-org/llama.cpp/blob/master/tools/server/README.md).
- 근거 4(맥): 포켓몬 자료를 예시 뒤의 대화 한 쌍으로 옮기면 공통 부분 293토큰을 다시 쓰고, 포켓몬 자료 67~86토큰만 새로 읽었다. 공통 파일은 40MB였다.
- 근거 5(맥, 질문 80개를 3번씩): 자료를 옮긴 지시문은 존댓말 1건, 끊긴 답 0건, 깨진 이름 0건이었다(옮기기 전 0, 0, 0). 답 내용은 비슷했다. 예시 뒤에 system 메시지를 하나 더 두는 방법은 모델의 대화 틀이 거절했다(HTTP 500).
- 미확인: `--swa-full`을 쓸 때 노트9의 메모리와 답 속도. 새 순서의 노트9 준비 시간. 정규식 검사는 놓친 것이 있을 수 있다.
- 연결 결정: DECISION_LOG 2026-12-24 15:32

---

### R-20261224-013 — 1세대 공식 영상에서 고른 한국판·일본판 울음소리

- 조사일(KST): 2026-12-24 21:12
- 조사자/실행 모델: Composer (세부 버전 확인 불가)
- 대상 코드/환경: `data/local_audio/cries`, 포켓몬 코리아 채널 `UCAhmOb9JWkI2HV_KIe9X_3A`, 포켓몬 공식 YouTube `UC_SI1j1d8vJo_rYMV5o_dRg`, Whisper small, 노트9는 연결되지 않아 재생하지 않음
- 판단해야 하는 사항: 한국 공식 영상이 없으면 일본 공식 영상으로 영어 출처 파일을 바꿔도 되는지
- 검색/열람 수행 여부: 실제 확인. 채널 목록, `yt-dlp` 내려받기, 화면 프레임, Whisper small
- 근거 1: 한국판으로 바꾼 번호는 36 픽시 `d8EZsmx1BRI` 7.45–8.12초, 39 푸린 `voTOvYH802I` 0.58–1.18초, 59 윈디 `VmZp3YTBd30` 4.30–5.80초, 129 잉어킹 `ONvbwT6wcr8` 41.00–43.15초다. 각 구간에서 해당 포켓몬만 보이고 대화 자막은 없다. 픽시 8.15초부터는 두 마리가 나와 8.12초에서 잘랐다.
- 근거 2: 일본판으로 바꾼 번호는 23 아보 `dgQ1o1Mo8pU` 5.70–6.80초, 79 야돈 `q24OshLfwoc` 56.10–57.60초, 94 팬텀 `Zluac6Tw8tQ` 23.90–25.40초다. 각 구간에서 해당 포켓몬만 있고 입이 열려 있다. 한국 공식 채널 목록에서 이 세 종의 고립 애니 구간은 찾지 못했다.
- 근거 3: 망나뇽 한국 극장판 `pTBcUjauEpY` 826초를 2초 간격 화면으로 봤다. 망나뇽이 사람과 같이 있거나 다른 포켓몬이 섞여 고립 울음 구간을 확인하지 못했다. 149번은 바꾸지 않았다.
- 서로 다른 주장과 반례: 포니타 일본 영상 `6U_L3vWjl7s`, 탕구리 짧은 영상 `rJIEDrbJXVA`, 어니부기 짧은 영상 `ZThEKPR1574`는 입이 닫혀 있거나 사람·다른 포켓몬이 섞여 쓰지 않았다.
- 결론: (사실) 위 7종은 화면으로 확인한 구간을 잘랐다. (추정) 한국판 4종은 한국 더빙 울음, 일본판 3종은 일본판 울음이다. (미확인) 사용자 청취, 1세대 나머지, 2세대 이후.
- 미확인 항목 및 다음 확인 방법: 노트9에서 Galaxy Buds3로 듣는다. 음량은 바꾸지 않는다. 맥북 스피커는 쓰지 않는다.
- 연결 결정: DECISION_LOG 2026-12-24 21:12

---

<!-- 아래에 새 조사를 시간순으로 추가. 출처의 정확한 버전·URL·검증 조건 필수. -->

## 2026-12-25 00:27 KST 도감 글 자료(습성, 사는 곳, 먹이)

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 판단해야 하는 사항: 1,025종의 습성, 사는 곳, 먹이를 출처 있는 자료만으로 채울 수 있는지
- 근거 1: 로컬 PokeAPI 캐시 `data/raw/pokeapi/pokemon-species/{번호}.json`([PokeAPI 설명서](https://pokeapi.co/docs/v2#pokemon-species)). 분류(`genera`)는 1,025종 모두 한국어가 있다. 904번은 "침붕포켓몬몬"이라는 오타가 있어 "침붕포켓몬"으로 고쳤다.
- 근거 2: 같은 캐시의 도감 설명은 898종이 한국어로 있다. 899~1025번은 영어 설명을 읽고 한국어로 썼다.
- 근거 3: 사는 곳 분류(`habitat`)는 1~386번에만 있다. 설명에 사는 곳이 없는 156종은 이 분류로 채웠다.
- 방법: 설명 원문을 옮기지 않고, 적힌 사실만 읽어 짧은 문장으로 새로 썼다. 원문과 15글자 이상 이어서 같은 곳은 없다(자동 검사).
- 결과: 습성 979종, 사는 곳 677종, 먹이와 힘 383종, 재미있는 이야기 1,010종. 넷 다 빈 종은 없다. 습성, 사는 곳, 먹이가 모두 없고 재미있는 이야기만 있는 종은 34종이다.
- 용량: 앱용 도감 DB는 2,412,544바이트에서 2,678,784바이트가 됐다. gzip으로 압축하면 894,123바이트에서 986,991바이트로 약 0.09MB 늘었다.
- 미확인: 사람이 1,025종의 문장을 모두 읽어 보지는 않았다. 대화 모델이 늘어난 자료를 읽는 시간은 재지 않았다.
- 연결 결정: DECISION_LOG 2026-12-25 00:27

## 2026-12-25 00:34 KST 도감 글 빈칸 보충(게임 속 출현 장소)

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 근거 1: PokeAPI 출현 장소 `https://pokeapi.co/api/v2/pokemon/{번호}/encounters`([설명서](https://pokeapi.co/docs/v2#pokemon-location-areas)). 사는 곳이 빈 348종을 확인했고 238종에 자료가 있었다. 9세대와 히스이지방 자료는 없었다.
- 근거 2: PokeAPI에 없는 종은 [Bulbapedia](https://bulbapedia.bulbagarden.net/)의 공개 API로 각 포켓몬 문서의 "Game locations" 항목을 확인했다(187종 가운데 186종). 문장은 옮기지 않고 장소만 참고했다.
- 근거 3: PokeAPI 캐시의 영어판 도감 설명. 습성 7종, 먹이 37종, 사는 곳 7종을 새로 썼다.
- 쓰는 방법: 게임 속 장소는 "게임에서는 …에서 만날 수 있어."로 적어 도감 설명과 구분했다. 지명을 잘못 옮기지 않도록 지방 이름, 도로 번호, 지형으로 적었다. 도로 번호는 PokeAPI 자료와 자동으로 비교해 어긋난 것이 없었다.
- 결과: 빈칸은 사는 곳 348종에서 63종, 습성 46종에서 39종, 먹이 642종에서 605종으로 줄었다. 게임 속 장소로 채운 종은 278종이다.
- 남은 빈칸: 사는 곳은 대부분 진화로만 얻거나 행사로만 받는 종이다. 습성은 대부분 패러독스 포켓몬과 전설의 포켓몬이다.
- 미확인: 9세대와 히스이지방 장소는 자료 한 곳만 보고 적었다.

## 2026-12-25 00:46 KST 도감 이야기 빈칸 보충(공식 한국어 도감, 나무위키)

- 공식 한국어 도감: `https://pokemonkorea.co.kr/pokedex/view/` 아래의 쪽을 받아 빈칸이 있는 종과 899번 이후 설명을 읽었다. 810번 이후는 모든 종의 설명을 찾았다. 주소의 번호는 도감 번호와 다르다(예: 1025는 809번 멜메탈).
- 899번 이후 문장을 공식 설명과 비교해 숫자 표현 네 곳(941, 948, 956, 1003번)을 고쳤다.
- 나무위키: 자동 접속이 막혀(403) 우회하지 않았다. 검색 결과에 나온 내용만 읽었고 문서 전체는 읽지 못했다. 판마다 내용이 다를 수 있다.
- 나무위키에서 쓴 문서: 유크시, 예지호수, 레지기가스, 비크티니, 메로엣타, 디안시, 시공의 뒤틀림, 마기아나, 제라오라, 멜탄, 멜메탈, 고릴타, 에이스번, 인텔리레온, 데스판, 레지에레키, 레지드래고, 패러독스 포켓몬 각 문서(984~987, 989~995, 1005, 1020번), 코라이돈, 미라이돈, 굽이치는물결, 무쇠잎새, 드닐레이브, 나메일, 무스틈니, 고고트, 두파팡, 이벨타르.
- 게임이나 만화영화에만 나오는 내용은 문장에 "게임에서는", "만화영화에서는"을 붙였다. 소문과 잡지 기사는 "전해져", "잡지에 나왔어"로 썼다.
- 근거를 찾지 못한 항목은 비워 두었다.

## 2026-12-25 00:59 KST 한국판 로토무 말투와 노트9 내장 음성의 차이

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 자료: 성우 정주원 채널의 [작고 시끄러운 로봇(포켓몬스터-로토무)](https://www.youtube.com/watch?v=CHNzKn-3roc), 55초, 2024-03-06 게시. 자동 자막과 Whisper small로 대사를 받아썼다.
- 방법: Praat(parselmouth)로 높이와 길이를 쟀다. 내장 음성은 노트9의 `synthesizeToFile`로 소리 없이 파일로 뽑아 쟀다. 영상의 소리를 음성 모델의 학습이나 참고 음성으로 쓰지 않았다.
- 빠르기: 영상은 대사 10개 중 8개가 초당 5.5~7.1음절이다. 내장 음성 1.14배는 초당 약 6.8음절이라 이미 비슷하다.
- 높이: 영상 본문의 중간값은 대사에 따라 242~410Hz, 내장 음성 1.38은 약 179Hz다. `setPitch` 값에 비례해 높이가 오른다.
- 말끝: 영상의 "로토"는 본문보다 높고 끝이 올라가거나 유지되며 앞말에 바로 붙는다. 지금 앱은 앞에서 약 0.24초 쉬고 낮아지며 끝난다.
- 배경음: 대사 대부분에 말소리보다 약 17~20dB 작은 배경음악이 있다.
- 한계: `setPitch`는 한 번에 읽는 말 전체의 높이만 바꾼다. 말끝을 올리려면 파일로 뽑아 이어 붙이고 높이를 바꾼 뒤 재생해야 한다. 10초 분량을 만드는 데 노트9에서 약 1~1.6초가 걸렸다.

## 2026-12-25 01:02 KST 도감 설명 보충 3차의 출처

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 자료: [Bulbapedia](https://bulbapedia.bulbagarden.net/)의 포켓몬별 문서(생태 글과 게임 출현 장소, 공개 API로 받음), 앞서 받아 둔 게임 도감 설명(영어).
- 방법: 먹이가 빈 596종의 글에서 먹이와 관련된 문장을 찾았다. 246종에서 관련 문장이 나왔고, 그중 뜻이 분명한 것만 쉬운 한국어로 새로 썼다. 원문은 저장소에 넣지 않았다.
- 게임이나 만화영화에만 나오는 내용은 "게임에서는", "만화영화에서는"을 붙였다.
- 사는 곳을 찾지 못한 진화형은 게임에서 만날 수 있는 장소로 채웠다.
- 한계: 먹이 441종, 사는 곳 5종, 습성 2종은 근거를 찾지 못해 비워 두었다. Bulbapedia는 이용자들이 함께 쓰는 자료이며 공식 자료가 아니다.

## 2026-12-25 01:07 KST 한국판 로토무 말소리의 파형 분석

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 자료: 바로 앞 기록의 55초 영상. 억양은 대사 6개, 음색은 대사 10개로 쟀다. 배경음과 효과음이 큰 33.0~44.7초는 음색과 억양 계산에서 뺐다. 배경음악은 700Hz 위에서 말소리보다 15~22dB, 300~700Hz에서 약 12dB, 300Hz 아래에서 4dB 작다. 그래서 300Hz 아래 값은 믿기 어렵다.
- 억양: 영상은 문장 처음이 가운데보다 약 4반음 낮고 끝의 "로토"가 약 2.5반음 높다. 지금 앱은 끝이 약 3.8반음 낮다.
- 음색: 300Hz~8kHz 전체와 견준 대역별 세기에서 지금 앱은 3~5kHz가 약 15dB, 5~8kHz가 약 24dB 약하다. 이 비교는 녹음 압축과 원래 편집의 영향도 받는다.
- 효과: 약 14.1ms 늦은 같은 소리가 겹쳐 있다. 말소리 구간 다섯 곳에서 같은 시간으로 나왔고, 첫 효과음 구간과 내장 음성에는 없었다. 세기는 원래 소리의 0.1~0.15배로 추정한다. 뚜렷한 울림(잔향)과 기계적인 떨림은 찾지 못했다.
- 견본 결과(같은 대사 6개): 대역별 세기 차이 평균이 12.5dB에서 카 8.0dB, 타 3.8dB로 줄었다. 억양 곡선 차이는 4.1반음에서 카 2.9반음, 타 3.0반음으로 줄었다. 가운데 높이는 영상 372Hz, 지금 160Hz, 카 204Hz, 타 275Hz다.
- 방법의 한계: 성우 음원은 말투와 효과의 수치를 재는 데만 썼다. 목소리 학습이나 음색 변환은 하지 않았다. 사람이 듣고 평가한 결과가 아니다.

## 2026-12-25 01:46 KST 로토무가 말을 잘못 알아듣는 원인과 시험 결과

- 조사자/실행 모델: Claude Opus 5.6(claude-opus-5-6)
- 코드에서 찾은 원인: (가) 음성 인식 후보를 3개 요청하고 첫 번째만 썼다. (나) 이름은 글자가 똑같을 때만 찾았다. 이름을 못 찾으면 "고부기 약점이 뭐야"에 화면의 포켓몬으로 답했다. (다) "세", "어디 사라", "집이 어디야" 같은 짧은 말과 소리 나는 대로 적힌 말을 질문으로 보지 않았다. (라) 대화 창을 닫은 뒤 늦게 온 인식 결과에도 답할 수 있었다.
- 이름 힌트: `EXTRA_BIASING_STRINGS`는 [Android API 33 변경 목록](https://developer.android.com/sdk/api_diff/33/changes/android.speech.RecognizerIntent)에 새로 들어온 항목이다. 노트9는 API 29라서 쓸 수 없다.
- 발음 비교: 한국어 이름을 자모 편집 거리로 고치는 [연구](https://www.koreascience.kr/article/CFKO201408355727254.pdf)가 있다. 검색 결과의 요약만 읽었고 본문은 확인하지 않았다.
- 시험 방법: 맥의 한국어 합성 음성(Yuna)을 소리 없이 파일로 만들고, 음높이를 올리고 잡음을 섞은 것 두 가지를 더했다. 맥에 있던 Whisper small로 후보를 5개까지 뽑았다. 화면에는 묻지 않은 다른 포켓몬이 떠 있다고 두었다. 문장부호는 뺐다.
- 결과(고치기 전 → 후):
  - 이름을 넣은 질문 190번: 바로 맞게 답함 23 → 101, 맞는 이름으로 되물음 0 → 38, 틀린 답 82 → 2, 틀린 이름으로 되물음 0 → 11, 이름을 다시 말해 달라고 함 0 → 8, 대화 모델로 넘어감 85 → 30
  - 이름 없는 짧은 질문 87번: 맞게 답함 15 → 45
  - 위험하거나 다친 말 38번: 안전 문장 32 → 35. 남은 3번은 모두 "세제 먹어도 돼?"이며 후보 어디에도 "세제"가 없었다.
  - 일상 이야기 60번: 이름으로 잘못 바꾼 일 0 → 0
  - 동물과 물건 이야기 24번: 필요 없이 되물음 0 → 7
- 한계: 노트9의 Google 음성 인식과 실제 아이 목소리로 잰 값이 아니다. 결과를 보며 규칙을 고쳤으므로 처음 듣는 문장에서는 이보다 낮을 수 있다. 전체 205문장 중 이름을 넣은 질문은 앞쪽 일부만, 일상 이야기와 동물 이야기는 목소리 두 가지로만 쟀다.
- 확인하지 못한 것: 노트9 인식의 인터넷 사용 여부에 따른 정확도 차이, 블루투스 이어폰을 쓸 때 어느 마이크로 듣는지, 로토무의 목소리를 마이크가 다시 듣는지. 앱에는 블루투스 마이크를 고르는 코드가 없다. 01:44에 노트9의 미디어 소리는 블루투스 기기로 나가고 있었다.
- 자료: Git에 올리지 않는 `data/raw/rotom_hearing_test/`.
