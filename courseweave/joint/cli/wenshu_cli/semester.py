"""Build a fresh, unshared course proposal from explicitly chosen local excerpts."""
from collections import Counter, defaultdict
from pathlib import PurePosixPath
import re

from .common import Problem, encoded, key, normalized, require, sensitive, sha
from .inventory import ROLES, SCHEMA, excerpts, selected
from .transport import SCHEMA as PREVIEW, SOURCE, context, positive, preview

CARRY_ROLES = {"LESSON", "EXERCISE", "CODE", "EXAMPLE"}
# Only a guard for common cases. Free text still needs a teacher's review.
DATED = re.compile(
    r"(?:截止日?|截至|交作业时间|开考时间|到期|交卷|作答记录|成绩单|选课名单|邀请码|学生名单|学生提交记录|学号|"
    r"分数表|阅卷|标准答案|参考答案|[0-9]{1,4}\s*班(?:级)?|"
    r"20[0-9]{2}[年./-]\s*[0-9]{1,2}(?:[月./-]\s*[0-9]{1,2})?|"
    r"\d{1,2}月\s*\d{1,2}[日号]|\b(?:deadline|due|roster|submissions?|grades?|answer key)\b)", re.I)


def tied(value):
    return sensitive(value) or DATED.search(normalized(value)) is not None


def previous_sources(plan):
    """Do not accept published tasks, class snapshots or another kind of preview."""
    require(isinstance(plan, dict) and plan.get("schema") == PREVIEW and positive(plan.get("courseId")),
            "请选用过往的建课预览")
    proposal = plan.get("proposal")
    require(isinstance(proposal, dict) and proposal.get("kind") == "COURSE"
            and isinstance(proposal.get("sources"), list) and 1 <= len(proposal["sources"]) <= 2000,
            "只复用建课材料，不能复制任务、题库或个人记录")
    expected = sha(encoded({"courseId": plan["courseId"], "proposal": proposal}))
    require(plan.get("requestId") == "cli-" + expected, "过往建课预览已修改，请重新生成")
    groups = defaultdict(list)
    for x in proposal["sources"]:
        require(isinstance(x, dict) and set(x) == SOURCE and all(isinstance(t, str) for t in x.values())
                and re.fullmatch(r"[0-9a-f]{64}", x["fingerprint"]) and x["role"] in ROLES, "旧材料片段格式错误")
        groups[x["fingerprint"]].append(x)
    return groups


def audit_sources(root, manifest, previous):
    """Identify unchanged material by content, even across renames. Never repair a path automatically."""
    old = previous_sources(previous)
    require(manifest.get("schema") == SCHEMA and manifest.get("inspected") is True,
            "请使用 scan --inspect 重新盘点本期目录")
    by_hash, by_name = defaultdict(list), defaultdict(list)
    ids = set()
    for x in manifest["files"]:
        require(x["id"] not in ids, "清单文件编号有重复，请重新盘点")
        ids.add(x["id"])
        if x.get("status") not in ("ready", "review") or not re.fullmatch(r"[a-f0-9]{12}", x["id"]):
            continue
        by_hash[x["sha256"]].append(x)
        by_name[PurePosixPath(x["path"]).name].append(x["id"])
    rows = []
    for digest, parts in old.items():
        names = {p["source"] for p in parts}
        matches = by_hash.get(digest, [])
        found, dropped, eligible = [], 0, 0
        for x in matches:
            try:
                name, _, doc = selected(root, {"schema": SCHEMA, "files": [x]}, x["id"])
            except (Problem, OSError):
                dropped += 1
                continue
            if Counter((p["location"], p["text"]) for p in parts) - Counter(doc.lines):
                dropped += 1
                continue
            found.append(x["id"])
            reusable = [p for p in parts if p["role"] in CARRY_ROLES]
            if not tied(name) and all(not tied(p["text"]) and not tied(p["location"]) for p in reusable):
                eligible = len(reusable)
        other = sorted({i for name in names for i in by_name.get(name, ())} - {x["id"] for x in matches})
        if not found:
            state = "需重新盘点" if dropped else "同名异版" if other else "未找到可读原件"
        elif len(found) > 1:
            state = "多份相同内容"
        else:
            state = "内容一致" if any(PurePosixPath(x["path"]).name in names and x["id"] in found
                                      for x in matches) else "同内容新文件名"
        rows.append({"fingerprint": digest[:12], "state": state, "verifiedIds": found,
                     "differentIds": other, "notVerified": dropped,
                     "roles": dict(Counter(p["role"] for p in parts)),
                     "excerpts": len(parts), "reusable": eligible})
    return {"schema": "wenshu.source-review.v1", "sources": rows,
            "scope": "编号只在本机清单内有效。同名异版需先比较。旧大纲、历史材料和带班期信息的片段不自动沿用。"}


def hours_plan(units, target):
    """Reserve the requested minimums, then distribute whole hours by largest remainder."""
    require(isinstance(units, list) and 1 <= len(units) <= 150 and positive(target) and target <= 2000,
            "请同时提供章节表和本期总学时，学时应为 1 到 2000 的整数")
    seen = set()
    for u in units:
        require(isinstance(u, dict) and set(u) == {"chapter", "hours", "minimum"}
                and isinstance(u["chapter"], str) and 1 <= len(u["chapter"].strip()) <= 60
                and not tied(u["chapter"]) and not re.search(r"[\r\n/\\]", u["chapter"])
                and key(u["chapter"]) not in seen, "章节名重复或包含不适合跨期沿用的信息")
        seen.add(key(u["chapter"]))
        require(positive(u["hours"]) and u["hours"] <= 2000 and type(u["minimum"]) is int
                and 0 <= u["minimum"] <= u["hours"], "原学时须为正整数，最低学时不能小于零或超过原学时")
    old = sum(u["hours"] for u in units)
    reserved = sum(u["minimum"] for u in units)
    require(reserved <= target, f"保底学时合计 {reserved}，超过本期总学时，请教师重新分配")
    weights = [u["hours"] - u["minimum"] for u in units]
    if target > old:
        weights = [u["hours"] for u in units]
    base = old if target > old else reserved
    slots = target - base
    total = sum(weights)
    shares = [divmod(slots * w, total or 1) for w in weights]
    hours = [(u["hours"] if target > old else u["minimum"]) + shares[i][0] for i, u in enumerate(units)]
    for i in sorted(range(len(units)), key=lambda n: -shares[n][1])[:target - sum(hours)]:
        hours[i] += 1
    return {"previousHours": old, "totalHours": target, "minimumHours": reserved,
            "chapters": [dict(u, proposed=hours[i], change=hours[i]-u["hours"]) for i, u in enumerate(units)],
            "method": "保留最低学时。缩减时按可调整学时分配余量，增加时按原学时分配增量。取整数，同余按章节先后。仅供备课，无课次或截止日期。"}


def next_term(root, manifest, previous, target, class_id, title, syllabus, reuse, workload=None):
    ctx = context(target)
    require(manifest.get("schema") == SCHEMA and manifest.get("inspected") is True,
            "请先对本期目录执行 scan --inspect")
    require(re.fullmatch(r"[0-9a-f]{12}", syllabus), "请单独指定本期大纲的文件编号")
    require(len(reuse) <= 200 and len(set(reuse)) == len(reuse), "同一原件只选一次，最多 200 份")
    old = previous_sources(previous)
    picks, warnings = excerpts(root, manifest, [syllabus + ":SYLLABUS"])
    seen = {picks[0]["fingerprint"]}
    report = {"reuse": [], "warnings": warnings, "syllabusId": syllabus,
              "scopeCheck": "按本期大纲建新稿，材料片段仍需核对。未复制原课程的班级、偏好、日程、作答、任务或成绩。"}
    for ident in reuse:
        name, digest, doc = selected(root, manifest, ident)
        require(digest not in seen, "本期大纲和已选材料不能按副本再次复用")
        require(digest in old, "文件已换版或未在旧建课稿中选过，请比较原文后另建材料")
        require(not tied(name), "材料名称包含班期或私人信息，请先整理")
        seen.add(digest)
        parts = old[digest]
        accepted = [x for x in parts if x["role"] in CARRY_ROLES]
        require(accepted, "旧大纲和历史参考不直接转成本期教学材料")
        require(not any(tied(x["text"]) or tied(x["location"]) for x in accepted),
                "旧片段中有班级、日期、成绩或答案等提示，请先逐项复核和脱敏")
        available = Counter(doc.lines)
        for x in accepted:
            line = (x["location"], x["text"])
            require(available[line] > 0, "旧摘录已无法定位，请重新核对原文件")
            available[line] -= 1
            picks.append({"source": name, "fingerprint": digest, "role": x["role"],
                          "location": x["location"], "text": x["text"]})
        if doc.warnings:
            warnings.append(dict(id=ident, warnings=sorted(doc.warnings)))
        report["reuse"].append({"id": ident, "source": name, "excerpts": len(accepted),
                                "renamed": any(name != x["source"] for x in accepted)})
    require(len(picks) <= 2000 and sum(len(r["text"]) for r in picks) <= 200000
            and all(len(r["text"]) <= 24000 for r in picks), "本期材料过多，请分章整理")
    report["excerpts"] = len(picks)
    description = "请对照本期大纲检查复用片段、先修次序及验证活动。"
    if workload:
        report["workload"] = workload
        summary = "、".join(f"{u['chapter']} {u['proposed']}" for u in workload["chapters"])
        description += f"本期拟排 {workload['totalHours']} 学时。各章建议为{summary}。"
    require(len(description) <= 8000, "章节名称合计过长，请分课程规划")
    return preview(ctx, {"kind": "COURSE", "title": title, "classId": class_id,
                         "description": description, "sources": picks, "graphVersion": ctx["graphVersion"]}, report)
