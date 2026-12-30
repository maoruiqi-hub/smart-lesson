"""Redacted summaries of teacher-selected drafts. Never copy notes or source text to the host."""
from collections import Counter

from .common import Problem, require
from .transport import preflight


def category(note):
    if not note:
        return "可用"
    if any(s in note for s in ("公式", "图片", "题干", "题型", "表格", "未识别", "选项编号", "字段")):
        return "解析待核"
    if "答案" in note or "选项" in note:
        return "答案或选项待核"
    if "超纲" in note or "未关联" in note:
        return "知识点待核"
    if "重复题" in note or "近期已使用" in note:
        return "重复或近期已用"
    return "解析待核"


def paper_summary(questions):
    chosen = [q for q in questions if q.get("selected") is True]
    return dict(selected=len(chosen), points=round(sum(q["points"] for q in chosen), 2),
                minutes=sum(q["estimatedMinutes"] for q in chosen),
                groups=dict(Counter(category(q.get("reviewNote")) for q in questions)),
                selectedIssues=sum(bool(q.get("reviewNote")) for q in chosen))


def inspect_plans(plans, ctx):
    require(1 <= len(plans) <= 50, "每次请选 1 至 50 份预览")
    result, seen = [], set()
    for index, draft in enumerate(plans, 1):
        row = dict(index=index, ready=False)
        result.append(row)
        try:
            body = preflight(draft, ctx)
            key, p = body["requestId"], body["proposal"]
            if key in seen:
                row.update(reason="本批已包含相同草稿")
                continue
            seen.add(key)
            questions = p.get("questions", [])
            row.update(requestId=key, title=p["title"], classId=p["classId"], kind=p["kind"],
                       questions=len(questions), sources=len(p.get("sources", [])))
            if p["kind"] == "PAPER":
                summary = paper_summary(questions)
                row["paper"] = summary
                require(summary["selected"] > 0, "未选出符合要求的题，需重新组卷")
                require(not summary["selectedIssues"], "已选题存在待核问题")
                require(summary["minutes"] <= p["minutes"], "已选题超过限定时长")
            row["ready"] = True
        except Problem as exc:
            row["reason"] = str(exc)
        except (TypeError, KeyError, ValueError, AttributeError, OverflowError, RecursionError):
            row["reason"] = "预览格式异常，请重新生成"
    return result


def batch(plans, ctx, client=None, receipts=None):
    """One grant per receipt folder. Re-read confirmed drafts and stop on an uncertain write."""
    from pathlib import Path
    from .common import load_json, save, sha

    rows = inspect_plans(plans, ctx)
    result = dict(courseId=ctx["courseId"], graphVersion=ctx["graphVersion"], items=rows,
                  published=False, mode="送审" if client else "预检", complete=False)
    if client is None:
        result["complete"] = all(row["ready"] for row in rows)
        return result
    require(ctx.get("canDraft") is True, "该连接是只读的")
    require(receipts, "批量送审需要指定回执目录")
    folder = Path(receipts)
    require(not folder.is_symlink(), "请使用独立的回执目录")
    stamp = dict(courseId=ctx["courseId"], grant=sha("wenshu-batch:" + client.token))
    guard = folder / "授权.json"
    if guard.exists():
        require(load_json(guard) == stamp, "课程或授权已变化，请在教师端核对上次记录，不能跨授权续传")
    else:
        require(not folder.exists() or not any(folder.iterdir()), "请指定空目录或使用原回执目录")
        save(guard, stamp)
    for draft, row in zip(plans, rows):
        row["state"] = "等待送审" if row["ready"] else "跳过"
    for draft, row in zip(plans, rows):
        if not row["ready"]:
            continue
        key = row["requestId"]
        path = folder / (key + ".json")
        try:
            if path.exists():
                saved = load_json(path)
                require(saved["requestId"] == key, "回执不匹配")
                row.update(state="已回读", receipt=client.status(saved["id"]))
            else:
                reply = client.submit(draft, send=True)
                save(path, dict(requestId=key, id=reply["receipt"]["id"]))
                row.update(state="已回读" if reply["replayed"] else "已送审", **reply)
        except (OSError, KeyError, TypeError, ValueError, AttributeError, OverflowError) as exc:
            row.update(state="需核对", reason=str(exc) if isinstance(exc, Problem) else "未确认结果，请核对教师端与本机回执")
            break
    result["complete"] = all(row["state"] in ("已送审", "已回读") for row in rows)
    return result
