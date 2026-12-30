"""Build self-contained Dify Python nodes matching the Java AI output validators."""

_INSTRUCTIONS = {
    "graph": (
        "返回 nodes 和 edges。节点用唯一 code 和 name，含 description、difficulty（入门、基础、进阶、综合）、"
        "level 和 parentCode，根层级为 0、父编号为 null。边含 sourceCode、targetCode、relationType"
        "（CONTAINS、PREREQUISITE、RELATED）和 1 至 100 的整数 weight。父子与前置关系不能成环。"
    ),
    "catalog": (
        "返回 nodes。各项含唯一 title、nodeType、code、parentCode、knowledgePoints 数组（至多 5 个不重复的关键词）。"
        "按章、节顺序编号，章从字符串 1 开始，父编号为 null。节使用 1.1、1.2 等编号，父编号为当前章的 code。"
    ),
    "paper": (
        "返回 paperTitle、durationMinutes、questions。只从 candidateQuestions 中选题，每项含唯一 questionId 和正数"
        " questionScore，最多两位小数。题型数、总分与输入一致，按难度比例分配并覆盖全部指定知识点。"
    ),
    "recommendation": (
        "返回 summary、priority 及 weakPoints、resources、tasks、actions 四个数组。weakPoints 只能使用已给的知识点原名。"
        "推荐资源和任务必须使用输入中的 resourceId 或 taskId 并提供 reason，不添加链接。没有可用项时返回空数组。"
    ),
}


def instruction(scene: str) -> str:
    """Additional constraints for the LLM node, alongside the backend's system_prompt."""
    if scene not in _INSTRUCTIONS:
        raise ValueError("不支持的工作流")
    return "只输出一个 JSON 对象，不加说明或 Markdown。" + _INSTRUCTIONS[scene]


# Use the original JSON text for output so decimal scores and large integer IDs
# are never rounded during a second serialization.
_COMMON = r'''import json
from decimal import Decimal


def require(ok):
    if not ok:
        raise ValueError("结果校验失败")


def unique(pairs):
    obj = dict(pairs)
    require(len(obj) == len(pairs))
    return obj


def decode(body):
    obj = json.loads(body, object_pairs_hook=unique, parse_float=Decimal,
                     parse_constant=lambda _: require(False))
    require(isinstance(obj, dict))
    return obj


def text(value, limit):
    # Java String.length counts UTF-16 code units.
    require(isinstance(value, str) and value.strip() and len(value.encode("utf-16-le")) <= 2 * limit)
    return value.strip()


def array(value, limit):
    require(isinstance(value, list) and len(value) <= limit)
    return value


def integer(value, low=1, high=9223372036854775807):
    require(type(value) is int and low <= value <= high)
    return value


'''

_STRINGS = '''def strings(values, limit):
    items = [text(v, 500) for v in array(values, limit)]
    require(len(set(items)) == len(items))
    return items


'''

_DRAFT = '''def nodes(root, label):
    require(not {"courseId", "knowledgeNodeIds"}.intersection(root))
    items = array(root["nodes"], 250)
    require(items)
    seen, names = set(), set()
    for item in items:
        require(not {"id", "knowledgeNodeId", "courseId", "knowledgeNodeIds", "parentId"}.intersection(item))
        code = text(item["code"], 64)
        name = text(item[label], 150).lower()
        require(code not in seen and name not in names and "<" not in name and ">" not in name)
        seen.add(code)
        names.add(name)
        parent = item.get("parentCode")
        yield item, code, None if parent is None else text(parent, 64)


'''

_GRAPH = '''def validate(context, root):
    # course_context is a plain-text description of the course.
    children = {}
    codes = set()
    for node, code, parent in nodes(root, "name"):
        codes.add(code)
        level = integer(node["level"], 0, 20)
        require(parent is not None or level == 0)
        # AiKnowledgeGraphService normalizes unknown difficulty strings to 基础.
        require(isinstance(node["difficulty"], str))
        description = node["description"]
        require(isinstance(description, str) and len(description.encode("utf-16-le")) <= 2400)
        if parent is not None:
            children.setdefault(parent, set()).add(code)
    require(codes.issuperset(children))
    seen = set()
    for edge in array(root["edges"], 800):
        a, b = text(edge["sourceCode"], 64), text(edge["targetCode"], 64)
        kind = text(edge["relationType"], 25)
        require(a in codes and b in codes and a != b)
        require(kind in ("CONTAINS", "PREREQUISITE", "RELATED") and (a, b, kind) not in seen)
        integer(edge["weight"], 1, 100)
        seen.add((a, b, kind))
        if kind != "RELATED":
            children.setdefault(a, set()).add(b)

    visiting, done = set(), set()

    def visit(code):
        if code in done:
            return
        require(code not in visiting)
        visiting.add(code)
        for child in children.get(code, ()):
            visit(child)
        visiting.remove(code)
        done.add(code)

    for code in codes:
        visit(code)


'''

_CATALOG = '''def validate(context, root):
    # catalog_context includes the syllabus text, not a JSON envelope.
    chapter = section = 0
    for node, code, parent in nodes(root, "title"):
        require("parentCode" in node)
        kind = text(node["nodeType"], 4)
        if parent is None:
            chapter += 1
            section = 0
            require(kind == "章" and code == str(chapter))
        else:
            section += 1
            require(kind == "节" and chapter and parent == str(chapter))
            require(code == str(chapter) + "." + str(section))
        strings(node["knowledgePoints"], 5)


'''

_PAPER = '''def validate(context, root):
    rules = decode(context)
    text(root["paperTitle"], 120)
    integer(root["durationMinutes"], 1, 1440)
    pool = {integer(q["questionId"]): q for q in rules["candidateQuestions"]}
    chosen = {}
    total = Decimal(0)
    for row in array(root["questions"], len(pool)):
        qid = integer(row["questionId"])
        require(qid in pool and qid not in chosen)
        chosen[qid] = pool[qid]
        score = row["questionScore"]
        require(type(score) in (int, Decimal) and 0 < score <= 1000)
        require(Decimal(score) == Decimal(score).quantize(Decimal("0.01")))
        total += score
    require(chosen and total <= Decimal("9999.99"))
    if rules.get("totalScore") is not None:
        require(type(rules["totalScore"]) in (int, Decimal) and total == rules["totalScore"])
    counts = rules.get("questionTypeCounts")
    if counts is not None:
        keys = ("single", "multiple", "fill", "short", "coding", "judge")
        actual = [q["type"].lower() for q in chosen.values()]
        require(set(actual).issubset(keys))
        for key in keys:
            require(actual.count(key) == counts.get(key, 0))
    ratios = rules.get("difficultyRatios")
    if ratios is not None:
        actual = [q["difficulty"].lower() for q in chosen.values()]
        ratio_sum = 0
        for key in ("easy", "medium", "hard"):
            portion = float(ratios.get(key, 0))
            require(portion >= 0 and abs(actual.count(key) - portion * len(chosen)) < 0.99999999)
            ratio_sum += portion
        require(abs(ratio_sum - 1) <= 0.000001)
    tags = {k for q in chosen.values() for k in (q.get("knowledgeNodeIds") or [])}
    for key in rules.get("knowledgeNodeIds") or []:
        require(type(key) is int and key in tags)


'''

_RECOMMENDATION = '''def validate(context, root):
    data = decode(context)
    require(not {"knowledgeNodeId", "knowledgeNodeIds"}.intersection(root))
    text(root["summary"], 1400)
    text(root["priority"], 800)
    strings(root["actions"], 12)
    names = {point["name"] for point in data.get("knowledgePoints", [])}
    require(names.issuperset(strings(root["weakPoints"], 20)))
    for field, key in (("resources", "resourceId"), ("tasks", "taskId")):
        allowed = {integer(item[key]) for item in data.get(field, [])}
        for row in array(root[field], 12):
            item_id = integer(row[key])
            require(item_id in allowed and "url" not in row and "fileUrl" not in row)
            allowed.remove(item_id)
            text(row["reason"], 800)


'''

_HOMEWORK = '''def validate(context, root):
    data = decode(context)
    text(root["overallComment"], 1500)
    require(not {"teacherNote", "reviewHistory"}.intersection(root))
    if "teacherNote" in data:
        text(root["teacherReply"], 800)

    # Only the submitted text can substantiate a score, never a review note or earlier AI reply.
    def verify(quote):
        snippet = text(quote, 180)
        require(len(snippet) >= 2 and any(snippet in block["text"] for block in data["submitText"]))

    remaining = set("RLKI")
    for row in array(root["dimensions"], 4):
        remaining.remove(row["dimensionCode"])
        integer(row["score"], 0, 100)
        text(row["reason"], 700)
        verify(row["evidence"])
    require(not remaining)
    ids = {point["knowledgeNodeId"] for point in data["knowledgePoints"]}
    for point in array(root["knowledgePoints"], 24):
        ids.remove(integer(point["knowledgeNodeId"]))
        status = point["coverageStatus"]
        require(status in ("CORRECT", "ERROR", "PARTIAL", "MISSING", "UNCERTAIN"))
        if point["evidence"] != "" or status not in ("MISSING", "UNCERTAIN"):
            verify(point["evidence"])
    require(not ids)


'''

_ENTRY = '''def main(context: str, raw: str) -> dict:
    try:
        require(isinstance(context, str) and context.strip())
        body = raw.strip()
        if body.startswith("\x60\x60\x60"):
            body = body[3:]
            if body[:4].lower() == "json":
                body = body[4:]
        if body.endswith("\x60\x60\x60"):
            body = body[:-3]
        body = body.strip()
        validate(context, decode(body))
        return {"result": body}
    except (ValueError, KeyError, TypeError, AttributeError, ArithmeticError, RecursionError):
        raise ValueError("模型结果未通过校验") from None
'''

_CHECKS = {
    "graph": _DRAFT + _GRAPH,
    "catalog": _STRINGS + _DRAFT + _CATALOG,
    "paper": _PAPER,
    "recommendation": _STRINGS + _RECOMMENDATION,
    "homework": _HOMEWORK,
}


def source(scene: str) -> str:
    """Return a standalone Python 3 node. No runtime imports from this project."""
    if scene not in _CHECKS:
        raise ValueError("不支持的工作流")
    return _COMMON + _CHECKS[scene] + _ENTRY
