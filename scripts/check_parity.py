"""Count reviewed capabilities and optionally verify the cited emulator scenarios."""
import re
import sys
from collections import Counter
from pathlib import Path


def main():
    document = Path(__file__).resolve().parents[1] / "docs" / "FunctionalParity.md"
    body = document.read_text(encoding="utf-8")
    counts = Counter()
    ids = set()
    scenarios = set()
    for line in body.splitlines():
        if not line.startswith("| ") or line.startswith(("| 编号", "| ---")):
            continue
        code, name, result, evidence, notes = [s.strip() for s in line.strip("|").split("|")]
        if not re.fullmatch("[A-Z][0-9]{2}", code) or code in ids or not name or not notes:
            sys.exit(f"Invalid row: {line}")
        ids.add(code)
        if result == "未计" and evidence == "待验":
            counts["待验"] += 1
        elif result == "计入" and evidence in {"源码", "界面", "单测"}:
            counts[evidence] += 1
        elif result == "计入" and re.fullmatch(r"`[^`]+`(?:、`[^`]+`)*", evidence):
            scenarios.update(re.findall(r"`([^`]+)`", evidence))
            counts["设备"] += 1
        else:
            sys.exit(f"Invalid evidence: {line}")

    total = len(ids)
    score = total - counts["待验"]
    if not total:
        sys.exit("No parity rows")
    summary = f"{score} / {total} 项计入，约 {score / total:.1%}"
    print(summary, dict(counts))
    if summary not in body:
        sys.exit("Update the summary in FunctionalParity.md")
    if len(sys.argv) > 1:
        lines = Path(sys.argv[1]).read_text(encoding="utf-8").splitlines()
        passed = {line[5:] for line in lines if line.startswith("PASS ")}
        missing = scenarios - passed
        if missing or "PARITY PASSED" not in lines or any(s.startswith("FAIL ") for s in lines):
            sys.exit(f"Invalid device run. Missing scenarios: {sorted(missing)}")
        print(f"{len(scenarios)} cited scenarios verified, {len(passed)} passed")
    if score * 10 < total * 9:
        sys.exit("Below 90%")


if __name__ == "__main__":
    main()
