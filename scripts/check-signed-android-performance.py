#!/usr/bin/env python3
"""Compare coarse emulator regressions on the same runner."""
import json
from pathlib import Path
import re
from statistics import median
import sys


def integer(text, expression, label):
    match = re.search(expression, text, re.MULTILINE)
    if match is None:
        raise ValueError(f"Missing {label} in Android instrumentation")
    return int(match.group(1))


def startup(text):
    return integer(text, r"^TotalTime:\s*(\d+)\s*$", "launch TotalTime")


def memory(text):
    return integer(text, r"^\s*TOTAL PSS:\s*(\d+)", "total process PSS")


def compare(baseline, candidate):
    # Detect substantial regressions on one emulator. Radio, battery and AI
    # model measurements on phones are distinct from these launch samples.
    budget = {
        "cold_start_ms": baseline["cold_start_ms"] * 1.5 + 500,
        "idle_pss_kib": baseline["idle_pss_kib"] * 1.25 + 32768,
        "after_cycles_pss_kib": baseline["after_cycles_pss_kib"] * 1.25 + 32768,
    }
    return [name for name, limit in budget.items() if candidate[name] > limit]


def collect(root, name):
    return {
        "cold_start_ms": median(startup((root / f"{name}-cold-{n}-launch.txt").read_text()) for n in range(1, 4)),
        "idle_pss_kib": memory((root / f"{name}-idle-memory.txt").read_text()),
        "after_cycles_pss_kib": memory((root / f"{name}-after-cycles-memory.txt").read_text()),
    }


if __name__ == "__main__":
    if sys.argv[1] == "--self-test":
        assert startup("Status: ok\nTotalTime: 319\nWaitTime: 460\n") == 319
        assert memory("\n   TOTAL PSS: 151582            TOTAL RSS: 271973") == 151582
        reference = {"cold_start_ms": 600, "idle_pss_kib": 100000, "after_cycles_pss_kib": 120000}
        assert not compare(reference, reference)
        assert compare(reference, reference | {"cold_start_ms": 1500}) == ["cold_start_ms"]
        assert compare(reference, reference | {"after_cycles_pss_kib": 210000}) == ["after_cycles_pss_kib"]
        print("PASS: signed emulator startup/memory comparison")
    else:
        root = Path(sys.argv[1])
        baseline = collect(root, "baseline")
        candidate = collect(root, "final")
        regressions = compare(baseline, candidate)
        result = {"baseline": baseline, "candidate": candidate, "regressions": regressions}
        (root / "performance.json").write_text(json.dumps(result, indent=2) + "\n")
        print(json.dumps(result))
        if regressions:
            raise SystemExit("Signed emulator performance regression: " + ", ".join(regressions))
