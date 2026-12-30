import io
import json
from pathlib import Path
import unittest
from unittest.mock import patch

from wenshu_cli.common import Problem, encoded, load_json
from wenshu_cli.mcp import Bridge
from wenshu_cli.transport import Client, changes, preflight, preview

CTX = dict(load_json(Path(__file__).resolve().parents[1] / "示例" / "本机课程.json"), canDraft=True)
TASK = dict(kind="TASK", title="课前", classId=1, graphVersion=2, description="预测并解释",
            taskType="HOMEWORK", knowledgeNodeIds=[4])
DRAFT = preview(CTX, TASK, {"localOnly": "本机材料清单"})
TOKEN = "cw_" + "t" * 43


class Transport(unittest.TestCase):
    def test_stage_command_checks_batch_and_routes_to_teacher(self):
        from wenshu_cli.main import parser, execute
        with patch("wenshu_cli.main.Client") as client, patch("wenshu_cli.main.load_json", return_value=DRAFT):
            with self.assertRaises(Problem):
                execute(parser().parse_args(["stage"] + ["x.json"]*11))
            client.assert_not_called()
            execute(parser().parse_args(["stage", "x.json"]))
            client.return_value.stage.assert_called_once_with([DRAFT])
            client.return_value.submit.assert_not_called()

    def test_quiz_command_uses_preselected_pool_and_explicit_classes(self):
        from wenshu_cli.main import parser, execute
        with patch("wenshu_cli.main.Client") as client, patch("wenshu_cli.main.question_file",
                return_value={"requestId":"source"}) as source, patch("wenshu_cli.main.Bridge") as bridge:
            execute(parser().parse_args(["quiz", "--question-file", "本课.csv", "--title", "核对练习",
                "--class-id","700","--class-id","701","--minutes","15","--count","2","--total","10"]))
            source.assert_called_once_with("本课.csv", client.return_value.context.return_value)
            bridge.return_value.invoke.assert_called_once_with("preview_quizzes", dict(requestId="source",
                classIds=[700,701], title="核对练习", minutes=15, count=2, total=10))
            client.return_value.submit.assert_not_called()

    def test_reject_non_local_and_privileged_credentials(self):
        for address in ("http://127.0.0.1:18121?go", "http://example.com", "http://127.0.0.1.other:9",
                        "http://host@localhost:80", "https://localhost:80", "http://localhost:9/other"):
            with self.assertRaises(Problem):
                Client(address, TOKEN)
        with self.assertRaises(Problem):
            Client(token="user-1")
        c = Client(token=TOKEN)
        with self.assertRaises(Problem):
            c._call("/../grants")
        with self.assertRaises(Problem):
            c.status(-1)

    def test_preview_tamper_and_stale_rejected(self):
        self.assertNotIn("localOnly", encoded(preflight(DRAFT, CTX)))
        for bad in (dict(CTX, courseId=2), dict(CTX, graphVersion=3), dict(CTX, classes=[]), dict(CTX, nodes=[])):
            with self.assertRaises(Problem):
                preflight(DRAFT, bad)
        for props in (dict(TASK, title="已改"), dict(TASK, share=True), dict(TASK, knowledgeNodeIds=[]),
                      dict(TASK, description="密码：不要提交"), dict(TASK, description="/Users/teacher/桌面"),
                      dict(TASK, action="PUBLISH")):
            with self.assertRaises(Problem):
                preflight(dict(DRAFT, proposal=props), CTX)

    def test_web_changes_are_not_written_back(self):
        now = dict(CTX, graphVersion=3, nodes=CTX["nodes"][:-1])
        self.assertEqual([CTX["nodes"][-1]], changes(CTX, now)["nodes"]["previousOnly"])
        with self.assertRaises(Problem):
            changes(CTX, dict(now, courseId=2))

    def test_no_redirect_and_no_error_echo(self):
        c = Client(token=TOKEN)
        with patch("wenshu_cli.transport.http.client.HTTPConnection") as factory:
            response = factory.return_value.getresponse.return_value
            response.status = 302
            with self.assertRaises(Problem):
                c.context()
            self.assertEqual(1, factory.return_value.request.call_count)
            response.status = 200
            response.read.return_value = encoded({"code": 401, "message": TOKEN}).encode()
            with self.assertRaises(Problem) as exc:
                c.context()
            self.assertNotIn(TOKEN, str(exc.exception))

    def test_dry_run_then_read_back_and_never_send_raw_local_report(self):
        c = Client(token=TOKEN)
        receipt = {"id": 7, "revision": 1, "state": "PENDING"}
        with patch.object(c, "_call", side_effect=[CTX, CTX, dict(receipt, replayed=True), receipt]) as send:
            self.assertFalse(c.submit(DRAFT)["sent"])
            self.assertEqual(1, send.call_count)
            result = c.submit(DRAFT, send=True)
            self.assertEqual(receipt, result["receipt"])
            self.assertTrue(result["replayed"])
            self.assertFalse(result["published"])
            self.assertEqual("/drafts/7", send.call_args_list[-1].args[0])
            self.assertNotIn("localOnly", str(send.call_args_list))
            self.assertNotIn(TOKEN, str(result))

    def test_mcp_handshake_transport_and_default_read_only(self):
        c = Client(token=TOKEN)
        bridge = Bridge(c)
        commands = [
            {"id": 0, "method": "tools/list"},
            {"id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18"}},
            {"method": "notifications/initialized"}, {"id": 2, "method": "tools/list"},
            {"id": 3, "method": "tools/call", "params": {"name": "course_context", "arguments": {}}},
            {"id": 4, "method": "tools/call", "params": {"name": "send_prepared", "arguments": {}}},
        ]
        reader = io.BytesIO(("\n".join(encoded(dict(cmd, jsonrpc="2.0")) for cmd in commands) + "\n{?\n").encode())
        writer = io.BytesIO()
        with patch.object(c, "context", return_value=CTX):
            bridge.run(reader, writer)
        results = [json.loads(item) for item in writer.getvalue().splitlines()]
        self.assertEqual(6, len(results))
        self.assertEqual(-32002, results[0]["error"]["code"])
        self.assertEqual("2025-06-18", results[1]["result"]["protocolVersion"])
        self.assertEqual(["course_context", "draft_status", "lesson_agenda"], [t["name"] for t in results[2]["result"]["tools"]])
        self.assertFalse(results[3]["result"]["isError"])
        self.assertEqual(-32602, results[4]["error"]["code"])
        self.assertEqual(-32700, results[5]["error"]["code"])
        self.assertNotIn(TOKEN, writer.getvalue().decode())

    def test_mcp_only_preselected_plan_never_reads_caller_paths_or_publishes(self):
        c = Client(token=TOKEN)
        bridge = Bridge(c, [DRAFT], True)
        with patch.object(c, "context", return_value=CTX), patch.object(c, "stage", return_value={"sent": False}) as stage:
            plans = bridge.invoke("prepared_plans", {})
            self.assertNotIn("预测并解释", encoded(plans))
            self.assertNotIn("本机材料", encoded(plans))
            for name, args in (("send_prepared", {"requestId": "/tmp/foo"}), ("course_context", {"path": "."}),
                               ("propose_task", {"action": "APPROVE"}), ("publish", {}), ("draft_status", {"draftId": True})):
                with self.assertRaises(Problem):
                    bridge.invoke(name, args)
            stage.assert_not_called()
            with self.assertRaises(Problem):
                bridge.invoke("send_prepared", {"requestId": DRAFT["requestId"]})
            self.assertFalse(bridge.invoke("preview_prepared", {"requestId": DRAFT["requestId"]})["sent"])
            stage.assert_called_once_with([DRAFT])
            args = {k: v for k, v in TASK.items() if k != "kind"}
            bridge.invoke("propose_task", args)
            self.assertEqual("TASK", stage.call_args.args[0][0]["proposal"]["kind"])
            bridge.invoke("propose_memo", {k: args[k] for k in ("classId", "title", "description", "graphVersion")})
            self.assertFalse(stage.call_args.args[0][0]["proposal"]["share"])
