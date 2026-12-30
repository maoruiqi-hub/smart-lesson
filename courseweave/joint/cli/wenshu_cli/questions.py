"""Conservative, deterministic import. Retain rejected rows with their original location for human review."""
from collections import defaultdict
from decimal import Decimal, InvalidOperation
import json
import re

from .common import Problem, key, normalized, require, sensitive
from .inventory import selected
from .review import category, paper_summary

TYPES = {
    "单选": "SINGLE", "多选": "MULTIPLE", "填空": "FILL", "简答": "SHORT", "编程": "CODING",
    "代码": "CODING", "单项选择": "SINGLE", "多项选择": "MULTIPLE",
}
FIELDS = {"题型": "type", "题干": "stem", "问题": "stem", "答案": "answer", "参考答案": "answer",
          "知识点": "topics", "知识点编号": "topics", "考点": "topics", "分值": "points", "分数": "points",
          "解析": "analysis", "时间": "minutes", "预计分钟": "minutes", "选项": "options"}
LABEL = re.compile(r"^(题型|题干|问题|答案|参考答案|知识点|知识点编号|考点|分值|分数|解析|时间|预计分钟|选项)\s*[:：]\s*(.*)$")
START = re.compile(r"^(?:第\s*)?\d{1,4}\s*(?:[.．、)）]|题[：:]?)\s*(.+)$")
OPTION = re.compile(r"^([A-Ja-j])[.．、)）:：]\s*(.*)$")
HEAD = re.compile(r"^[【\[](单选|多选|填空|简答|编程|代码|单项选择|多项选择)题?[】\]]\s*(.*)$")
ISSUE = re.compile(r"图[中示]|如图|下图|见图|\[图|插图|公式|\\(?:frac|sum)|\$\$|□|�")


META = r"(?:知识点编号|知识点|考点|分值|分数|预计分钟|时间)\s*[:：]"


def page_lines(body, ext, can_skip, skipped, location):
    """Only split metadata columns, never split question text, answers or code."""
    lines = list(enumerate(body.splitlines(), 1))
    if ext == "pdf" and can_skip:
        for i, (_, raw) in enumerate(lines):
            line = raw.strip()
            if HEAD.match(line) or START.match(line) or re.match(r"(题干|问题)\s*[:：]", line):
                prefix = [s for num, s in lines[:i] if s.strip()]
                if prefix:
                    skipped.append({"location": location, "warning": f"题目前另有 {len(prefix)} 行，按页眉或标题分开，请核对原页"})
                lines = lines[i:]
                break
            if LABEL.match(line) or OPTION.match(line):
                break
    for num, raw in lines:
        if ext == "pdf" and re.match(META, raw.strip()):
            for part in re.split(r"\s+(?=" + META + ")", raw.strip()):
                yield num, part
        else:
            yield num, raw


def source_records(doc, ext, skipped=None):
    if skipped is None:
        skipped = []
    if ext == "json":
        for loc, body in doc.lines:
            data = json.loads(body)
            yield loc, {FIELDS.get(k, k): v for k, v in data.items()}
        return
    columns, pending, origin, active = [], {}, "", ""
    for location, body in doc.lines:
        for line_no, raw in page_lines(body, ext, not pending or "answer" in pending, skipped, location):
            line = raw.strip()
            if not line:
                continue
            if "\t" in raw:
                values = [col.strip() for col in raw.split("\t")]
                if "题干" in values or "stem" in values:
                    if pending:
                        yield origin, pending
                        pending = {}
                    columns = [FIELDS.get(v, v) for v in values]
                    if len(set(col for col in columns if col)) != sum(bool(col) for col in columns):
                        raise Problem("表头重复，请核对题库模板")
                    continue
                if columns:
                    row = dict(zip(columns, values))
                    if location in doc.formula_rows:
                        row["problem"] = "本行含公式，须查原件"
                    if len(values) != len(columns):
                        row["problem"] = "表格缺列或有多余列"
                    yield location, row
                    continue
            if re.fullmatch(r"(?:第\s*\d+\s*页|[-—]\s*\d+\s*[-—])", line):
                continue
            start = START.match(line)
            if start:
                line = start[1]
            label = LABEL.match(line)
            head = HEAD.match(line)
            if start or head or (label and FIELDS[label[1]] == "stem"):
                if pending.get("stem") or pending.get("answer"):
                    yield origin, pending
                    pending = {}
                if not pending:
                    origin = location + (f"·行{line_no}" if line_no > 1 else "")
                active = "stem"
                if head:
                    pending.update(type=head[1], stem=head[2])
                else:
                    pending[active] = label[2] if label and FIELDS[label[1]] == "stem" else line
                continue
            if label:
                if not pending:
                    origin = location
                active = FIELDS[label[1]]
                if active in pending:
                    pending["problem"] = "同一字段出现多次"
                pending[active] = label[2]
                continue
            opt = OPTION.match(line)
            if opt and pending:
                active = opt[1].upper()
                if active in pending:
                    pending["problem"] = "选项字母重复"
                pending[active] = opt[2]
            elif pending and active:
                pending[active] = str(pending.get(active, "")) + "\n" + raw
            elif len(line) > 1 and not line.startswith("#"):
                # Keep unrecognised introductions visible; never silently count them as valid questions.
                origin, active, pending = location, "stem", {"stem": line, "problem": "未识别题号或题干字段"}
    if pending:
        yield origin, pending


def points(value):
    try:
        score = Decimal(normalized(value).strip().removesuffix("分"))
        if score.is_finite() and 0 < score <= 1000 and score.as_tuple().exponent >= -2:
            return float(score)
    except (ValueError, InvalidOperation):
        pass
    return 0


def topic_map(context):
    result = defaultdict(set)
    for node in context["nodes"]:
        result[key(node["name"])].add(node["id"])
        # Numeric labels from another database may refer to unrelated concepts.
        if context.get("topicInput") != "names":
            result[str(node["id"])].add(node["id"])
    return result


def topics(values, available):
    if not isinstance(values, list):
        values = re.split(r"[,;、|，；]", str(values))
    known, missing = set(), []
    for value in values:
        if not str(value).strip():
            continue
        hits = available.get(key(value), set())
        if len(hits) == 1:
            known.update(hits)
        else:
            missing.append(str(value)[:50])
    return sorted(known), missing


def row(data, available, source, doc):
    issues = []
    text = lambda k: str(data.get(k) or "").strip()
    if text("problem"):
        issues.append(text("problem"))
    stem = text("stem")
    if not stem:
        issues.append("缺题干")
    if ISSUE.search(stem) or any(("公式" in alert or "原件" in alert) and not
                                  (doc.formula_rows and alert.startswith("跳过公式单元格")) for alert in doc.warnings):
        issues.append("图片、公式或版式待核")
    raw_type = text("type").removesuffix("题")
    kind = TYPES.get(raw_type, raw_type.upper())
    if kind not in set(TYPES.values()):
        kind = "SHORT"
        issues.append("题型未识别，暂放简答")
    score = points(data.get("points", ""))
    if not score:
        issues.append("分值待核")
    answer = text("answer")
    if not answer:
        issues.append("缺答案")
    raw = data.get("options", [])
    options = raw if isinstance(raw, list) else re.split(r"[|｜]", str(raw)) if raw else []
    if not options:
        letters = [k for k in "ABCDEFGHIJ" if text(k) or text("选项" + k)]
        if "".join(letters) != "ABCDEFGHIJ"[:len(letters)]:
            issues.append("选项编号不连续")
        options = [text(k) or text("选项" + k) for k in letters]
    options = [str(s).strip() for s in options]
    if kind in ("SINGLE", "MULTIPLE"):
        answer = re.sub(r"[,，、\s]+", "", normalized(answer)).upper()
        bare = [key(OPTION.sub(r"\2", opt)) for opt in options]
        if not 2 <= len(bare) <= 10 or "" in bare or len(bare) != len(set(bare)):
            issues.append("选项缺失或重复")
        if (not answer or any(c not in "ABCDEFGHIJ"[:len(options)] for c in answer)
                or len(answer) != len(set(answer)) or (len(answer) != 1 if kind == "SINGLE" else len(answer) < 2)):
            issues.append("答案与选项不匹配")
    ids, missing = topics(data.get("topics", data.get("knowledgeNodeIds", [])), available)
    if missing or not ids:
        issues.append("超纲或未关联：" + "、".join(missing) if missing else "未关联本课知识点")
    estimate = text("minutes").removesuffix("分钟")
    time = {"SINGLE": 2, "MULTIPLE": 3, "FILL": 3, "SHORT": 5, "CODING": 10}[kind]
    if estimate.isdigit() and 0 < int(estimate) <= 300:
        time = int(estimate)
    elif estimate:
        issues.append("预计时间无效")
    require(len(stem) <= 6000 and len(options) <= 10 and all(len(v) <= 1000 for v in options)
            and len(answer) <= 4000 and len(text("analysis")) <= 4000, "有题目超出字段长度限制，请先拆分源文件")
    q = dict(type=kind, stem=stem, options=options, answer=answer, analysis=text("analysis"),
             points=score, knowledgeNodeIds=ids, source=source, selected=False, reviewNote="", estimatedMinutes=time)
    return q, issues, time


def choose(rows, minutes, count=0, target=0, emphasis=(), previous=()):
    """Find a feasible exact score/count before ranking. Never fill an unmet constraint with invalid rows."""
    candidates = [i for i, (_, issues, _) in enumerate(rows) if not issues]
    candidates.sort(key=lambda i: (not bool(set(rows[i][0]["knowledgeNodeIds"]) & set(emphasis)), i))
    if not count and not target:
        picked = []
        remaining = minutes
        for i in candidates:
            if rows[i][2] <= remaining:
                picked.append(i)
                remaining -= rows[i][2]
        return picked, True
    # Keep the fastest subset for each count, total and overlap.
    less = {(0, 0, 0): (0, ())}
    for i in candidates:
        q, _, duration = rows[i]
        inc = round(q["points"] * 100) if target else 0
        for (n, score, shared), (time, picked) in list(less.items()):
            if (count and n >= count) or time + duration > minutes or (target and score + inc > target):
                continue
            dest = (n + 1, score + inc, shared + int(q["stem"] in previous))
            if dest not in less or time + duration < less[dest][0]:
                less[dest] = (time + duration, picked + (i,))
        require(len(less) <= 50000, "分值组合过多，请缩小题库范围或先按考点筛选")
    exact = [(n, -shared, -time, picked) for (n, score, shared), (time, picked) in less.items()
             if n and (not count or n == count) and (not target or score == target)]
    return (list(max(exact)[3]), True) if exact else ([], False)


def paper(root, manifest, identifiers, context, minutes, count=0, total=None, avoid=(), emphasis=()):
    require(1 <= minutes <= 300 and 0 <= count <= 100, "时长 1 至 300 分钟，题数最多 100")
    score = round(points(total) * 100) if total is not None else 0
    require(total is None or score > 0, "总分须为正数且最多两位小数，上限 1000 分")
    available = topic_map(context)
    excluded = {key(q["stem"]) for q in avoid if q.get("selected", True)}
    groups, rows, digests, gaps = defaultdict(list), [], set(), []
    for ident in identifiers:
        name, digest, doc = selected(root, manifest, ident)
        if digest in digests:
            continue
        digests.add(digest)
        ext = name.rsplit(".", 1)[-1].lower()
        require(ext in {"docx", "xlsx", "txt", "csv", "md", "json", "pdf"}, "题库使用 Word、Excel、PDF、CSV、JSON 或纯文本")
        start = len(rows)
        skipped = []
        for location, data in source_records(doc, ext, skipped):
            require(len(rows) < 100, "本批超过 100 道，请将文件按章节拆分")
            q, issues, duration = row(data, available, f"{name} · {location} · {digest[:10]}", doc)
            require(not sensitive(q["source"]) and len(q["source"]) <= 240, "题源名称过长或疑似敏感")
            if key(q["stem"]) in excluded:
                issues.append("近期已使用")
            if q["stem"]:
                groups[key(q["stem"])].append(len(rows))
            rows.append((q, issues, duration))
        gaps.extend(dict(id=ident, **item) for item in skipped)
        if len(rows) == start:
            gaps.append({"id": ident, "warning": "未识别题目，需对照原件"})
    require(rows, "没有识别出候选题。请核对题源模板，扫描件需先人工识别")
    for indices in groups.values():
        if len(indices) > 1:
            variants = {(key(rows[i][0]["answer"]), tuple(map(key, rows[i][0]["options"]))) for i in indices}
            conflict = len(variants) > 1
            for pos, i in enumerate(indices):
                if conflict:
                    rows[i][1].append("同题答案或选项冲突")
                elif pos:
                    rows[i][1].append("重复题，请与第%d题比较" % (indices[0] + 1))
    picked, exact = choose(rows, minutes, count, score, emphasis)
    report = []
    for i, (q, issues, duration) in enumerate(rows):
        q["selected"] = i in picked
        q["reviewNote"] = "；".join(issues)[:500]
        report.append(dict(index=i + 1, source=q["source"], estimatedMinutes=duration, issues=issues,
                           selected=q["selected"], category=category(q["reviewNote"])))
    return [q for q, _, _ in rows], {
        "groups": paper_summary([q for q, _, _ in rows])["groups"], "items": report, "notParsed": gaps, "selected": len(picked), "candidates": len(rows),
        "minutes": sum(rows[i][2] for i in picked), "points": round(sum(rows[i][0]["points"] for i in picked), 2),
        "targetCount": count, "targetPoints": score / 100, "constraintsMet": exact and bool(picked),
        "warning": "" if exact and picked else "无满足题数、时长和分值要求的组合，已保留候选，未自动勾选"
    }


def question_file(path, ctx, expected=None):
    """Build a pool from a single teacher-selected file without walking its parent."""
    from pathlib import Path
    from .common import read_member, sha
    from .inventory import MAX_FILE, SCHEMA
    from .transport import preview, DEFAULT_POLICY, DEFAULT_PROBE

    file = Path(path).absolute()
    ident = sha(file.name)[:12]
    digest = read_member(file.parent, file.name, MAX_FILE, collect=False)[0]
    require(not expected or digest == expected, "预选题源已变更，请教师重新选择文件")
    manifest = dict(schema=SCHEMA, files=[dict(id=ident, path=file.name, sha256=digest)])
    require(ctx["classes"], "请先开放教学班")
    questions, report = paper(file.parent, manifest, [ident], ctx, 300)
    return preview(ctx, dict(kind="PAPER", graphVersion=ctx["graphVersion"], title="本机预选题源",
                       classId=ctx["classes"][0]["id"], minutes=300, questions=questions,
                       aiPolicy=DEFAULT_POLICY, probe=DEFAULT_PROBE), report)
