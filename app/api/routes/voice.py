# Run: python app/api/routes/voice.py
import json
import os
from pathlib import Path
import re
import sys
from urllib import error as urllib_error
from urllib import request as urllib_request


PROJECT_ROOT = Path(__file__).resolve().parents[3]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from fastapi import APIRouter, HTTPException
from fastapi.responses import FileResponse, JSONResponse, Response

from app.agents.pokedex_agent.tools.tool_local_dex import get_local_dex
from app.dex.official_artwork import (
    find_local_cry_file,
    find_local_narration_file,
    narration_audio_url_for_pokemon,
)
from app.schemas.api import (
    NarrationRequest,
    NarrationResponse,
    VoicePreviewRequest,
    VoicePreviewResponse,
    VoiceStatusResponse,
    VoiceTTSRequest,
)
from app.voice.narration import build_narration

router = APIRouter(tags=["voice"])

VOICE_POLICY = [
    "개인용(아빠-아들 장난감 모드)에서는 로컬 오디오 팩과 선택적 로컬 TTS 훅을 사용할 수 있으며, 오디오 파일은 저장소에 커밋하지 않는다.",
    "공개 배포(POKETDOGAM_PUBLIC_RELEASE=1) 시 공식 로토무 또는 특정 성우 음색 모방은 자동으로 차단된다.",
    "직접 제작하거나 허가받은 음성, 또는 합성/배포가 허용된 공개 라이선스 음성만 배포 자산으로 사용한다.",
    "기본 런타임은 브라우저 speechSynthesis이며, ROTOM_LOCAL_TTS_URL이 설정된 경우에만 로컬 TTS 프록시를 사용한다.",
]

ALLOWED_STYLES = {"electric_device", "bright_guide", "machine_pulse"}

CRY_MEDIA_TYPES = {
    ".mp3": "audio/mpeg",
    ".wav": "audio/wav",
    ".ogg": "audio/ogg",
    ".m4a": "audio/mp4",
}

LOCAL_TTS_TIMEOUT_SECONDS = 15.0


def _is_public_release() -> bool:
    """공개 배포 모드(POKETDOGAM_PUBLIC_RELEASE=1) 활성화 여부를 반환한다."""
    return os.getenv("POKETDOGAM_PUBLIC_RELEASE", "").strip().lower() in {
        "1",
        "true",
        "yes",
    }


def _local_tts_url() -> str:
    """로컬 음성 합성 서버 주소(ROTOM_LOCAL_TTS_URL)를 환경 변수에서 읽는다."""
    return os.getenv("ROTOM_LOCAL_TTS_URL", "").strip()


@router.get("/voice/status", response_model=VoiceStatusResponse)
def voice_status() -> VoiceStatusResponse:
    """현재 음성 정책 상태와 로컬 TTS 프록시 가용 여부를 반환한다."""
    public_release = _is_public_release()
    local_tts_available = bool(_local_tts_url())
    return VoiceStatusResponse(
        stage="pre_device_preview",
        runtime="local_tts_proxy" if local_tts_available else "browser_speech_synthesis",
        original_ai_voice_allowed=True,
        official_audio_extraction_allowed=False,
        official_voice_mimicry_allowed=not public_release,
        local_tts_available=local_tts_available,
        policy=VOICE_POLICY,
    )


@router.get("/voice/cry/{pokemon_id}")
def voice_custom_cry(pokemon_id: int) -> FileResponse:
    """로컬 개인용 오디오 팩에 저장된 커스텀 포켓몬 울음소리 파일을 제공한다.

    data/local_audio/cries/{pokemon_id}.{mp3,wav,ogg,m4a} 파일이 없으면 404를 반환한다.
    """
    cry_path = find_local_cry_file(pokemon_id)
    if cry_path is None:
        raise HTTPException(status_code=404, detail="Local custom cry file not found")
    media_type = CRY_MEDIA_TYPES.get(cry_path.suffix.lower(), "application/octet-stream")
    return FileResponse(path=cry_path, media_type=media_type)


@router.get("/voice/narration-audio/{pokemon_id}")
def voice_local_narration_audio(pokemon_id: int) -> FileResponse:
    """로컬 개인용 오디오 팩에 저장된 사전 렌더링 한국어 낭독 오디오 파일을 제공한다.

    data/local_audio/narration/{pokemon_id}.{mp3,wav,ogg,m4a} 파일이 없으면 404를 반환한다.
    """
    narration_path = find_local_narration_file(pokemon_id)
    if narration_path is None:
        raise HTTPException(status_code=404, detail="Local narration audio file not found")
    media_type = CRY_MEDIA_TYPES.get(
        narration_path.suffix.lower(), "application/octet-stream"
    )
    return FileResponse(path=narration_path, media_type=media_type)


@router.post("/voice/tts")
def voice_local_tts(request: VoiceTTSRequest) -> Response:
    """ROTOM_LOCAL_TTS_URL로 로컬 TTS 요청을 프록시해 오디오 바이트를 반환한다.

    환경 변수가 설정되지 않았거나 로컬 TTS 서버에 연결할 수 없으면 503과
    {"available": false}를 반환해 UI가 브라우저 speechSynthesis로 폴백하도록 한다.
    """
    tts_url = _local_tts_url()
    if not tts_url:
        return JSONResponse(
            status_code=503,
            content={
                "available": False,
                "detail": "ROTOM_LOCAL_TTS_URL is not configured",
            },
        )

    payload = json.dumps(
        {
            "text": _clean_preview_text(request.text),
            "style": request.style if request.style in ALLOWED_STYLES else "electric_device",
            "pitch": request.pitch,
            "speed": request.speed,
        }
    ).encode("utf-8")
    req = urllib_request.Request(
        tts_url,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib_request.urlopen(req, timeout=LOCAL_TTS_TIMEOUT_SECONDS) as upstream:
            audio_bytes = upstream.read()
            raw_content_type = upstream.headers.get("Content-Type", "audio/wav")
            media_type = raw_content_type.split(";")[0].strip() or "audio/wav"
            if not media_type.startswith("audio/"):
                media_type = "audio/wav"
            return Response(content=audio_bytes, media_type=media_type)
    except (urllib_error.URLError, TimeoutError, OSError) as exc:
        return JSONResponse(
            status_code=503,
            content={
                "available": False,
                "detail": f"Local TTS server unavailable: {exc}",
            },
        )


@router.post("/voice/narration", response_model=NarrationResponse)
def voice_narration(request: NarrationRequest) -> NarrationResponse:
    detail = get_local_dex().get_form(request.form_id)
    if detail is None:
        raise HTTPException(status_code=404, detail="Local dex form not found")
    pokemon_id = int(detail["pokemon_id"])
    return NarrationResponse(
        form_id=str(detail["form_id"]),
        pokemon_id=pokemon_id,
        name_ko=str(detail["name_ko"]),
        narration_text=build_narration(detail),
        grounded_fields=["types", "weaknesses", "evolutions", "stats.bst"],
        dataset_version=str(detail["source_meta"]["dataset_version"]),
        narration_audio_url=narration_audio_url_for_pokemon(pokemon_id),
    )


@router.post("/voice/preview", response_model=VoicePreviewResponse)
def voice_preview(request: VoicePreviewRequest) -> VoicePreviewResponse:
    style = request.style if request.style in ALLOWED_STYLES else "electric_device"
    return VoicePreviewResponse(
        stage="pre_device_preview",
        runtime="browser_speech_synthesis",
        preview_text=_clean_preview_text(request.text),
        style=style,
        pitch=request.pitch,
        speed=request.speed,
        policy=VOICE_POLICY,
    )


def _clean_preview_text(text: str) -> str:
    cleaned = re.sub(r"\s+", " ", text).strip()
    return cleaned[:240] or "분석 완료다-로."


def main() -> None:
    print(voice_status().model_dump())


if __name__ == "__main__":
    main()
