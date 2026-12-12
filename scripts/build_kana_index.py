"""Build a memory-mappable surface -> reading index from the bundled azooKey dictionary."""
from pathlib import Path
import math
import struct
import sys


def build(dictionary, output):
    best = {}
    for path in sorted((dictionary / "louds").glob("*.loudstxt3")):
        data = path.read_bytes()
        slots, = struct.unpack_from("<H", data)
        positions = [*struct.unpack_from(f"<{slots}I", data, 2), len(data)]
        for start, stop in zip(positions, positions[1:]):
            count, = struct.unpack_from("<H", data, start)
            if not count:
                continue
            kana, *words = data[start + 2 + count * 10:stop].decode().split("\t")
            if not 1 <= len(kana) <= 30 or not all(0x30A1 <= ord(c) <= 0x30FC for c in kana):
                continue
            for i, word in enumerate(words[:count]):
                if not 1 <= len(word) <= 30 or not any("\u3400" <= c <= "\u9fff" for c in word):
                    continue
                left, _, _, score = struct.unpack_from("<HHHf", data, start + 2 + i * 10)
                # Standalone words outrank incomplete adjective stems on a bare selection.
                if left == 11:
                    score -= 2.0
                if math.isfinite(score) and (word not in best or score > best[word][0]):
                    best[word] = score, kana
    if not best:
        raise ValueError("Missing azooKey dictionary")
    # Little-endian offsets, then UTF-8 surface, tab, katakana. No hash collisions.
    entries = bytearray()
    offsets = [0]
    for word, (_, kana) in sorted(best.items()):
        entries.extend((word + "\t" + kana).encode())
        offsets.append(len(entries))
    with output.open("wb") as stream:
        stream.write(struct.pack("<I", len(best)))
        stream.write(struct.pack(f"<{len(offsets)}I", *offsets))
        stream.write(entries)
    print(f"Kana readings: {len(best)} entries, {output.stat().st_size} bytes")


if __name__ == "__main__":
    build(Path(sys.argv[1]), Path(sys.argv[2]))
