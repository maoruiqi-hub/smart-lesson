"""Read-only work for a local course folder and a previously authorized snapshot."""
from collections import defaultdict, deque
from datetime import date, timedelta
import re
from .common import require
from .inventory import selected
from .transport import context


def agenda(data, since=None, days=7, room=None):
    ctx = context(data)
    require(type(days) is int and 1 <= days <= 60, "日期窗口应在 1 到 60 天内")
    require(since is None or isinstance(since,str) and re.fullmatch(r"\d{4}-\d{2}-\d{2}", since), "请用 YYYY-MM-DD 表示起始日")
    begin = date.fromisoformat(since) if since else date.today()
    stop = begin + timedelta(days=days)
    classes = {c["id"]: c["name"] for c in ctx["classes"]}
    require(room is None or (type(room) is int and room in classes), "请选择本课程的开放班级")
    items = []
    for r in ctx.get("schedule", []):
        class_id = r.get("classId")
        if class_id not in classes or (room is not None and room != class_id):
            continue
        when = date.fromisoformat(r["date"])
        if not begin <= when < stop:
            continue
        references = []
        for book in ctx.get("materials", []):
            audience = book.get("audience", "")
            if audience == "*" or re.fullmatch(r",(?:[1-9]\d*,)+", audience) and f",{class_id}," in audience:
                references.append({k: book[k] for k in ("id", "revision", "seriesId")})
        notes = [dict(title=p["title"], description=p["description"]) for p in ctx.get("preferences", [])
                 if p.get("classId") == class_id and
                 (not p.get("expiresOn") or date.fromisoformat(p["expiresOn"]) >= max(when,date.today()))]
        items.append(dict(date=when.isoformat(), time=r["time"], classId=class_id,
                          className=classes[class_id], chapterId=r["chapterId"],
                          classMaterials=references, preferences=notes))
    items.sort(key=lambda item: (item["date"], item["time"], item["classId"]))
    return dict(courseId=ctx["courseId"], graphVersion=ctx["graphVersion"], start=begin.isoformat(), days=days,
                lessons=items, note="资料版号按班列出，未推断它覆盖本节。只列教师已共享且在课次日仍有效的偏好。")


def compare(root, manifest, older, newer):
    """Match whole fragments one to one in linear space, preserving additional duplicate occurrences."""
    before, after = [selected(root, manifest, i) for i in (older, newer)]
    def source(v):
        name, digest, doc = v
        return dict(source=name, fingerprint=digest, warnings=sorted(doc.warnings), fragments=len(doc.lines))
    def fragment(n, doc):
        location, text = doc.lines[n]
        return dict(index=n+1, location=location, excerpt=text[:300], truncated=len(text)>300)
    left, right = before[2], after[2]
    known = defaultdict(deque)
    # Python is sensitive to indentation and case. Do not normalize those differences away.
    for n, (_, line) in enumerate(left.lines):
        known[line].append(n)
    same = []
    additions = []
    for n, (_, line) in enumerate(right.lines):
        if known.get(line):
            prior = known[line].popleft()
            same.append(dict(before=prior+1, after=n+1))
        else:
            additions.append(fragment(n, right))
    lost = [fragment(i, left) for i in sorted(pos for group in known.values() for pos in group)]
    return dict(before=source(before), after=source(after), common=len(same),
                changedPosition=[r for r in same if r["before"] != r["after"]],
                previousOnly=lost, currentOnly=additions,
                note="比较提取后的完整片段。顺序改变单独列出，旧例是否继续使用由老师决定。")
