#!/usr/bin/env python3
"""Backport Xiph opusfile 0a4cd796 to the pinned native submodule (CVE-2022-47021)."""
from pathlib import Path
import sys


if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-opusfile-fix.py TELEGRAM_SOURCE")

path = Path(sys.argv[1]) / "TMessagesProj/jni/third_party/xiph/opusfile/src/opusfile.c"
source = path.read_text(encoding="utf-8")
for allocation in (
    "  buffer=(unsigned char *)ogg_sync_buffer(&_of->oy,_nbytes);",
    "    buffer=ogg_sync_buffer(&_of->oy,(long)_initial_bytes);",
):
    if source.count(allocation + "\n") != 1:
        raise SystemExit("Pinned opusfile allocation moved; review the upstream backport")
    indent = allocation[:len(allocation) - len(allocation.lstrip())]
    guard = indent + "if(OP_UNLIKELY(buffer==NULL))return OP_EFAULT;"
    if allocation + "\n" + guard + "\n" not in source:
        source = source.replace(allocation + "\n", allocation + "\n" + guard + "\n", 1)
path.write_text(source, encoding="utf-8")
print("PASS: opusfile propagates allocation failure at both affected call sites")
