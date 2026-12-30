"""Portable tests for the exact workflow files, without Dify, a key, or network access."""
import json
import unittest

import yaml
if __package__:
    from . import build
else:
    import build


def run(step, **args):
    scope = {}
    exec(compile(step["data"]["code"], step["data"]["title"], "exec"), scope)
    return scope["main"](**args)


def graph(scene):
    return build.build(scene)["workflow"]["graph"]


def steps(scene):
    return {int(n["id"][-2:]): n for n in graph(scene)["nodes"]}


class WorkflowTests(unittest.TestCase):
    def test_portable_apps(self):
        for scene in build.NAMES:
            with self.subTest(scene=scene):
                doc = build.build(scene)
                self.assertEqual(yaml.safe_load((build.OUT / (scene + ".yml")).read_text(encoding="utf-8")), doc)
                env, = doc["workflow"]["environment_variables"]
                self.assertEqual((env["name"], env["value"], env["value_type"]), ("GEMINI_API_KEY", "", "secret"))
                flow = doc["workflow"]["graph"]
                nodes = {n["id"]: n["data"] for n in flow["nodes"]}
                self.assertEqual(len(nodes), len(flow["nodes"]))
                self.assertEqual(len(nodes), len(flow["edges"]) + 1)
                start, = [k for k, v in nodes.items() if v["type"] == "start"]
                api, = [v for v in nodes.values() if v["type"] == "http-request"]
                self.assertEqual(api["url"], build.URL)
                self.assertEqual(api["params"], "")
                self.assertEqual(api["retry_config"]["max_retries"], 0)
                self.assertTrue(api["ssl_verify"])
                self.assertFalse(api["retry_config"]["retry_enabled"])
                self.assertEqual(api["authorization"]["config"]["api_key"], "{{#env.GEMINI_API_KEY#}}")
                visited = set()

                def walk(n, requested):
                    self.assertNotIn(n, visited)
                    visited.add(n)
                    node = nodes[n]
                    if node["type"] == "http-request":
                        requested += 1
                    edges = [e for e in flow["edges"] if e["source"] == n]
                    if node["type"] in ("end", "answer"):
                        self.assertFalse(edges)
                        self.assertEqual(requested, 0 if "不调用" in node["title"] else 1)
                    elif node["type"] == "if-else":
                        self.assertEqual({e["sourceHandle"] for e in edges}, {"true", "false"})
                    else:
                        self.assertEqual(len(edges), 1)
                    for e in edges:
                        self.assertEqual(e["data"]["targetType"], nodes[e["target"]]["type"])
                        walk(e["target"], requested)

                walk(start, 0)
                self.assertEqual(visited, set(nodes))

    def test_material_gate(self):
        for scene in build.NAMES.keys() - {"chat"}:
            flow = steps(scene)
            args = {"context": "{}"}
            if scene == "exam":
                args["context"] = '{"questions":[]}'
            if scene == "homework":
                args = run(flow[2], context='{"weights":{"R":30,"L":25,"K":30,"I":15},"totalScore":50,"submitText":[]}')
            self.assertEqual(run(flow[3], **args)["ready"], "no")
            self.assertTrue(json.loads(run(flow[5])["result"])["reviewFlags"])

    def test_http_payload(self):
        for scene in build.NAMES:
            arg = 'print("hello")\n\\n中文'
            text = json.dumps({"questions": [{"stem": arg}]}) if scene == "exam" else arg
            req = json.loads(run(steps(scene)[10], context=text)["request"])
            self.assertEqual(req["contents"][0]["parts"][0]["text"], text)
            self.assertEqual("responseJsonSchema" in req["generationConfig"], scene != "chat")
        for status, body in [(429, "{}"), (200, '{"candidates":[{"finishReason":"MAX_TOKENS"}]}')]:
            with self.assertRaises(ValueError):
                run(steps("homework")[12], status=status, body=body)

    def test_exam_prompt_retains_rules_and_drops_only_exact_duplicate(self):
        step = steps("exam")[10]
        schema = build.contract("exam")[3]
        current = dict(schema, properties=dict(schema["properties"], teacherReply={"type": "string"}))
        for spec, duplicate in [(schema, True), (current, True), ({"type": "string"}, False)]:
            suffix = "\n仅输出符合以下结构的 JSON " + json.dumps(spec)
            system = "教师要求" + suffix + "\n材料处理规则"
            payload = json.loads(run(step, context='{"questions":[{"points":[]}]}', system=system)["request"])
            text = payload["systemInstruction"]["parts"][0]["text"]
            self.assertIn("教师要求", text)
            self.assertTrue(text.endswith("\n材料处理规则"))
            self.assertEqual(suffix in text, not duplicate)
            self.assertEqual(payload["generationConfig"]["responseJsonSchema"], build.exam_wire_contract())
            self.assertEqual(payload["generationConfig"]["maxOutputTokens"], 1024)

    def test_exam_uses_json_body_instead_of_sse_attachment(self):
        # In Dify 1.15 Gemini SSE arrives as a .bin file, with an empty body.
        flow = steps("exam")
        api = flow[11]["data"]
        self.assertTrue(api["url"].endswith(":generateContent"))
        self.assertNotIn("event-stream", api["headers"])
        self.assertEqual(api["params"], "")
        with self.assertRaisesRegex(ValueError, "附件"):
            run(flow[12], status=200, body="")

    def test_exam_json_requires_complete_result(self):
        step = steps("exam")[12]
        parts = [{"text": "忽略", "thought": True}, {"text": '{"overallComment":"列表'},
                 {"text": '可变","questions":[{"questionId":3,"comment":"好","analysis":"正确"}],'
                          '"gradingPoints":[{"questionId":3,"name":"特征"}],"notes":[]}'}]
        def reply(reason, parts=parts):
            return json.dumps({"candidates": [{"content": {"parts": parts}, "finishReason": reason}]})
        body = reply("STOP")
        self.assertEqual(json.loads(run(step, body=body, status=200)["raw"])["overallComment"], "列表可变")
        for bad in [reply("MAX_TOKENS"), reply("SAFETY"), reply("STOP", parts[:2]), reply("STOP", []),
                    "data: {}", "[]", '{"error":{}}', '{"candidates":[]}']:
            with self.assertRaises(ValueError):
                run(step, status=200, body=bad)
        with self.assertRaises(ValueError):
            run(step, status=503, body=body)

    def test_exam_links_feedback_and_points_by_id(self):
        flow = steps("exam")
        questions = [{"questionId": n, "analysis": "分析", "comment": "评语"} for n in (11, 12)]
        points = [{"questionId": n, "name": "要点", "maxScore": 5, "score": 5,
                   "evidence": str(n), "reason": "正确", "issue": "无"} for n in (12, 11)]
        notes = [{"questionId": 12, "kind": "improvements", "text": "补充示例"}]
        def parse():
            answer = {"questions": questions, "gradingPoints": points, "notes": notes, "overallComment": "总评"}
            frame = {"candidates": [{"content": {"parts": [{"text": json.dumps(answer)}]}, "finishReason": "STOP"}]}
            return json.loads(run(flow[12], status=200, body=json.dumps(frame))["raw"])
        result = parse()["questions"]
        self.assertEqual([q["gradingPoints"][0]["evidence"] for q in result], ["11", "12"])
        self.assertEqual([q["improvements"] for q in result], [[], ["补充示例"]])
        for item, key, value in [(points[0], "questionId", 17), (questions[0], "questionId", 12),
                                  (notes[0], "kind", "gradingPoints"), (notes[0], "questionId", 0)]:
            old = item[key]
            item[key] = value
            with self.assertRaises(ValueError):
                parse()
            item[key] = old
        payload = json.loads(run(flow[10], context=json.dumps({"questions": questions}))["request"])
        self.assertEqual(payload["generationConfig"]["maxOutputTokens"], build.contract("exam")[2])

    def test_exam_rejects_unquoted_points(self):
        flow = steps("exam")
        q = {"questionId": 8, "stem": "列表可变吗？", "studentAnswer": "列表可变。", "maxScore": 5,
             "points": [{"name": "判断", "maxScore": 5}]}
        prepared = run(flow[3], context=json.dumps({"questions": [q]}))
        point = {"name": "判断", "score": 5, "maxScore": 5, "reason": "正确", "issue": "无", "evidence": "列表可变"}
        row = {"questionId": 8, "gradingPoints": [point], "comment": "正确", "analysis": "理解可变性",
               "missingPoints": [], "reviewFlags": [], "improvements": []}
        def checked():
            raw = json.dumps({"questions": [row], "overallComment": "正确"})
            return json.loads(run(flow[13], raw=raw, context=prepared["context"])["result"])
        self.assertEqual(checked()["questions"][0]["score"], 5)
        point["evidence"] = "不存在的引用"
        with self.assertRaises((ValueError, AssertionError)):
            checked()

    def test_exam_dialogue_keeps_question_numbers_and_private_reply_separate(self):
        flow = steps("exam")
        for index in (10, 12):
            selectors = {v["variable"]: v["value_selector"] for v in flow[index]["data"]["variables"]}
            self.assertEqual(selectors["mode"], [flow[7]["id"], "mode"])
        question = dict(questionId=81, questionNumber=8, stem="列表可变吗？", studentAnswer="列表可变。", maxScore=5,
                        points=[dict(name="判断", maxScore=5)])
        prior = dict(teacherNote="核对第八题", teacherReply="有明确判断", score=5, overallComment="回答正确",
                     questions=[dict(questionId=81, score=5, comment="正确")])
        answer = dict(questions=[dict(questionId=81, comment="正确", analysis="准确判断可变性")],
                      gradingPoints=[dict(questionId=81, name="判断", maxScore=5, score=5,
                                          evidence="列表可变", reason="判断准确", issue="无")],
                      notes=[], overallComment="回答正确", teacherReply="第八题有明确判断，维持给分。")
        for extra in ({}, dict(teacherNote=""), dict(teacherNote="第 8 题是否扣分？", reviewHistory=[prior])):
            with self.subTest(extra=extra):
                data = dict(questions=[question], **extra)
                context = run(flow[3], context=json.dumps(data))["context"]
                mode = run(flow[7], context=context)
                interactive = "teacherNote" in extra
                req = json.loads(run(flow[10], context=context, **mode)["request"])
                sent = json.loads(req["contents"][0]["parts"][0]["text"])
                self.assertEqual(sent["questions"][0]["questionId"], 8 if interactive else 81)
                if "reviewHistory" in sent:
                    self.assertEqual(sent["reviewHistory"][0]["questions"][0]["questionId"], 8)
                self.assertEqual(json.loads(context), data)
                self.assertNotIn("有明确判断", req["systemInstruction"]["parts"][0]["text"])
                config = req["generationConfig"]
                self.assertEqual("teacherReply" in config["responseJsonSchema"]["required"], interactive)
                self.assertEqual("teacherReply" in config["responseJsonSchema"]["properties"], interactive)
                self.assertEqual(config["maxOutputTokens"], build.contract("exam")[2] if interactive else 1024)
                wire_answer = json.loads(json.dumps(answer))
                for row in wire_answer["questions"] + wire_answer["gradingPoints"]:
                    row["questionId"] = sent["questions"][0]["questionId"]
                frame = {"candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(wire_answer)}]}}]}
                parsed = run(flow[12], status=200, body=json.dumps(frame), context=context, **mode)
                result = json.loads(run(flow[13], context=context, **parsed)["result"])
                self.assertEqual(result.get("teacherReply"), answer["teacherReply"] if interactive else None)
                self.assertEqual(result["overallComment"], answer["overallComment"])
                self.assertEqual(result["questions"][0]["questionId"], 81)
                self.assertEqual(result["questions"][0]["score"], 5)
                self.assertNotIn("teacherReply", result["questions"][0])
                self.assertNotIn("teacherNote", result)
                self.assertNotIn("reviewHistory", result)

    def test_exam_maps_display_numbers_without_guessing_database_ids(self):
        flow = steps("exam")
        questions = [dict(questionId=92001, questionNumber=1), dict(questionId=1, questionNumber=8)]
        def parse(numbers):
            answer = dict(questions=[dict(questionId=n, comment="正确", analysis="判断准确") for n in numbers],
                          gradingPoints=[dict(questionId=n, name="判断") for n in numbers],
                          notes=[dict(questionId=numbers[0], kind="improvements", text="举例")],
                          overallComment="正确", teacherReply="按卷面题号复核")
            frame = {"candidates":[{"finishReason":"STOP", "content":{"parts":[{"text":json.dumps(answer)}]}}]}
            parsed = run(flow[12], status=200, body=json.dumps(frame), mode="interactive",
                         context=json.dumps(dict(questions=questions)))
            return json.loads(parsed["raw"])["questions"]
        rows = parse([8, 1])
        self.assertEqual([row["questionId"] for row in rows], [1, 92001])
        self.assertEqual(rows[0]["improvements"], ["举例"])
        for ids in ([1], [1, 2], [1, 92001], [1, 1]):
            with self.subTest(ids=ids), self.assertRaises(ValueError):
                parse(ids)
        with self.assertRaises(ValueError):
            run(flow[10], context=json.dumps(dict(questions=[questions[0], dict(questionId=82, questionNumber=1)])),
                mode="interactive")

    def test_exam_dialogue_rejects_invalid_reply_and_uses_larger_multi_question_budget(self):
        flow = steps("exam")
        answer = dict(questions=[dict(questionId=3, comment="正确", analysis="判断准确")],
                      gradingPoints=[dict(questionId=3, name="判断")], notes=[], overallComment="回答正确")
        for extra in ({}, dict(teacherReply=" "), dict(teacherReply=123), dict(teacherReply="字" * 801)):
            text = json.dumps(dict(answer, **extra))
            reply = {"candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": text}]}}]}
            with self.subTest(extra=extra), self.assertRaisesRegex(ValueError, "教师回复"):
                run(flow[12], body=json.dumps(reply), status=200, mode="interactive")
        for n in (5, 40):
            context = json.dumps(dict(questions=[dict(questionId=i+1) for i in range(n)], teacherNote=""))
            req = json.loads(run(flow[10], context=context, mode="interactive")["request"])
            self.assertGreater(req["generationConfig"]["maxOutputTokens"], build.contract("exam")[2])
            self.assertLessEqual(req["generationConfig"]["maxOutputTokens"], 8192)

    def test_feedback(self):
        flow = steps("homework")
        text = "使用列表推导式统计正数"
        args = run(flow[2], context=json.dumps({
            "totalScore": 50, "weights": {"R": 30, "L": 25, "K": 30, "I": 15},
            "submitText": [{"location": "Word 第1段", "text": text}], "knowledgePoints": [],
        }))
        ready = run(flow[3], **args)
        self.assertEqual(ready["ready"], "yes")
        result = {"dimensions": [
            {"dimensionCode": c, "score": score, "evidence": text, "reason": "目标清楚"}
            for c, score in zip("RLKI", [90, 80, 85, 70])],
            "knowledgePoints": [], "overallComment": "建议补充边界样例"}
        body = {"candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(result)}]}}]}
        raw = run(flow[12], body=json.dumps(body), status=200)
        checked = run(flow[13], context=ready["context"], **raw)
        self.assertEqual(json.loads(run(flow[14], context=ready["context"], **checked)["result"])["suggestedScore"], 41.5)
        result["dimensions"][0]["evidence"] = "伪造引用"
        with self.assertRaises((AssertionError, ValueError)):
            run(flow[13], context=ready["context"], raw=json.dumps(result))

    def test_homework_interactive_and_batch_contracts(self):
        flow = steps("homework")
        self.assertEqual(flow[10]["data"]["variables"][-1]["value_selector"], [flow[7]["id"], "mode"])
        record = dict(teacherNote="看边界条件", teacherReply="缺少空列表示例", score=40, overallComment="补齐边界")
        for extra in ({}, dict(teacherNote=""), dict(teacherNote="请复核逻辑结构", reviewHistory=[record])):
            with self.subTest(extra=extra):
                data = dict(totalScore=50, weights=dict(R=30, L=25, K=30, I=15), knowledgePoints=[],
                            submitText=[dict(location="正文", text="列表推导式筛选正数")], **extra)
                prepared = run(flow[3], **run(flow[2], context=json.dumps(data)))
                context = prepared["context"]
                interactive = "teacherNote" in data
                mode = run(flow[7], context=context)
                self.assertEqual(mode["mode"], "interactive" if interactive else "standard")
                req = json.loads(run(flow[10], context=context, system="按任务标准评分", **mode)["request"])
                system = req["systemInstruction"]["parts"][0]["text"]
                self.assertIn("按任务标准评分", system)
                self.assertNotIn("请复核逻辑结构", system)
                self.assertNotIn("缺少空列表示例", system)
                self.assertEqual(json.loads(req["contents"][0]["parts"][0]["text"]), json.loads(context))
                schema = req["generationConfig"]["responseJsonSchema"]
                self.assertEqual("teacherReply" in schema["properties"], interactive)
                self.assertEqual("teacherReply" in schema["required"], interactive)
                answer = dict(overallComment="可以再举一例", knowledgePoints=[], suggestedScore=50,
                              dimensions=[dict(dimensionCode=c, score=80, reason="方法恰当", evidence="筛选正数")
                                          for c in "RLKI"])
                if interactive:
                    answer["teacherReply"] = "逻辑清楚，尚无边界示例。"
                checked = run(flow[13], context=context, raw=json.dumps(answer))
                value = json.loads(run(flow[14], context=context, **checked)["result"])
                self.assertEqual(value["suggestedScore"], 40)
                self.assertEqual(value.get("teacherReply"), answer.get("teacherReply"))
                self.assertNotIn("reviewHistory", value)
                self.assertNotIn("teacherNote", value)

    def test_homework_rejects_invalid_dialogue_and_unsubstantiated_evidence(self):
        flow = steps("homework")
        for extra in (dict(teacherNote=None), dict(teacherNote="字" * 1001), dict(reviewHistory=[{}]),
                      dict(teacherNote="复核", reviewHistory=[{}] * 4), dict(teacherNote="", reviewHistory="不合法")):
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                run(flow[7], context=json.dumps(extra))
        context = json.dumps(dict(teacherNote="检查边界条件", reviewHistory=[dict(teacherReply="以往回复")],
                                  knowledgePoints=[dict(knowledgeNodeId=1)], submitText=[dict(text="列表筛选正数")]))
        answer = dict(overallComment="补充示例", dimensions=[
            dict(dimensionCode=c, score=80, reason="方法恰当", evidence="筛选正数") for c in "RLKI"],
            knowledgePoints=[dict(knowledgeNodeId=1, coverageStatus="CORRECT", evidence="筛选正数")])
        for extra in ({}, dict(teacherReply=" "), dict(teacherReply=123), dict(teacherReply="字" * 801)):
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                run(flow[13], context=context, raw=json.dumps(dict(answer, **extra)))
        answer["teacherReply"] = "建议补充示例"
        run(flow[13], context=context, raw=json.dumps(answer))
        for key, evidence in [("dimensions", "边界条件"), ("knowledgePoints", "以往回复")]:
            answer[key][0]["evidence"] = evidence
            with self.subTest(key=key), self.assertRaises(ValueError):
                run(flow[13], context=context, raw=json.dumps(answer))
            answer[key][0]["evidence"] = "筛选正数"


if __name__ == "__main__":
    unittest.main()
