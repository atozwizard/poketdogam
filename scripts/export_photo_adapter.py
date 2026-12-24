"""실물 사진 보정 자료(npz)를 안드로이드 앱이 읽는 이진 파일로 바꾼다.

보정 자료에는 사진이 없다. 공개 사진과 게임 그림의 특징값으로 학습한 숫자만 들어 있다.
학습 과정과 측정 결과는 docs/analysis/실물사진_인식_실험_2026-12-24.md에 있다.
읽는 쪽은 PhotoAdapter.kt이며, 순서나 자료형을 바꾸면 두 파일을 함께 고쳐야 한다.

사용 예:
    python scripts/export_photo_adapter.py 입력.npz data/vision/photo_adapter.bin
"""

from __future__ import annotations

from pathlib import Path
import struct
import sys

import numpy as np

MAGIC = b"PKPA"
VERSION = 1


def export_photo_adapter(source: Path, output: Path) -> int:
    """보정 자료를 리틀 엔디언 이진 파일로 쓰고 파일 크기를 돌려준다.

    Raises:
        ValueError: 배열 크기가 서로 맞지 않거나 숫자가 아닌 값이 있는 경우.
    """
    data = np.load(source)
    mean, species = data["mq"], data["cls"]
    dim, count = len(mean), len(species)
    expected = {"Rs": dim, "Rq": dim * dim, "Ps": count, "Pq": count * dim, "w": dim, "b": 1}
    for name, size in expected.items():
        if data[name].size != size or not np.isfinite(data[name]).all():
            raise ValueError(f"보정 자료의 {name} 값이 올바르지 않습니다.")
    payload = b"".join(
        [
            MAGIC,
            struct.pack("<3i", VERSION, dim, count),
            mean.astype("<f4").tobytes(),
            data["Rs"].astype("<f4").tobytes(),
            species.astype("<i4").tobytes(),
            data["Ps"].astype("<f4").tobytes(),
            data["w"].astype("<f4").tobytes(),
            struct.pack("<f", float(data["b"])),
            data["Rq"].astype("i1").tobytes(),
            data["Pq"].astype("i1").tobytes(),
        ]
    )
    output.write_bytes(payload)
    return len(payload)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    print(export_photo_adapter(Path(sys.argv[1]), Path(sys.argv[2])), "bytes")
