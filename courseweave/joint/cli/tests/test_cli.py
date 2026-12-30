import io
import json
from pathlib import Path
import tempfile
import unittest
import zipfile
from unittest.mock import patch

from wenshu_cli.common import Problem, dump, load_json, save, sha, sensitive
from wenshu_cli.extract import Document, extract
from wenshu_cli.inventory import excerpts, scan, selected
from wenshu_cli.main import main
from wenshu_cli.mcp import Bridge
from wenshu_cli.questions import paper, source_records
from wenshu_cli.transport import Client, preview, preflight, changes

EX = Path(__file__).resolve().parents[1] / "示例"
CTX = load_json(EX / "本机课程.json")


def zipped(data):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w") as z:
        for name, text in data.items():
            z.writestr(name, text)
    return out.getvalue()


class Local(unittest.TestCase):
    def test_pdf_headers_and_aligned_metadata(self):
        doc = Document()
        for i in range(1,4):
            doc.add(f"第{i}页", f"数据分析 / 第{i}课\n本次标题\n【简答】问题{i}？\n答案：分值：A  时间：B\n知识点：4    分值：4  预计分钟：5")
        skipped = []
        result = list(source_records(doc, "pdf", skipped))
        self.assertEqual((len(result), len(skipped)), (3, 3))
        for i, (origin, row) in enumerate(result, 1):
            self.assertEqual(origin, f"第{i}页·行3")
            self.assertEqual(row["answer"], "分值：A  时间：B")
            self.assertEqual((row["points"], row["topics"], row["minutes"]), ("4", "4", "5"))

    def test_question_spanning_two_pages_keeps_its_body(self):
        doc = Document()
        doc.add("第1页", "【简答】为什么")
        doc.add("第2页", "不能直接去重？\n答案：因为有两次合法购买。\n分值：4")
        result = list(source_records(doc, "pdf"))
        self.assertEqual(len(result), 1)
        self.assertEqual(result[0][1]["stem"], "为什么\n不能直接去重？")

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.base = Path(self.tmp.name)
        self.course = self.base / "资料"
        self.course.mkdir()
        self.addCleanup(self.tmp.cleanup)

    def add(self, name, content):
        p = self.course / name
        p.parent.mkdir(exist_ok=True, parents=True)
        p.write_bytes(content if isinstance(content, bytes) else content.encode())
        return p

    def test_inventory_change_and_unchanged_reproducible(self):
        a = self.add("2025/课程大纲.md", "2025 教学范围")
        self.add("2026/课程大纲.md", "必修")
        self.add("别名.md", "必修")
        b = self.add("讲义.txt", "讲义旧")
        c = self.add("实验.md", "实验")
        before = scan(self.course, inspect=True)
        self.assertEqual(1, before["duplicates"])
        self.assertEqual(1, len(before["versionChoices"]))
        self.assertEqual(before, scan(self.course, inspect=True))
        self.assertNotIn(str(self.base), dump(before))
        a.rename(self.course / "旧.md")
        b.write_text("讲义新")
        c.unlink()
        self.add("导学.md", "计划")
        after = scan(self.course, before, True)
        self.assertCountEqual(["moved", "unchanged", "unchanged", "modified", "missing", "added"],
                              [item["change"] for item in after["changes"]])
        with self.assertRaises(Problem):
            selected(self.course, before, sha("讲义.txt")[:12])

    def test_ambiguous_move_never_silently_relinked(self):
        a = self.add("一.md", "目标")
        b = self.add("二.md", "目标")
        prior = scan(self.course)
        a.rename(self.course / "三.md")
        b.rename(self.course / "四.md")
        diff = scan(self.course, prior)["changes"]
        self.assertCountEqual(["ambiguous", "ambiguous", "missing", "missing"], [x["change"] for x in diff])

    def test_hidden_secrets_temp_files_and_links_are_not_listed(self):
        self.add("学生名单/个人.md", "禁止")
        self.add("成绩表.xlsx", b"not readable")
        self.add(".env", "abc")
        self.add("~$临时.docx", "abc")
        self.add("漏网.md", "账单\n电话：13900000000")
        self.add("扫描.pdf", b"")
        self.add("旧版.docx", b"not a zip")
        self.add("安全.md", "公开课")
        (self.course / "链接.md").symlink_to(self.course / "安全.md")
        (self.course / "外链").symlink_to(self.base)
        manifest = scan(self.course, inspect=True)
        self.assertCountEqual(["旧版.docx", "扫描.pdf", "安全.md"], [r["path"] for r in manifest["files"]])
        self.assertNotIn("漏网", dump(manifest))
        self.assertNotIn("个人.md", dump(manifest))
        self.assertEqual(2, sum(f["status"] == "blocked" for f in manifest["files"]))
        self.assertTrue(sensitive("电\u200b话：１３９００００００００"))
        self.assertTrue(sensitive("备注 test@example.invalid"))
        self.assertTrue(sensitive("api_key=pass"))
        self.assertFalse(sensitive("左连接保留行"))

    def test_manifest_edits_cannot_escape_or_include_moved_files(self):
        self.add("a/课件.md", "正文")
        candidate = scan(self.course)
        outside = self.base / "外部.md"
        outside.write_text("正文")
        for path in ("../外部.md", "/外部.md", "a/../../外部.md", "a\\外部.md", "a/.隐藏.md"):
            row = {"id": sha(path)[:12], "path": path, "sha256": sha("正文")}
            with self.assertRaises(Problem):
                selected(self.course, dict(candidate, files=[row]), row["id"])
        old = self.course / "a"
        old.rename(self.base / "moved")
        old.symlink_to(self.base / "moved")
        with self.assertRaises((OSError, Problem)):
            selected(self.course, candidate, candidate["files"][0]["id"])

    def test_save_keeps_source_and_existing_output_intact(self):
        src = self.add("例题.json", "绝不覆盖")
        dest = self.base / "plan.json"
        for path in (src, self.course / "导出.json"):
            with self.assertRaises(Problem):
                save(path, {"a": 1}, self.course)
        save(dest, {"a": 1}, self.course)
        save(dest, {"a": 1}, self.course)
        with self.assertRaises(Problem):
            save(dest, {"a": 2}, self.course)
        self.assertEqual("绝不覆盖", src.read_text())
        self.assertEqual(0, dest.stat().st_mode & 0o077)

    def test_selected_ranges_dedup_by_content_and_physical_position(self):
        for name in ("纪要.md", "备份.md"):
            self.add(name, "封面\n\n本节讲解\n独立作答")
        manifest = scan(self.course)
        ids = [f["id"] for f in manifest["files"]]
        arr, warnings = excerpts(self.course, manifest, [ids[0] + ":LESSON:2-3", ids[1] + ":HISTORY:2-2"])
        self.assertEqual(["第3行", "第4行"], [a["location"] for a in arr])
        self.assertEqual([], warnings)
        self.assertNotIn("封面", dump(arr))
        with self.assertRaises(Problem):
            excerpts(self.course, manifest, [ids[0] + ":LESSON:2-6"])

    def test_notebook_output_ignored_code_is_text_only_and_subtitles_keep_times(self):
        cell = {"cell_type": "code", "source": ["raise RuntimeError()"], "outputs": [{"text": "HIDDEN"}]}
        parsed = extract(".ipynb", json.dumps({"cells": [cell]}).encode())
        self.assertEqual([("单元格1", "raise RuntimeError()")], parsed.lines)
        data = "WEBVTT\n\n00:00:12.540 --> 00:00:17.200\n左连接"
        self.assertEqual([("00:00:12.540", "左连接")], extract(".vtt", data.encode()).lines)

    def test_reject_hidden_office_text_dtd_and_macros(self):
        for xml in ("<body><p><vanish/><t>test</t></p></body>", '<!DOCTYPE a><body><p><t>test</t></p></body>'):
            with self.assertRaises(Problem):
                extract(".docx", zipped({"word/document.xml": "<root>"+xml+"</root>"}))
        with self.assertRaises(Problem):
            extract(".docx", zipped({"word/vbaProject.bin": "not for reading"}))

    def test_pptx_physical_order_hidden_and_notes(self):
        data = {
            "ppt/presentation.xml": '<show xmlns:r="urn:test"><sldId r:id="z"/><sldId r:id="a"/></show>',
            "ppt/_rels/presentation.xml.rels": '<root><Relationship Id="z" Target="slides/slide2.xml"/>'
                    '<Relationship Id="a" Target="slides/slide1.xml"/></root>',
            "ppt/slides/slide1.xml": "<root><p><t>逐行匹配</t></p></root>",
            "ppt/slides/slide2.xml": '<root show="0"><p><t>私密</t></p></root>',
            "ppt/notesSlides/notesSlide1.xml": "<root><p><t>备注内容</t></p></root>",
        }
        result = extract(".pptx", zipped(data))
        self.assertEqual([("幻灯片第2页", "逐行匹配")], result.lines)
        self.assertTrue(result.warnings)

    def test_xlsx_skip_hidden_formula_no_execution(self):
        data = {
            "xl/workbook.xml": '<book xmlns:r="urn:test"><sheet r:id="one"/></book>',
            "xl/_rels/workbook.xml.rels": '<root><Relationship Id="one" Target="/xl/worksheets/sheet1.xml"/></root>',
            "xl/worksheets/sheet1.xml": '<sheet><row r="1" hidden="1"><c r="A1"><v>private</v></c></row>'
                    '<row r="2"><c r="A2"><f>1+1</f><v>2</v></c><c r="C2" t="inlineStr"><is><t>左连接</t></is></c></row></sheet>',
        }
        result = extract(".xlsx", zipped(data))
        self.assertEqual([("表1第2行", "\t\t左连接")], result.lines)
        self.assertEqual(2, len(result.warnings))

    def test_docx_question_with_drawing_needs_manual_review(self):
        text = ["1.【单选】选择左表", "A.名册", "B.提交记录", "答案：A", "知识点：4", "分值：2"]
        xml = "<root><body><drawing/>" + "".join(f"<p><t>{line}</t></p>" for line in text) + "</body></root>"
        self.add("课堂.docx", zipped({"word/document.xml": xml, "word/comments.xml": "<comment>隐藏</comment>"}))
        m = scan(self.course)
        questions, report = paper(self.course, m, [m["files"][0]["id"]], CTX, 10)
        self.assertEqual(["名册", "提交记录"], questions[0]["options"])
        self.assertIn("图片", questions[0]["reviewNote"])
        self.assertNotIn("隐藏", dump(questions))
        self.assertEqual(0, report["selected"])

    def test_csv_conflicts_scope_duplicate_time_and_mismatch(self):
        folder = EX / "课程目录"
        manifest = scan(folder, inspect=True)
        ident = next(f["id"] for f in manifest["files"] if f["format"] == "csv")
        items, info = paper(folder, manifest, [ident, ident], CTX, 20, 3, 10)
        self.assertEqual((9, 3, 10, 15), (len(items), info["selected"], info["points"], info["minutes"]))
        self.assertIn("冲突", items[4]["reviewNote"])
        self.assertIn("冲突", items[5]["reviewNote"])
        self.assertIn("超纲", items[6]["reviewNote"])
        self.assertIn("图片", items[7]["reviewNote"])
        self.assertIn("重复", items[8]["reviewNote"])
        for count, score, limit in ((4, 10, 20), (3, 10, 5), (4, 99, 20)):
            _, failed = paper(folder, manifest, [ident], CTX, limit, count, score)
            self.assertFalse(failed["constraintsMet"])
            self.assertEqual(0, failed["selected"])
        rest, _ = paper(folder, manifest, [ident], CTX, 20, avoid=items)
        self.assertEqual([3], [i for i, q in enumerate(rest) if q["selected"]])

    def test_make_preview_end_to_end_from_cli(self):
        ctx = EX / "本机课程.json"
        out = self.base / "draft.json"
        argv = ["task", "--type", "HOMEWORK", "--title", "预测", "--class-id", "1", "--context", str(ctx),
                "--node", "4", "--node", "4", "-o", str(out)]
        self.assertEqual(0, main(argv))
        before = out.read_bytes()
        self.assertEqual(0, main(argv))
        self.assertEqual(before, out.read_bytes())
        self.assertEqual([4], load_json(out)["proposal"]["knowledgeNodeIds"])
