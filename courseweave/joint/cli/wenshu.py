#!/usr/bin/env python3
"""文枢教学 CLI。先在本机预览，只有 submit --send 会写入教学草稿。"""
import sys

sys.dont_write_bytecode = True
from wenshu_cli.main import main

if __name__ == "__main__":
    raise SystemExit(main())
