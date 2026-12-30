import json
import unittest
from copy import deepcopy
from pathlib import Path
from tempfile import TemporaryDirectory

from wenshu_cli.common import Problem, dump, load_json, save
from wenshu_cli.inventory import scan, excerpts
from wenshu_cli.main import main
from wenshu_cli.semester import audit_sources, next_term, hours_plan
from wenshu_cli.transport import preview, preflight

BASE = Path(__file__).resolve().parents[1] / "示例"
OLD = load_json(BASE / "验收班.json")
NEW = dict(OLD, courseId=35, graphVersion=0, classes=[{"id": 41, "name": "本学期"}],
           preferences=[{"description": "不可继承"}], nodes=[], edges=[])


class Semester(unittest.TestCase):
    def setUp(self):
        folder = TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.base = Path(folder.name)
        self.root = self.base / "课程"
        self.root.mkdir()
        self.write("过往大纲.md", "旧要求，不能自动迁入")
        self.write("本期大纲.md", "本期要求，核对连接键")
        self.write("举例.md", "保留未匹配行\n未选摘录\n练习按人计数")
        self.write("原理.md", "找出缺失项")
        self.write("留档.md", "仅历史参考")
        self.m, self.ids = self.fresh()
        self.prior = self.plan()
        self.new = self.ids["本期大纲.md"]

    def write(self, name, body):
        (self.root / name).write_text(body, encoding="utf-8")

    def fresh(self):
        manifest = scan(self.root, inspect=True)
        return manifest, {r["path"]: r["id"] for r in manifest["files"]}

    def plan(self):
        docs, _ = excerpts(self.root, self.m, [
            self.ids["过往大纲.md"]+":SYLLABUS", self.ids["举例.md"]+":EXAMPLE:1-1",
            self.ids["举例.md"]+":EXERCISE:3-3", self.ids["留档.md"]+":HISTORY",
            self.ids["原理.md"]+":LESSON"])
        return preview(OLD, dict(kind="COURSE", title="过往的课", description="旧班个人安排和截止时间",
                                 sources=docs, classId=2, graphVersion=15), {"secret": "旧成绩和私有信息"})

    def make(self, pick, manifest=None, prior=None):
        return next_term(self.root, manifest or self.m, prior or self.prior, NEW, 41, "新一期", self.new, pick)

    def test_explicit_allowlist_no_previous_rooms_deadlines_or_ownership(self):
        blank = self.make([])
        self.assertEqual(len(blank["proposal"]["sources"]), 1)
        fresh = self.make([self.ids["举例.md"]])
        request = preflight(fresh, NEW)
        self.assertEqual(fresh["courseId"], 35)
        self.assertEqual(fresh["proposal"]["classId"], 41)
        self.assertEqual(fresh["proposal"]["graphVersion"], 0)
        self.assertFalse(fresh["proposal"]["share"])
        self.assertEqual([s["role"] for s in request["proposal"]["sources"]], ["SYLLABUS","EXAMPLE","EXERCISE"])
        for text in ["未选摘录", "过往的课", "旧要求", "旧成绩", "仅历史", "时间", "2026-12", "不可继承", "旧班", "preferences"]:
            self.assertNotIn(text, dump(fresh))
        self.assertEqual(self.make([self.ids["举例.md"]]), fresh)
        with self.assertRaises(Problem):
            preflight(fresh, OLD)

    def test_rename_copies_and_same_name_replacement(self):
        (self.root / "举例.md").rename(self.root / "移位.md")
        self.write("原理.md", "换成新内容")
        new, index = self.fresh()
        r = audit_sources(self.root, new, self.prior)
        self.assertIn("同内容新文件名", [x["state"] for x in r["sources"]])
        self.assertIn("同名异版", [x["state"] for x in r["sources"]])
        self.assertNotIn("保留未匹配行", dump(r))
        p = self.make([index["移位.md"]], new)
        self.assertTrue(p["localReport"]["reuse"][0]["renamed"])
        self.assertEqual(p["proposal"]["sources"][1]["source"], "移位.md")
        with self.assertRaises(Problem):
            self.make([index["原理.md"]], new)
        self.write("副本.md", (self.root / "移位.md").read_text(encoding="utf8"))
        new, index = self.fresh()
        self.assertIn("多份相同内容", [i["state"] for i in audit_sources(self.root, new, self.prior)["sources"]])
        with self.assertRaises(Problem):
            self.make([index["移位.md"], index["副本.md"]], new)

    def test_tamper_unexpected_and_missing(self):
        broken = deepcopy(self.prior)
        broken["proposal"]["sources"][1]["text"] = "私自替换"
        with self.assertRaises(Problem):
            self.make([self.ids["举例.md"]], prior=broken)
        spoofed = preview(OLD, broken["proposal"])
        with self.assertRaises(Problem):
            self.make([self.ids["举例.md"]], prior=spoofed)
        with self.assertRaises(Problem):
            self.make([], manifest=scan(self.root))
        for name in ("过往大纲.md","留档.md","本期大纲.md"):
            with self.assertRaises(Problem):
                self.make([self.ids[name]])
        self.write("举例.md","这份文件已经变了")
        r=audit_sources(self.root,self.m,self.prior)
        self.assertIn("需重新盘点",[x["state"] for x in r["sources"]])
        with self.assertRaises(Problem):
            self.make([self.ids["举例.md"]])
        (self.root / "举例.md").unlink()
        self.assertIn("未找到可读原件", [x["state"] for x in audit_sources(self.root,self.fresh()[0],self.prior)["sources"]])

    def test_no_automatic_reuse_of_specific_dates_or_grade_information(self):
        for value in ["2024-03-24 前完成","仅限软件工程 03 班","第 5 周截止","成绩单如下","交卷后登记","Due 1/5"]:
            self.write("原理.md", value)
            self.m, self.ids = self.fresh()
            self.prior = self.plan()
            with self.assertRaises(Problem):
                self.make([self.ids["原理.md"]])
            item=next(q for q in audit_sources(self.root,self.m,self.prior)["sources"] if self.ids["原理.md"] in q["verifiedIds"])
            self.assertEqual(item["reusable"],0)

    def test_workload_reserves_minimum_not_dates(self):
        data = load_json(BASE/"章节学时.json")
        for hours in range(36,71):
            report=hours_plan(data,hours)
            self.assertEqual(sum(c["proposed"] for c in report["chapters"]),hours)
            self.assertTrue(all(c["minimum"] <= c["proposed"] for c in report["chapters"]))
            self.assertTrue(all((c["change"] <= 0 if hours <= 48 else c["change"] >= 0) for c in report["chapters"]))
        self.assertEqual([c["proposed"] for c in hours_plan(data,40)["chapters"]],[7,7,7,8,3,8])
        self.assertEqual(hours_plan([dict(chapter="实践",hours=8,minimum=8)],8)["chapters"][0]["proposed"],8)
        for cases,n in [(data,35), (data+data,50), ([dict(data[0],hours=-1)],10),
                        ([dict(data[0],chapter="学生名单")],10), ([dict(data[0],minimum=False)],9)]:
            with self.assertRaises(Problem): hours_plan(cases,n)

    def test_cli_produces_importable_plan_only_in_chosen_destination(self):
        for name,data in [("new",NEW),("old",self.prior),("manifest",self.m)]:
            save(self.base/name,data)
        common = [str(self.root),"--manifest",str(self.base/"manifest"),"--previous",str(self.base/"old")]
        checks = self.base/"audit.json"
        out = self.base/"draft.json"
        self.assertEqual(main(["audit-sources",*common,"-o",str(checks)]),0)
        self.assertEqual(main(["next-term",*common,"--context",str(self.base/"new"),"--class-id","41",
            "--title","合并教学","--syllabus",self.new,"--reuse",self.ids["举例.md"],
            "--units",str(BASE/"章节学时.json"),"--hours","40","-o",str(out)]),0)
        self.assertEqual(len(load_json(checks)["sources"]),4)
        self.assertEqual(load_json(out)["localReport"]["workload"]["totalHours"],40)
        self.assertNotIn("localReport",preflight(load_json(out),NEW))
        self.assertEqual(len(list(self.root.iterdir())),5)


if __name__ == "__main__":
    unittest.main()
