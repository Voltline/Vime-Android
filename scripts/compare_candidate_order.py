"""Compare the first five displayed candidates with the iOS sample."""
import re
import sys
from pathlib import Path


def read_rows(path):
    rows = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.startswith("REF "):
            continue
        _, enabled, keys, values = line.split(" ", 3)
        pair = (enabled, keys)
        if pair in rows:
            sys.exit(f"Duplicate {pair} in {path}")
        # The device test separately checks the exact date in the device zone.
        if keys == "kyou":
            values = re.sub(r"\b\d{4}/\d{2}/\d{2}\b", "<today>", values)
        rows[pair] = values.split("|")
    return rows


def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 scripts/compare_candidate_order.py <device.log>")
    reference = read_rows(Path(__file__).resolve().parents[1] / "docs/ios-candidates.txt")
    actual = read_rows(Path(sys.argv[1]))
    if not reference or reference.keys() != actual.keys():
        sys.exit(f"Check samples: {reference.keys() ^ actual.keys()}")
    first = same = exact = 0
    for key, expected in reference.items():
        result = actual[key]
        first += expected[0] == result[0]
        same += sorted(expected) == sorted(result)
        exact += expected == result
        if result != expected:
            print(*key, "iOS", expected, "Android", result)
    count = len(reference)
    print(f"Top 1: {first}/{count}, Top 5 unordered: {same}/{count}, ordered: {exact}/{count}")
    if exact != count:
        sys.exit(1)


if __name__ == "__main__":
    main()
