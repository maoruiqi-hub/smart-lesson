"""Offline tests for the exact code strings used by the Dify nodes."""
import json
import unittest

if __package__:
    from . import guards
else:
    import guards


def run(scene, context, raw):
    scope = {}
    exec(compile(guards.source(scene), scene, "exec"), scope)
    if not isinstance(context, str):
        context = json.dumps(context, ensure_ascii=False)
    if not isinstance(raw, str):
        raw = json.dumps(raw, ensure_ascii=False)
    response = scope["main"](context, raw)
    assert list(response) == ["result"]
    return json.loads(response["result"])


class WorkflowGuardTests(unittest.TestCase):
    def setUp(self):
        self.graph = {
            "nodes": [
                dict(code="A", name="函数", description="", level=0, difficulty="基础"),
                dict(code="B", name="参数", description="", parentCode="A", level=1, difficulty="进阶"),
            ],
            "edges": [dict(sourceCode="B", targetCode="A", relationType="RELATED", weight=100)],
        }
        self.syllabus = {"nodes": [
            dict(code="1", title="第一章", parentCode=None, nodeType="章", knowledgePoints=[]),
            dict(code="1.1", title="输入", parentCode="1", nodeType="节", knowledgePoints=["input"]),
            dict(code="2", title="第二章", parentCode=None, nodeType="章", knowledgePoints=[]),
        ]}
        self.rules = {
            "totalScore": 20,
            "difficultyRatios": {"easy": 0.5, "hard": 0.5},
            "questionTypeCounts": {"short": 1, "single": 1},
            "knowledgeNodeIds": [4, 7],
            "candidateQuestions": [
                dict(questionId=16, type="SHORT", difficulty="Hard", knowledgeNodeIds=[4]),
                dict(questionId=28, type="single", difficulty="easy", knowledgeNodeIds=[7]),
            ],
        }
        self.paper = dict(paperTitle="测试卷", durationMinutes=60, questions=[
            dict(questionId=16, questionScore=13.35), dict(questionId=28, questionScore=6.65),
        ])
        self.data = dict(knowledgePoints=[dict(name="变量")], resources=[dict(resourceId=45)], tasks=[])
        self.advice = dict(summary="继续学习", priority="复习", actions=["做练习"], weakPoints=["变量"],
                           resources=[dict(resourceId=45, reason="复习变量")], tasks=[])

    def test_plain_text_graph_and_fenced_model_output(self):
        fence = chr(96) * 3
        raw = fence + "JSON\n" + json.dumps(self.graph) + "\n" + fence
        self.assertEqual(self.graph, run("graph", "课程主题：Python\n【课程目录】", raw))

    def test_graph_reverse_related_allowed_but_containment_cycle_rejected(self):
        self.graph["edges"][0]["relationType"] = "PREREQUISITE"
        with self.assertRaises(ValueError):
            run("graph", "Python", self.graph)

    def test_draft_constraints(self):
        for bad in (dict(parentCode="missing"), dict(id=99), dict(level=False), dict(name="<img>"),
                    dict(name="参数"), dict(description=3), dict(level=1)):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                node = dict(self.graph["nodes"][0], **bad)
                run("graph", "Python", dict(nodes=[node, self.graph["nodes"][1]], edges=[]))
        for bad in (dict(sourceCode="X"), dict(weight=101), dict(relationType="NEXT"), dict(targetCode="B")):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                edge = dict(self.graph["edges"][0], **bad)
                run("graph", "Python", dict(self.graph, edges=[edge]))

    def test_catalog_numbering_and_points(self):
        self.assertEqual(self.syllabus, run("catalog", "课程大纲\n第一章\n第二章", self.syllabus))
        for bad in (dict(code="1.2"), dict(knowledgePoints=["x", " x "]), dict(parentCode="2"),
                    dict(knowledgePoints=list("123456")), dict(nodeType="章")):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                nodes = self.syllabus["nodes"].copy()
                nodes[1] = dict(nodes[1], **bad)
                run("catalog", "课程大纲", dict(nodes=nodes))

    def test_paper_without_optional_quotas(self):
        self.assertEqual(self.paper, run("paper", self.rules, self.paper))
        self.assertEqual(self.paper, run("paper", dict(candidateQuestions=self.rules["candidateQuestions"]),
                                         self.paper))

    def test_paper_quotas_and_tags(self):
        for bad in (dict(totalScore=21), dict(difficultyRatios={"hard": 1}), dict(knowledgeNodeIds=[99]),
                    dict(questionTypeCounts={"single": 2})):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                run("paper", dict(self.rules, **bad), self.paper)

    def test_untrusted_model_ids_and_score_precision(self):
        rules = dict(candidateQuestions=self.rules["candidateQuestions"])
        for bad in (dict(questionId=999), dict(questionId=28), dict(questionId=True), dict(questionScore=0),
                    dict(questionScore=13.354), dict(questionScore=1001), dict(questionScore="13.35")):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                rows = self.paper["questions"].copy()
                rows[0] = dict(rows[0], **bad)
                run("paper", rules, dict(self.paper, questions=rows))

    def test_recommendation_must_use_exact_input_names_and_ids(self):
        self.assertEqual(self.advice, run("recommendation", self.data, self.advice))
        resource = self.advice["resources"][0]
        for bad in (dict(weakPoints=["虚构"]), dict(resources=[dict(resource, url="link")]),
                    dict(resources=[resource, resource]), dict(tasks=[dict(taskId=45, reason="复习")]),
                    dict(knowledgeNodeIds=[]), dict(actions=["", "任务"])):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                run("recommendation", self.data, dict(self.advice, **bad))

    def test_strict_json_and_safe_errors(self):
        for scene in ("catalog", "graph", "paper", "recommendation"):
            self.assertIn("JSON", guards.instruction(scene))
            for raw in ("secret", "null", "[]", '{"secret":NaN}', '{"secret":1,"secret":2}', '{}{}'):
                with self.subTest(scene=scene, raw=raw), self.assertRaises(ValueError) as exc:
                    run(scene, "{}", raw)
                self.assertNotIn("secret", str(exc.exception))
        valid = json.dumps(self.graph)
        for raw in ('{"extra":NaN,' + valid[1:], '{"nodes":[],' + valid[1:], valid + "{}"):
            with self.assertRaises(ValueError):
                run("graph", "Python", raw)


if __name__ == "__main__":
    unittest.main()
