import argparse
import sys

from . import __version__
from .common import Problem, dump, load_json, require, save
from .inventory import scan, selected, excerpts
from .mcp import Bridge
from .planning import agenda, compare
from .questions import paper, question_file
from .review import batch
from .semester import audit_sources, hours_plan, next_term
from .transport import Client, DEFAULT_POLICY, DEFAULT_PROBE, TYPES, context, preview, changes


def parser():
    p = argparse.ArgumentParser(prog="wenshu", description="文枢 · 本地整理和教师审阅。只写教学草稿，不发布、不改分。")
    p.add_argument("--version", action="version", version=__version__)
    sub = p.add_subparsers(dest="command", required=True, title="操作")
    def command(name, help_text, output=True):
        group = sub.add_parser(name, help=help_text, description=help_text)
        if output:
            group.add_argument("-o", "--out", metavar="JSON", help="写新文件，默认输出到屏幕")
        return group
    def source(group):
        group.add_argument("root", help="已许可的目录，禁止链接")
        group.add_argument("--manifest", required=True, help="本机清单 JSON")
    def where(group):
        group.add_argument("--context", required=True, help="课程上下文 JSON")
        group.add_argument("--class-id", type=int, required=True, help="目标班级的 ID")
        group.add_argument("--title", required=True, help="草稿标题")
        group.add_argument("--description", default="", help="草稿说明，只填写已脱敏内容")
    def policy(group):
        group.add_argument("--policy", default=DEFAULT_POLICY, help="AI 协作边界")
        group.add_argument("--probe", default=DEFAULT_PROBE, help="独立检验方式")
    command("login", "验证文枢 API 密钥并保存在当前系统用户下", False)
    command("logout", "移除本机保存的密钥", False)
    g = command("scan", "本机盘点、指纹去重及版本差异")
    g.add_argument("root")
    g.add_argument("--previous", help="上轮清单，标出新增、改名、变化与缺失")
    g.add_argument("--inspect", action="store_true", help="在本机进一步检查正文、损坏和隐藏内容")
    g = command("show", "本地只读检查单份文件。片段序号用于选择范围")
    source(g)
    g.add_argument("--id", required=True)
    g = command("compare", "核对两个版本，找回本期遗漏的旧例和新增片段")
    source(g)
    g.add_argument("--old", required=True)
    g.add_argument("--new", required=True)
    g = command("audit-sources", "按指纹和原句核对旧稿，列出换版、改名、多份副本与缺失")
    source(g)
    g.add_argument("--previous", required=True, help="先前保存的建课预览 JSON")
    g = command("next-term", "按新大纲和目标班级建新稿，只复用指定且原文仍可核对的教学片段")
    source(g)
    g.add_argument("--previous", required=True, help="先前保存的建课预览 JSON")
    g.add_argument("--context", required=True, help="新一期的课程上下文 JSON")
    g.add_argument("--class-id", required=True, type=int, help="新一期开放教学班的编号")
    g.add_argument("--title", required=True, help="本期备课标题")
    g.add_argument("--syllabus", required=True, help="本期大纲编号，不根据文件时间推断")
    g.add_argument("--reuse", action="append", default=[], help="复用编号，可重复指定。未选择的旧材料不会转入")
    g.add_argument("--units", help="原章节学时和最低学时的 JSON，搭配 --hours")
    g.add_argument("--hours", type=int, help="本期计划总学时")
    g = command("agenda", "按日程、教学班与资料版号生成备课清单")
    g.add_argument("--context", required=True)
    g.add_argument("--start", help="起始日，默认今天，格式 YYYY-MM-DD")
    g.add_argument("--days", type=int, default=7)
    g.add_argument("--class-id", type=int)
    g = command("course", "在本机预览建课材料，默认学生不可见")
    source(g); where(g)
    g.add_argument("--pick", action="append", required=True, help="编号:用途[:1-5]，可重复。用途 SYLLABUS/LESSON/EXERCISE/HISTORY/CODE/EXAMPLE")
    g = command("paper", "从已脱敏题源整理候选，按分钟、题数与分值试组卷")
    source(g); where(g); policy(g)
    g.add_argument("--pick", action="append", required=True, help="文件编号，可重复")
    g.add_argument("--minutes", type=int, default=20)
    g.add_argument("--count", type=int, default=0, help="要求的题数，省略则不限")
    g.add_argument("--total", help="要求的总分")
    g.add_argument("--emphasis", type=int, action="append", default=[], help="优先核查的知识点编号，可重复")
    g.add_argument("--avoid", action="append", default=[], help="排除之前一份文枢预览或教师交接包已选的题，可重复")
    g = command("task", "五类任务设计，必须关联本课程正式知识点")
    where(g); policy(g)
    g.add_argument("--type", choices=TYPES, required=True)
    g.add_argument("--node", type=int, action="append", required=True, help="有效知识点 ID，可重复")
    g = command("memo", "给教师留一条待核的教学偏好，默认私有")
    where(g)
    g.add_argument("--expires", default="", help="可选 YYYY-MM-DD")
    g = command("context", "只读教师授权的当前课程摘要。使用本机已配置的 API 密钥")
    g = command("diff", "本地比较两次课程摘要，列出两端独有的记录")
    g.add_argument("old"); g.add_argument("new")
    g = command("batch", "逐份核对预览，显式送审时按回执续传。不发布。", False)
    g.add_argument("plans", nargs="+", help="教师预选的 1 至 50 个预览文件")
    g.add_argument("--context", help="离线预检使用的课程摘要，仅限预检")
    g.add_argument("--send", action="store_true", help="只送审预检通过项，未确认结果时停止")
    g.add_argument("--receipts", help="本批独立的本机回执目录，续传时沿用")
    g = command("stage", "把预选的本地草稿暂存到教师网页，返回核对链接，不发布", False)
    g.add_argument("plans", nargs="+", help="教师预选的 1 至 10 份预览 JSON")
    g = command("quiz", "用脱敏题源按班组卷，暂存到教师网页供核对，不发布", False)
    g.add_argument("--question-file", required=True)
    g.add_argument("--class-id", action="append", type=int, required=True, help="目标班，可重复")
    g.add_argument("--title", required=True)
    for key in ("count", "total", "minutes"):
        g.add_argument("--" + key, type=int, required=True)
    g = command("submit", "回读课程检查草稿。只有显式 --send 才写入教学端")
    g.add_argument("preview")
    g.add_argument("--send", action="store_true", help="送入教师审阅，绝不发布")
    g = command("status", "核对密钥连接状态，提供草稿 ID 时核对送审结果")
    g.add_argument("id", type=int, nargs="?")
    g = command("mcp", "作为 stdio 工具运行。默认只读，不允许按模型给出的路径读取本机文件", False)
    g.add_argument("--plan", action="append", default=[], help="启动时指定教师已预览的文件，可重复")
    g.add_argument("--question-file", help="教师预选的单份脱敏题源，只用于本机筛题")
    g.add_argument("--expected-file", help=argparse.SUPPRESS)
    g.add_argument("--allow-drafts", action="store_true", help="允许在本机暂存预览，教师在网页确认后才送审")
    return p


def execute(args):
    op = args.command
    if op in ("login", "logout") or (op == "status" and args.id is None):
        import getpass
        import os
        from urllib.parse import urlsplit
        from . import credentials
        from .transport import DEFAULT_BASE
        if op == "logout":
            port = urlsplit(os.environ.get("WENSHU_BASE_URL") or DEFAULT_BASE).port
            credentials.path(port).unlink(missing_ok=True)
            return {"message":"已移除本机密钥。如需终止所有设备访问，请在教师端撤销。"}
        token = None
        if op == "login":
            token = (getpass.getpass("粘贴文枢 API 密钥（不回显）：") if sys.stdin.isatty()
                     else sys.stdin.readline(100)).strip()
        api = Client(token=token)
        course = api.context()
        if op == "login":
            credentials.save(api.port, api.token)
        return {"connected":True, "course":course.get("courseName"),"canPreview":course.get("canPreview",False)}

    if op == "scan":
        return scan(args.root, load_json(args.previous) if args.previous else None, args.inspect)
    if op == "audit-sources":
        return audit_sources(args.root, load_json(args.manifest), load_json(args.previous))
    if op == "next-term":
        require((args.units is None) == (args.hours is None), "请同时提供 --units 和 --hours，或都不提供")
        allocation = hours_plan(load_json(args.units), args.hours) if args.units else None
        return next_term(args.root, load_json(args.manifest), load_json(args.previous), load_json(args.context),
                         args.class_id, args.title, args.syllabus, args.reuse, allocation)
    if op == "compare":
        return compare(args.root, load_json(args.manifest), args.old, args.new)
    if op == "agenda":
        return agenda(load_json(args.context), args.start, args.days, args.class_id)
    if op == "show":
        name, digest, doc = selected(args.root, load_json(args.manifest), args.id)
        return dict(source=name, fingerprint=digest, warnings=sorted(doc.warnings),
                    excerpts=[{"index": i, "location": loc, "text": body}
                              for i, (loc, body) in enumerate(doc.lines, 1)])
    if op == "context":
        return Client().context()
    if op == "diff":
        return changes(load_json(args.old), load_json(args.new))
    if op == "batch":
        require(not args.context or not args.send, "送审必须回读当前课程，不使用离线上下文")
        require(bool(args.receipts) == args.send, "仅送审时须同时提供 --send 与 --receipts")
        require(len(args.plans) <= 50, "每批最多 50 份")
        plans = [load_json(file, 2 * 1024 * 1024) for file in args.plans]
        if args.context:
            return batch(plans, context(load_json(args.context)))
        client = Client()
        return batch(plans, client.context(), client if args.send else None, args.receipts)
    if op == "stage":
        require(len(args.plans) <= 10, "每批最多 10 份")
        return Client().stage([load_json(file, 2 * 1024 * 1024) for file in args.plans])
    if op == "quiz":
        client = Client()
        pool = question_file(args.question_file, client.context())
        return Bridge(client, [], True, pool).invoke("preview_quizzes", dict(
            requestId=pool["requestId"], classIds=args.class_id, title=args.title,
            count=args.count, total=args.total, minutes=args.minutes))
    if op == "submit":
        return Client().submit(load_json(args.preview), args.send)
    if op == "status":
        return Client().status(args.id)
    if op == "mcp":
        client = Client()
        plans = [load_json(f) for f in args.plan]
        pool = question_file(args.question_file, client.context(), args.expected_file) if args.question_file else None
        Bridge(client, plans, args.allow_drafts, pool).run()
        return None
    ctx = context(load_json(args.context))
    p = dict(kind=op.upper(), title=args.title, description=args.description, classId=args.class_id,
             graphVersion=ctx["graphVersion"])
    report = {}
    if op in ("task", "paper"):
        p.update(aiPolicy=args.policy, probe=args.probe)
    if op == "course":
        parts, issues = excerpts(args.root, load_json(args.manifest), args.pick)
        p["sources"] = parts
        plans = {item["source"] + " · " + item["fingerprint"][:10] for item in parts if item["role"] == "SYLLABUS"}
        report = {"warnings": issues, "syllabusChoices": sorted(plans), "excerpts": len(parts),
                  "scopeCheck": "请比较不同大纲" if len(plans) > 1 else "请先确认本学期范围" if not plans else "已指定大纲，待核"}
    elif op == "paper":
        used = []
        for file in args.avoid:
            data = load_json(file)
            require(data.get("schema") in ("wenshu.preview.v1", "wenshu.teacher-candidate.v1")
                    and data.get("courseId") == ctx["courseId"], "排除清单不属于本课或格式无效")
            used.extend(data.get("proposal", data)["questions"])
        require(set(args.emphasis) <= {n["id"] for n in ctx["nodes"]}, "优先考点不在本课程")
        items, report = paper(args.root, load_json(args.manifest), args.pick, ctx, args.minutes, args.count,
                              args.total, used, args.emphasis)
        p.update(minutes=args.minutes, questions=items)
    elif op == "task":
        p.update(taskType=args.type, knowledgeNodeIds=sorted(set(args.node)))
    elif op == "memo":
        require(args.description.strip(), "请用 --description 填写待核经验")
        p.update(expiresOn=args.expires, share=False)
    return preview(ctx, p, report)


def main(argv=None):
    args = parser().parse_args(argv)
    try:
        if getattr(args, "out", None) and args.command == "submit" and args.send:
            raise Problem("送审结果仅输出到终端，避免误以为本机保存失败就是送审失败")
        data = execute(args)
        if data is not None:
            if getattr(args, "out", None):
                save(args.out, data, getattr(args, "root", None))
            else:
                sys.stdout.write(dump(data))
                if args.command == "batch" and not data["complete"]:
                    return 1
        return 0
    except Problem as exc:
        print("文枢未完成操作，" + str(exc), file=sys.stderr)
    except (OSError, ValueError, TypeError, KeyError, RecursionError, AttributeError, IndexError, OverflowError):
        print("未完成，请核对文件格式、编号、读写权限与本机连接。未确认送审时请先回读。", file=sys.stderr)
    return 2
