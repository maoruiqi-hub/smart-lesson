#!/usr/bin/env python3
"""Build a local stdio connector. No account access, config installation or network I/O."""
from pathlib import Path
import argparse
import json
import os
import shutil
import sys
import tempfile

from wenshu_cli.common import load_json, require, Problem
from wenshu_cli.transport import SCHEMA


def build(out, drafts=False, plans=(), question_file=None, api_port=18138, web_port=15438):
    require(0 < api_port < 65536 and 0 < web_port < 65536, "请核对本机服务端口")
    base = Path(__file__).resolve().parent
    args = ["-B", str(base / "wenshu.py"), "mcp"]
    for file in plans:
        data = load_json(file)
        require(isinstance(data, dict) and data.get("schema") == SCHEMA, "请先生成文枢本地预览")
        args += ["--plan", str(file.resolve())]
    if question_file:
        from wenshu_cli.inventory import MAX_FILE, quarantine
        from wenshu_cli.common import read_member
        file = Path(question_file).absolute()
        require(not quarantine(file.name), "请选获准使用的脱敏练习文件")
        digest = read_member(file.parent, file.name, MAX_FILE, collect=False)[0]
        args += ["--question-file", str(file), "--expected-file", digest]
    if drafts:
        args.append("--allow-drafts")
    meta = load_json(base / "连接器" / "connector-meta.json")
    require(not out.exists() and not out.resolve().is_relative_to(base / "连接器"),
            "输出目录已存在或位于连接器模板内。请另选目录")
    server = {"type": "stdio", "command": sys.executable, "args": args,
              "env": {"WENSHU_TOKEN": "${WENSHU_TOKEN}", "WENSHU_BASE_URL": f"http://127.0.0.1:{api_port}",
                      "WENSHU_WEB_PORT": str(web_port)}}
    shutil.copytree(base / "连接器", out, ignore=shutil.ignore_patterns(".*"))
    config = out / "mcp.json"
    with config.open("x", encoding="utf-8") as stream:
        json.dump({"mcpServers": {meta["source"]: server}}, stream, ensure_ascii=False, indent=2)
        stream.write("\n")
    return config


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="从桌面连接器模板生成本机 Agent 连接目录。无需填入凭证，不自动安装。")
    parser.add_argument("--api-port", type=int, default=18138)
    parser.add_argument("--web-port", type=int, default=15438)
    parser.add_argument("--out", type=Path, help="一个尚不存在的本机目录")
    parser.add_argument("--allow-drafts", action="store_true", help="允许暂存方案供教师预览")
    parser.add_argument("--question-file", type=Path, help="教师选定的单份脱敏练习文件，变更后须重新生成配置")
    parser.add_argument("--plan", type=Path, action="append", default=[], help="启动时预选的本机预览，可重复")
    args = parser.parse_args()
    os.umask(0o077)
    try:
        folder = args.out or Path(tempfile.mkdtemp(prefix="wenshu-")) / "wenshu-teaching-local"
        conf = build(folder, args.allow_drafts, args.plan, args.question_file, args.api_port, args.web_port)
        print("已开放预览，仍需教师在网页确认送审。" if args.allow_drafts else "已生成只读工具配置。")
        print("本机配置  " + str(conf))
        print("目录含脚本和预选文件的绝对路径。请留在本机，不要发到平台。")
    except Problem as exc:
        sys.exit(str(exc))
    except (ValueError, TypeError, KeyError, OSError):
        sys.exit("无法生成本机配置，请检查输入文件和新目录权限。")
