import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from wenshu_cli.common import Problem, load_json
from wenshu_cli.inventory import scan
from wenshu_cli.main import main
from wenshu_cli.mcp import Bridge
from wenshu_cli.planning import agenda, compare
from wenshu_cli.transport import Client, preview

BASE=Path(__file__).resolve().parents[1]/"示例"
CTX=dict(load_json(BASE/"本机课程.json"),canDraft=True,
         schedule=[dict(date="2026-12-28",time="14:00",chapterId=103,classId=2),
                   dict(date="2026-12-28",time="08:30",chapterId=103,classId=1),
                   dict(date="2026-12-29",time="08:30",chapterId=104,classId=1)],
         materials=[dict(id=7,revision=1,seriesId=7,audience=",1,"),dict(id=8,revision=2,seriesId=7,audience=",2,"),
                    dict(id=12,revision=1,seriesId=12,audience=",11,"),dict(id=9,revision=1,seriesId=9,audience="*")],
         preferences=[dict(classId=1,title="旧课",description="已过期",expiresOn="2026-12-01"),
                      dict(classId=2,title="新课",description="先提问")])

class Planning(unittest.TestCase):
    def test_comparing_same_name_multiple_editions_and_reordered_repeats(self):
        with TemporaryDirectory() as name:
            base=Path(name)
            for n,t in [("a","旧例\n重复\n重复\n保留"),("b","保留\n重复\n新例")]:
                (base/n).mkdir()
                (base/n/"大纲.md").write_text(t,encoding="utf8")
            m=scan(base)
            a,b=[r["id"] for r in m["files"]]
            d=compare(base,m,a,b)
            self.assertEqual([r["excerpt"] for r in d["previousOnly"]],["旧例","重复"])
            self.assertEqual(d["currentOnly"][0]["excerpt"],"新例")
            self.assertEqual(d["changedPosition"],[dict(before=4,after=1)])
            self.assertEqual(d["common"],2)
            path=base/"非原件.json"
            path.write_text(json.dumps(m))
            out=base.with_suffix(".result")
            try:
                self.assertEqual(0,main(["course",str(base),"--manifest",str(path),"--context",str(BASE/"本机课程.json"),
                                         "--class-id","1","--title","本期","--pick",a+":SYLLABUS","--pick",b+":SYLLABUS","-o",str(out)]))
                self.assertEqual(len(load_json(out)["localReport"]["syllabusChoices"]),2)
            finally:
                out.unlink(missing_ok=True)

    def test_time_window_class_ids_and_versions(self):
        r=agenda(CTX,"2026-12-28",1)
        self.assertEqual([x["classId"] for x in r["lessons"]],[1,2])
        self.assertEqual([[n["id"] for n in x["classMaterials"]] for x in r["lessons"]],[[7,9],[8,9]])
        self.assertEqual(r["lessons"][0]["preferences"],[])
        self.assertEqual(r["lessons"][1]["preferences"],[dict(title="新课",description="先提问")])
        self.assertEqual(len(agenda(CTX,"2026-12-28",7,2)["lessons"]),1)
        for args in [("2026-12-28",61,None),("2026-12-28",1,11),("2026-12-28",True,1)]:
            with self.assertRaises(Problem):
                agenda(CTX,*args)

    def test_mcp_same_schedule_without_material_text(self):
        c=Client(token="cw_"+"n"*43)
        with patch.object(c,"context",return_value=CTX):
            self.assertEqual(agenda(CTX,"2026-12-28",2),Bridge(c).invoke("lesson_agenda",{"start":"2026-12-28","days":2}))

    def test_receipt_link_bound_to_browser_loopback_only(self):
        c=Client("http://127.0.0.1:18121","cw_"+"t"*43)
        p=preview(CTX,dict(kind="TASK",title="课堂练习",classId=2,graphVersion=2,taskType="READING",knowledgeNodeIds=[2]))
        response=dict(id=5,state="PENDING",revision=1)
        for port,url in [("15221","http://127.0.0.1:15221/teacher/assistant?courseId=1&classId=2&draftId=5"),
                         ("99999",None),("15221/path",None)]:
            with patch.dict(os.environ,WENSHU_WEB_PORT=port),patch.object(c,"_call",side_effect=[CTX,response,response]):
                self.assertEqual(c.submit(p,True).get("reviewUrl"),url)
