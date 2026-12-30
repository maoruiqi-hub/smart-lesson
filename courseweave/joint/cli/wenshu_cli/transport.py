"""Course-scoped requests only. No cookies, proxies, redirects or privileged endpoints."""
import http.client
import json
import os
from pathlib import Path
from . import credentials
import re
from urllib.parse import urlsplit

from .common import Problem, encoded, require, sensitive, sha

SCHEMA = "wenshu.preview.v1"
TYPES = ("HOMEWORK", "READING", "VIDEO", "EXAM", "CHECKIN")
PORTABLE = (Path(__file__).resolve().parents[1]/"portable.flag").is_file()
DEFAULT_BASE = "http://127.0.0.1:18438" if PORTABLE else "http://127.0.0.1:18138"
DEFAULT_POLICY = "先独立预测，再用工具核对。标出工具建议和自己的修正。"
DEFAULT_PROBE = "独立完成一个条件改变的例子，解释选择并给出反例。"
PUBLIC = {"kind", "title", "classId", "graphVersion", "description", "taskType", "knowledgeNodeIds",
          "questions", "sources", "aiPolicy", "probe", "minutes", "expiresOn", "share"}
SOURCE = {"source", "location", "role", "text", "fingerprint"}
QUESTION = {"type", "stem", "options", "answer", "analysis", "points", "knowledgeNodeIds", "source", "selected", "reviewNote", "estimatedMinutes"}


def positive(x):
    return type(x) is int and 0 < x < 2**53


def context(data):
    require(isinstance(data, dict) and data.get("schema") == "wenshu.context.v1" and positive(data.get("courseId"))
            and type(data.get("graphVersion")) is int and data["graphVersion"] >= 0, "课程上下文格式错误")
    for field in ["nodes", "classes"]:
        require(isinstance(data.get(field), list) and all(isinstance(row, dict) and positive(row.get("id"))
                and isinstance(row.get("name"), str) for row in data[field]), "班级与知识点格式错误")
    return data


def changes(old, new):
    before, now = context(old), context(new)
    require(before["courseId"] == now["courseId"], "不能比较不同课程")
    report = {"courseId": now["courseId"], "graphVersions": [old["graphVersion"], new["graphVersion"]]}
    for name in ("classes", "nodes", "edges", "materials", "schedule", "preferences"):
        a = {encoded(row): row for row in before.get(name, [])}
        b = {encoded(row): row for row in now.get(name, [])}
        report[name] = {"previousOnly": [a[k] for k in sorted(a.keys() - b.keys())],
                        "currentOnly": [b[k] for k in sorted(b.keys() - a.keys())]}
    return report


def check(proposal, ctx):
    require(isinstance(proposal, dict) and not proposal.keys() - PUBLIC
            and proposal.get("kind") in ("PAPER", "COURSE", "TASK", "MEMO"), "不支持的草稿字段或类型")
    require(not proposal.get("share"), "请由教师决定是否共享偏好")
    require(positive(proposal.get("classId")) and proposal["classId"] in {r["id"] for r in ctx["classes"]}, "目标班级已变化或不在本课")
    require(type(proposal.get("graphVersion")) is int and proposal["graphVersion"] == ctx["graphVersion"],
            "图谱版本已变化，请用最新上下文重新核对")
    require(isinstance(proposal.get("title"), str) and 0 < len(proposal["title"].strip()) <= 160, "请填写标题，最多 160 字")
    valid = {n["id"] for n in ctx["nodes"]}
    for item in [proposal] + proposal.get("questions", []):
        ids = item.get("knowledgeNodeIds", [])
        require(isinstance(ids, list) and all(positive(i) and i in valid for i in ids), "请核对本课正式知识点")
    if proposal["kind"] == "TASK":
        require(proposal.get("taskType") in TYPES and proposal.get("knowledgeNodeIds"), "任务至少关联一个有效知识点")
    for row in proposal.get("questions", []):
        require(row.keys() <= QUESTION, "题目存在未识别字段")
        require(not re.search(r"[/\\\r\n]", row.get("source", "")), "题源不能含路径或换行")
        duration = row.get("estimatedMinutes")
        require(duration is None or positive(duration) and duration <= 300, "题目用时应为 1 至 300 分钟")
    for row in proposal.get("sources", []):
        require(row.keys() <= SOURCE and re.fullmatch(r"[0-9a-f]{64}", row["fingerprint"]), "材料片段格式错误")
        require(not re.search(r"[/\\\r\n]", row["source"] + row["location"]), "禁止传输本机路径")
    body = encoded(proposal)
    require(not re.search(r'(?i)(?:/Users/|/home/|[A-Z]:\\\\Users\\\\)', body), "检测到本机路径，请仅保留材料名")
    for section in (proposal, *proposal.get("questions", []), *proposal.get("sources", [])):
        for k, value in section.items():
            if isinstance(value, str) and k != "fingerprint":
                require(not sensitive(value), "检测到疑似隐私或密钥，请核对")
        for opt in section.get("options", []):
            require(not sensitive(opt), "选项可能含隐私或密钥")
    require(len(body.encode("utf-16-le")) <= 1100000, "请按章节拆分草稿")


def preview(ctx, proposal, report=None):
    ctx = context(ctx)
    proposal = {"share": False, **proposal}
    check(proposal, ctx)
    fingerprint = sha(encoded({"courseId": ctx["courseId"], "proposal": proposal}))
    return {"schema": SCHEMA, "courseId": ctx["courseId"], "courseName": ctx.get("courseName", ""),
            "requestId": "cli-" + fingerprint, "proposal": proposal, "localReport": report or {}}


def preflight(draft, ctx):
    require(isinstance(draft, dict) and draft.get("schema") == SCHEMA and ctx["courseId"] == draft.get("courseId"),
            "草稿不属于授权课程")
    expected = preview(ctx, draft["proposal"])["requestId"]
    require(draft.get("requestId") == expected, "内容自预览以来有变化，请重新生成预览")
    return {"requestId": expected, "proposal": draft["proposal"]}


class Client:
    def __init__(self, base=None, token=None):
        raw = base or os.environ.get("WENSHU_BASE_URL") or DEFAULT_BASE
        parts = urlsplit(raw)
        require(parts.scheme == "http" and parts.hostname in ("127.0.0.1", "localhost", "::1")
                and not parts.username and not parts.password and parts.port
                and parts.path in ("", "/") and not parts.query and not parts.fragment, "本机版只连接明确的回环地址与端口")
        self.host = "::1" if parts.hostname == "::1" else "127.0.0.1"
        self.port = parts.port
        self.token = (token if token is not None else os.environ.get("WENSHU_API_KEY")
                      or os.environ.get("WENSHU_TOKEN") or credentials.load(self.port))
        require(re.fullmatch(r"cw_[a-zA-Z0-9_-]{43}", self.token), "请先运行 wenshu.py login，输入教师端创建的文枢 API 密钥")

    def _call(self, path, body=None):
        require(re.fullmatch(r"/(?:context|previews|drafts(?:/[1-9][0-9]*)?)", path), "未允许的接口")
        data = encoded(body).encode("utf-8") if body is not None else None
        connection = http.client.HTTPConnection(self.host, self.port, timeout=15)
        try:
            connection.request("POST" if data else "GET", "/api/knowledge/v1/assistant/agent" + path, data,
                               {"Authorization": "Bearer " + self.token, "Content-Type": "application/json"})
            response = connection.getresponse()
            require(response.status == 200, f"教学服务 HTTP {response.status}，已停止，未跟随跳转或重试")
            raw = response.read(4_194_305)
            require(len(raw) <= 4_194_304, "响应过大")
            reply = json.loads(raw)
        except Problem:
            raise
        except (OSError, http.client.HTTPException, ValueError):
            raise Problem("未能确认服务响应，检查连接。保留同一预览和授权，重试时使用原请求编号") from None
        finally:
            connection.close()
        require(isinstance(reply, dict), "教学服务响应格式错误")
        if reply.get("code") != 200:
            errors = {400: "草稿字段无效或含疑似敏感内容", 401: "文枢 API 密钥无效、停用或已撤销",
                      403: "没有当前操作权限", 404: "未找到本连接的记录", 409: "班级、图谱或请求内容已变化，先核对差异",
                      422: "引用不属于本课或已失效"}
            raise Problem(errors.get(reply.get("code"), "教学服务没有确认成功，请保留原请求并在教师端核对"))
        return reply.get("data")

    def context(self):
        return context(self._call("/context"))

    def status(self, identifier):
        require(positive(identifier), "请提供有效的草稿编号")
        result = self._call("/drafts/" + str(identifier))
        require(result.get("id") == identifier and result.get("state") in ("PENDING", "APPROVED", "ARCHIVED")
                and positive(result.get("revision")), "未能确认回执")
        return {k: result[k] for k in ("id", "state", "revision")}

    def submit(self, draft, send=False):
        latest = self.context()
        body = preflight(draft, latest)
        if not send:
            return {"sent": False, "canDraft": latest.get("canDraft", False), "preview": body}
        require(latest.get("canDraft") is True, "该连接不允许直接送审。预览授权请使用 stage，再由教师网页确认" if latest.get("canPreview") else "该连接是只读的")
        created = self._call("/drafts", body)
        require(positive(created.get("id")), "未收到草稿编号，请核对记录")
        receipt = self.status(created["id"])
        require(receipt["revision"] >= created["revision"], "回读版本异常，请核实记录")
        result = {"sent": True, "published": False, "replayed": bool(created.get("replayed")), "receipt": receipt}
        port = os.environ.get("WENSHU_WEB_PORT", {18121:"15221",18138:"15438",18438:"18438"}.get(self.port, ""))
        if re.fullmatch(r"[1-9][0-9]{0,4}", port) and int(port) < 65536:
            result["reviewUrl"] = ("http://127.0.0.1:" + port + "/teacher/assistant?courseId=" +
                                   str(latest["courseId"]) + "&classId=" + str(body["proposal"]["classId"]) +
                                   "&draftId=" + str(receipt["id"]))
        return result

    def stage(self, drafts):
        ctx = self.context()
        require(ctx.get("canPreview") is True, "请使用支持教师确认的新版本教学服务和预览授权")
        require(1 <= len(drafts) <= 10, "每批 1 至 10 份")
        port = os.environ.get("WENSHU_WEB_PORT", {18121:"15221",18138:"15438",18438:"18438"}.get(self.port, ""))
        require(re.fullmatch(r"[1-9][0-9]{0,4}", port) and int(port) < 65536, "请配置教师网页端口")
        ticket = self._call("/previews", [preflight(d, ctx) for d in drafts])
        require(isinstance(ticket, dict) and re.fullmatch("[a-f0-9]{64}", ticket.get("batchId", ""))
                and ticket.get("size") == len(drafts), "未确认预览链接")
        return dict(sent=False, published=False, size=len(drafts), expiresAt=ticket["expiresAt"],
                    reviewUrl=f"http://127.0.0.1:{port}/teacher/assistant?courseId={ctx['courseId']}&batch={ticket['batchId']}",
                    note="请教师打开链接核对并整批确认。未创建草稿。")
