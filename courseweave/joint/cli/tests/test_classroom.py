"""Black-box tests for the teacher's offline demo and generated connector."""
import contextlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
import unittest.mock
from 课堂演练 import prepare
from 生成连接器 import build
from wenshu_cli.common import Problem, load_json


class Classroom(unittest.TestCase):
    def stage(self):
        folder = tempfile.TemporaryDirectory(prefix="wenshu-test-")
        self.addCleanup(folder.cleanup)
        return Path(folder.name)

    def test_offline_preview_is_repeatable(self):
        base = self.stage()
        with contextlib.redirect_stdout(io.StringIO()):
            prepare(base)
            before = {f.name: f.read_bytes() for f in base.iterdir()}
            prepare(base)
        self.assertEqual(before, {f.name: f.read_bytes() for f in base.iterdir()})
        self.assertEqual(len(before), 6)
        paper = load_json(base/"组卷预览.json")
        rows = paper["proposal"]["questions"]
        chosen = [row for row in rows if row["selected"]]
        self.assertEqual((len(rows), len(chosen), sum(row["points"] for row in chosen)), (9, 3, 10))
        self.assertTrue(all(not row["selected"] for row in rows[4:]))
        self.assertTrue(all(row["knowledgeNodeIds"] for row in chosen))
        self.assertEqual([item["classMaterials"][0]["revision"]
                          for item in load_json(base/"下周备课.json")["lessons"][:2]], [1, 2])

    def test_generated_connector_defaults_to_read_only_and_never_copies_the_code(self):
        root = self.stage() / "中文 test"
        fake = "cw_" + "a"*43
        with unittest.mock.patch.dict(os.environ, {"WENSHU_TOKEN":fake}):
            config = build(root)
            with self.assertRaises(Problem):
                build(root)
        files = [f for f in root.rglob("*") if f.is_file()]
        self.assertFalse(any(fake.encode() in f.read_bytes() for f in files))
        meta = load_json(root/"connector-meta.json")
        self.assertEqual(meta["auth_mode"], "token")
        server = load_json(config)["mcpServers"][meta["source"]]
        self.assertEqual(server["env"]["WENSHU_TOKEN"], "${WENSHU_TOKEN}")
        requests = [
            {"id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},
                                                      "clientInfo":{"name":"tests","version":"1"}}},
            {"method":"notifications/initialized"},
            {"id":2,"method":"tools/list","params":{}},
            {"id":3,"method":"tools/call","params":{"name":"propose_memo","arguments":{}}},
        ]
        data = "".join(json.dumps(dict(jsonrpc="2.0", **entry))+"\n" for entry in requests)
        p = subprocess.run([server["command"], *server["args"]], cwd=root, text=True,
                           env={**os.environ, **server["env"], "WENSHU_TOKEN":fake},
                           input=data, capture_output=True, check=True, timeout=10)
        replies = [json.loads(line) for line in p.stdout.splitlines()]
        self.assertEqual(len(replies), 3)
        self.assertEqual({t["name"] for t in replies[1]["result"]["tools"]},
                         {"course_context", "lesson_agenda", "draft_status"})
        self.assertEqual(replies[2]["error"]["code"], -32602)
        self.assertNotIn(fake, p.stdout + p.stderr)

    def test_previews_explicitly_allow_listed_and_not_copied(self):
        root = self.stage()
        with contextlib.redirect_stdout(io.StringIO()):
            prepare(root)
        with self.assertRaises(Problem):
            build(root/"reject", drafts=True, plans=[root/"本机清单.json"])
        plan = root/"组卷预览.json"
        cfg = build(root/"teacher", drafts=True, plans=[plan])
        server = next(iter(load_json(cfg)["mcpServers"].values()))
        self.assertEqual(server["args"][-3:], ["--plan",str(plan.resolve()),"--allow-drafts"])
        self.assertFalse((root/"teacher"/plan.name).exists())
