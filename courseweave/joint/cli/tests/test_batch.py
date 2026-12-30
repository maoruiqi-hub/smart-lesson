from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import Mock, patch

from wenshu_cli.common import load_json, encoded, Problem
from wenshu_cli.mcp import Bridge
from wenshu_cli.questions import question_file
from wenshu_cli.review import batch
from wenshu_cli.transport import Client, preview

ROOT = Path(__file__).resolve().parents[1] / "示例"
CTX = dict(load_json(ROOT / "验收班.json"), canDraft=True, canPreview=True)
FILE = ROOT / "课程目录/2026/课堂小测.csv"


class Batch(unittest.TestCase):
    def setUp(self):
        self.pool = question_file(FILE, CTX)
        self.client = Mock(token="not-a-real-token")
        self.client.context.return_value = CTX
        self.client.stage.return_value = dict(sent=False, published=False)
        self.bridge = Bridge(self.client, [], True, self.pool)
        self.args = dict(requestId=self.pool["requestId"], title="复测", classIds=[1,2], count=3, minutes=20, total=10)

    def test_joint_course_does_not_reuse_numeric_topics_from_legacy_files(self):
        from wenshu_cli.questions import topic_map, topics
        mapping=topic_map(dict(CTX, topicInput="names",nodes=[{"id":4,"name":"切片"},{"id":133,"name":"左连接"}]))
        self.assertEqual(topics("4、左连接", mapping), ([133], ["4"]))

    def test_redacted_two_room_preview_no_draft(self):
        info = self.bridge.invoke("prepared_plans", {})[0]
        self.assertEqual(info["kind"], "QUESTION_POOL")
        self.assertNotIn("classId", info)
        self.assertEqual(info["paper"]["groups"]["可用"], 4)
        result = self.bridge.invoke("preview_quizzes", self.args)
        self.assertFalse(result["sent"])
        self.assertEqual([r["overlap"] for r in result["classes"]], [0,2])
        for text in ["名册甲乙丙","课堂小测.csv","旧稿待核","随机森林","逐行配对"]:
            self.assertNotIn(text, encoded([info, result]))
        plans = self.client.stage.call_args.args[0]
        self.assertEqual([r["proposal"]["classId"] for r in plans],[1,2])
        self.assertTrue(all(len(p["proposal"]["questions"])==3 for p in plans))
        self.client.submit.assert_not_called()

    def test_agent_time_limit_is_not_the_estimate(self):
        result = self.bridge.invoke("preview_quizzes", dict(self.args, count=2, total=6, minutes=12))
        self.assertEqual([(12, 7, 0), (12, 10, 0)],
                         [(r["timeLimitMinutes"], r["estimatedMinutes"], r["overlap"]) for r in result["classes"]])
        for row, draft in zip(result["classes"], self.client.stage.call_args.args[0]):
            self.assertNotIn("minutes", row)
            self.assertEqual(draft["proposal"]["minutes"], row["timeLimitMinutes"])
            self.assertEqual((row["selected"], row["points"]), (2, 6))
        self.client.submit.assert_not_called()

    def test_unsupported_inputs_leave_all_classes_untouched(self):
        for updates in [dict(count=20),dict(total=1),dict(classIds=[1,3]),dict(classIds=[1,1]),
                        dict(path="/tmp"),dict(classIds=[False]),dict(minutes=1)]:
            with self.assertRaises(Problem):
                self.bridge.invoke("preview_quizzes", dict(self.args,**updates))
        with self.assertRaises(Problem):
            self.bridge.invoke("preview_prepared",dict(requestId=self.pool["requestId"]))
        self.client.stage.assert_not_called()
        with self.assertRaises(Problem):
            question_file(FILE,CTX,"0"*64)

    def test_stale_preview_does_not_hide_another(self):
        old = preview(dict(CTX,graphVersion=14), dict(self.pool["proposal"], graphVersion=14))
        rows = batch([old,self.pool,self.pool], CTX)["items"]
        self.assertEqual([r["ready"] for r in rows], [False,True,False])
        self.assertNotIn("title", rows[0])

    def test_resume_verifies_previous_receipt_without_resending(self):
        a = preview(CTX, dict(self.pool["proposal"], title="第一份"))
        b = preview(CTX, dict(self.pool["proposal"], title="第二份"))
        self.client.submit.side_effect = [dict(receipt=dict(id=1),replayed=False),Problem("网络中断"),
                                          dict(receipt=dict(id=2),replayed=True)]
        self.client.status.return_value = dict(id=1,state="PENDING",revision=1)
        with TemporaryDirectory() as folder:
            self.assertFalse(batch([a,b],CTX,self.client,folder)["complete"])
            self.assertTrue(batch([a,b],CTX,self.client,folder)["complete"])
            self.assertEqual(self.client.submit.call_count,3)
            self.client.status.assert_called_once_with(1)
            self.client.token="different"
            with self.assertRaises(Problem):
                batch([a,b],CTX,self.client,folder)

    def test_only_preview_route_and_no_local_report(self):
        c=Client(token="cw_"+"a"*43)
        with patch.object(c,"_call",side_effect=[CTX,dict(size=1,batchId="b"*64,expiresAt="test")]) as call:
            result=c.stage([self.pool])
            self.assertFalse(result["sent"])
            self.assertIn("&batch=",result["reviewUrl"])
            self.assertEqual(call.call_args.args[0],"/previews")
            self.assertNotIn("localReport",encoded(call.call_args.args[1]))
