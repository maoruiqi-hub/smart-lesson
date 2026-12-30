"""The manifest is a local aid. Only explicitly picked, re-hashed excerpts can appear in a proposal."""
from collections import Counter, defaultdict
import os
from pathlib import Path, PurePosixPath
import re

from .common import Problem, key, normalized, read_member, require, sensitive, sha
from .extract import FORMATS, MAX_FILE, extract

SCHEMA = "wenshu.inventory.v1"
MAX_WALK = 50000
RESTRICTED = re.compile(
    r"学生(作业|名单|信息|照片|录像|视频|提交)|真实作业|成绩|学籍|签到表|名册|考勤|身份证|通讯录|"
    r"花名册|手机号|私密|私人|密钥|凭据|正式试卷|试卷|期末考|期中考|考试|标准答案|答卷|答案|"
    r"\b(?:roster|submissions?|grades?|passwords?|secrets?|keys?|exams?|answers?|private|token)\b", re.I)
MEDIA = {".mp4", ".m4v", ".mov", ".wav", ".webm", ".mp3", ".mkv", ".flac", ".m4a"}
TEMP = {".bak", ".tmp", ".lock", ".swp", ".part", ".download"}
ROLES = {"SYLLABUS", "LESSON", "EXERCISE", "HISTORY", "EXAMPLE", "CODE"}


def quarantine(part):
    return (part.startswith((".", "~$", ".~", "~")) or part.endswith("~")
            or Path(part).suffix.lower() in TEMP or sensitive(part)
            or RESTRICTED.search(normalized(part).replace("_", " ")) is not None
            or any(ord(c) < 32 for c in part) or normalized(part) != normalized(part).strip()
            or any(c in part for c in ("\u202e", "\u202d", "\u2066", "\u2067", "\u2068", "\u2069")))


def group(name):
    # Version candidates are suggestions. Never infer a current syllabus from modification time.
    stem = key(PurePosixPath(name).stem)
    title = re.sub(r"20[0-9]{2}(?:[-年秋春夏冬])?|(?:修订|副本|新版|旧版|终稿|初稿|copy)|v[0-9]+(?:\.[0-9]+)*", "", stem)
    title = re.sub(r"[\s._()（）-]", "", title)
    return "课程大纲" if "大纲" in title or "syllabus" in title else title


def delta(before, rows):
    require(isinstance(before, dict) and before.get("schema") == SCHEMA, "旧清单格式不符")
    prev = {r["id"]: r for r in before["files"] if "sha256" in r}
    curr = {r["id"]: r for r in rows if "sha256" in r}
    missing = {i for i in prev if i not in curr}
    old_by_digest, new_by_digest = defaultdict(list), defaultdict(list)
    for i in missing:
        old_by_digest[prev[i]["sha256"]].append(i)
    for i, item in curr.items():
        if i not in prev:
            new_by_digest[item["sha256"]].append(i)
    output = []
    for i, item in curr.items():
        digest = item["sha256"]
        candidates = sorted(old_by_digest[digest])
        if i in prev:
            status = "unchanged" if digest == prev[i]["sha256"] else "modified"
        elif len(candidates) == 1 and len(new_by_digest[digest]) == 1:
            status = "moved"
            missing.discard(candidates[0])
        else:
            status = "ambiguous" if candidates else "added"
        record = {"id": i, "change": status}
        if status in ("moved", "ambiguous"):
            record["oldIds"] = candidates
        output.append(record)
    output.extend({"id": i, "change": "missing"} for i in sorted(missing))
    return output


def scan(root, before=None, inspect=False):
    root = Path(root)
    require(root.is_dir() and not root.is_symlink(), "只接受已获许可的真实目录")
    rows, seen, families, alerts = [], {}, defaultdict(list), Counter()
    visited = 0

    def unreadable(_):
        alerts["目录不可读"] += 1

    for path, dirs, files in os.walk(root, topdown=True, followlinks=False, onerror=unreadable):
        visited += len(files) + len(dirs)
        require(visited <= MAX_WALK, "目录过大，请按学期分开盘点")
        allowed = []
        for name in sorted(dirs):
            folder = Path(path) / name
            if quarantine(name) or len(folder.relative_to(root).parts) > 20 or folder.is_symlink():
                alerts["整目录隔离或链接"] += 1
            else:
                try:
                    if getattr(folder.lstat(), "st_file_attributes", 0) & 0x400:
                        alerts["重解析点"] += 1
                    else:
                        allowed.append(name)
                except OSError:
                    alerts["目录不可读"] += 1
        dirs[:] = allowed
        for name in sorted(files):
            member = Path(path) / name
            relative = member.relative_to(root).as_posix()
            ext = member.suffix.lower()
            if quarantine(name) or member.is_symlink():
                alerts["受限文件、临时文件或链接"] += 1
                continue
            if ext not in FORMATS | MEDIA:
                alerts["未支持的格式"] += 1
                continue
            try:
                is_media = ext in MEDIA
                collect = inspect and not is_media and member.stat().st_size <= MAX_FILE
                digest, raw, size = read_member(root, relative, 2 * 1024**3, collect)
                row = {"id": sha(relative)[:12], "path": relative, "size": size,
                       "format": ext[1:], "sha256": digest, "status": "uninspected"}
                if not size:
                    row.update(status="blocked", reason="空文件")
                elif is_media:
                    row.update(status="media", reason="只计指纹，需另选获准字幕或在教师端处理")
                elif size > MAX_FILE:
                    row.update(status="blocked", reason="超过 20 MiB，请按章拆分")
                elif digest in seen and seen[digest]["format"] == row["format"]:
                    old = seen[digest]
                    row.update({k: old[k] for k in ("status", "warnings", "reason", "fragments") if k in old})
                elif collect:
                    try:
                        doc = extract(ext, raw)
                        row.update(status="review" if doc.warnings else "ready",
                                   warnings=sorted(doc.warnings), fragments=len(doc.lines))
                    except Problem as exc:
                        if "个人信息" in str(exc):
                            alerts["正文疑似隐私"] += 1
                            continue
                        row.update(status="blocked", reason=str(exc))
                if size and digest in seen:
                    row["duplicateOf"] = seen[digest]["id"]
                else:
                    seen[digest] = row
                rows.append(row)
                family = group(name)
                if family:
                    families[family].append(row)
            except (OSError, Problem, UnicodeError):
                alerts["不可访问、过大、链接或读取时已变化"] += 1
    require(len({r["id"] for r in rows}) == len(rows), "文件编号冲突，请拆分目录")
    groups = [{"topic": topic, "candidates": [entry["id"] for entry in items]}
              for topic, items in sorted(families.items())
              if len({item["sha256"] for item in items}) > 1]
    answer = {"schema": SCHEMA, "inspected": inspect, "files": rows, "quarantined": dict(alerts),
              "versionChoices": groups, "duplicates": sum("duplicateOf" in row for row in rows)}
    if before is not None:
        answer["changes"] = delta(before, rows)
    return answer


def selected(root, manifest, identifier):
    require(manifest.get("schema") == SCHEMA, "请选择文枢本地盘点清单")
    rows = [row for row in manifest["files"] if row["id"] == identifier]
    require(len(rows) == 1, "清单内找不到该编号，请重新盘点")
    row = rows[0]
    path = row["path"]
    require(row["id"] == sha(path)[:12] and not any(quarantine(x) for x in path.split("/")), "文件名或目录受限")
    ext = PurePosixPath(path).suffix.lower()
    require(ext in FORMATS, "媒体不直接转发，请选字幕或用教师端打标")
    digest, raw, _ = read_member(root, path, MAX_FILE)
    require(digest == row["sha256"], "源文件自盘点以来已变化，重新盘点并核对差异")
    doc = extract(ext, raw)
    return PurePosixPath(path).name, digest, doc


def excerpts(root, manifest, choices):
    sources, issues, digest_set, chars = [], [], set(), 0
    for spec in choices:
        fields = spec.split(":")
        require(len(fields) in (2, 3) and fields[1] in ROLES, "请按 编号:用途 或 编号:用途:起止片段 选择")
        ident, role = fields[:2]
        name, digest, doc = selected(root, manifest, ident)
        require(not name.lower().endswith(".json"), "题目 JSON 只用于组卷")
        start, end = 1, len(doc.lines)
        if len(fields) == 3:
            m = re.fullmatch(r"([1-9]\d*)-([1-9]\d*)", fields[2])
            require(m, "片段范围写为 1-5")
            start, end = map(int, m.groups())
            require(start <= end <= len(doc.lines), "请核对预览中的片段序号")
        if doc.warnings:
            issues.append({"id": ident, "warnings": sorted(doc.warnings)})
        for number in range(start, end + 1):
            location, body = doc.lines[number - 1]
            if (digest, number) in digest_set:
                continue
            digest_set.add((digest, number))
            chars += len(body)
            require(len(body) <= 24000 and chars <= 200000 and len(sources) < 2000, "请按章节拆分，限制 2000 个片段、20 万字")
            sources.append(dict(source=name, location=location, role=role, text=body, fingerprint=digest))
    require(sources, "请选择至少一项材料")
    return sources, issues
