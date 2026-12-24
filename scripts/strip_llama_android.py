"""llama.cpp 배포 파일에서 디버그 정보만 빼고 실행에 필요한 부분은 그대로 옮긴다.

NDK의 llvm-strip을 대신한다. 메모리에 올라가는 영역과 동적 섹션 정보는 바꾸지 않는다.
사용법: strip_elf.py 원본 결과
"""
import struct
import sys


def strip(src: str, dst: str) -> None:
    """64비트 리틀엔디언 ELF의 메모리 적재 구간과 섹션 표만 남긴다."""
    data = open(src, "rb").read()
    if data[:6] != b"\x7fELF\x02\x01":
        raise SystemExit(f"64비트 ELF가 아닙니다: {src}")
    phoff, shoff = struct.unpack_from("<QQ", data, 32)
    phnum = struct.unpack_from("<H", data, 56)[0]
    shnum, shstr = struct.unpack_from("<HH", data, 60)
    end = phoff + 56 * phnum
    for i in range(phnum):
        fields = struct.unpack_from("<IIQQQQQQ", data, phoff + 56 * i)
        end = max(end, fields[2] + fields[5])
    heads = [list(struct.unpack_from("<IIQQQQIIQQ", data, shoff + 64 * i)) for i in range(shnum)]
    keep = [i for i, h in enumerate(heads) if i == 0 or h[2] & 2 or i == shstr]
    index = {old: new for new, old in enumerate(keep)}
    out = bytearray(data[:end])
    table = heads[shstr]
    names = data[table[4]:table[4] + table[5]]
    name_at = len(out)
    out += names
    out += b"\0" * (-len(out) % 8)
    new_shoff = len(out)
    for i in keep:
        h = heads[i][:]
        if i == shstr:
            h[4] = name_at
        h[6] = index.get(h[6], 0)
        if h[7] < shnum and h[2] & 0x40:
            h[7] = index.get(h[7], 0)
        out += struct.pack("<IIQQQQIIQQ", *h)
    struct.pack_into("<Q", out, 40, new_shoff)
    struct.pack_into("<HH", out, 60, len(keep), index[shstr])
    open(dst, "wb").write(out)


if __name__ == "__main__":
    strip(sys.argv[1], sys.argv[2])
