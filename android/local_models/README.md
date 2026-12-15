# Note 9 온디바이스 GGUF (미커밋)

이 디렉터리와 기기 `filesDir/local_models/` 에는 `Qwen3-0.6B` / `Qwen2.5-0.5B` 등
GGUF를 **다운로드해 둘 자리**만 둔다. 수백 MB 가중치는 Git에 넣지 않는다.

## 권장 로드 순서

1. Wi‑Fi에서 Hugging Face 등에서 `Q4_K_M` GGUF를 받아 `android/local_models/` 또는
   앱 `filesDir/local_models/` 에 저장한다.
2. Termux에서 `llama.cpp` 서버를 띄운다. 예: `llama-server -m … -c 2048 --port 8080`
3. 앱에서 **로컬 LLM (Termux HTTP)** 스위치를 켠다.
   기본 엔드포인트는 `http://127.0.0.1:8080/completion` 이다.
   SharedPreferences `local_llm_endpoint` 또는 환경변수 `ROTOM_LOCAL_LLM_URL` 로 바꿀 수 있다.
4. 서버가 없거나 실패하면 앱은 `buildNarration` 템플릿 + Android TTS로 폴백한다.

상세 근거는 `docs/specs/온디바이스_무료티어_계획.md` 부록 A·A.4를 본다.
