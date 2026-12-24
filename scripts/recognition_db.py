"""사진 인식 자료를 만들거나 재는 스크립트가 기본으로 쓸 도감 DB를 고른다.

도감 DB는 두 개다.
- `data/dex.sqlite`: 저장소에 커밋하는 32MB DB. 앱 빌드, 웹 서버, 테스트가 쓴다.
- `data/dex.full.sqlite`: 인식 자료를 늘린 약 156MB DB. GitHub의 100MB 제한 때문에
  Git에서 제외하며, 이 파일이 있는 PC에서만 쓴다.
"""

from __future__ import annotations

from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
COMMITTED_DB = "data/dex.sqlite"
FULL_DB = "data/dex.full.sqlite"


def default_recognition_db(project_root: Path = PROJECT_ROOT) -> str:
    """큰 DB가 있으면 그 경로를, 없으면 커밋된 DB 경로를 프로젝트 기준으로 돌려준다.

    새로 내려받은 저장소에는 큰 DB가 없다. 없는 경로를 그대로 쓰면 SQLite가 빈 파일을
    새로 만들 수 있으므로 파일이 있는지 먼저 확인한다.
    """
    return FULL_DB if (project_root / FULL_DB).is_file() else COMMITTED_DB
