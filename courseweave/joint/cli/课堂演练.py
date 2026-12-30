#!/usr/bin/env python3
"""Run the actual offline CLI pipeline against bundled, synthetic files."""
import argparse
from pathlib import Path
import sys
import tempfile

from wenshu_cli.main import execute, parser
from wenshu_cli.common import Problem, save, load_json, require


def prepare(out):
    base = Path(__file__).resolve().parent / "示例"
    folder = base / "课程目录"
    context = base / "验收班.json"
    data = load_json(context)
    require(not out.is_relative_to(base.resolve()), "演练结果须保存在示例目录以外")
    out.mkdir(mode=0o700, exist_ok=True, parents=True)
    def run(label, *args):
        result = execute(parser().parse_args([str(x) for x in args]))
        save(out / (label + ".json"), result)
        return result

    print(f"文枢 · {data['courseName']}    图谱 V{data['graphVersion']}    合成班级 / 离线")
    scan = run("本机清单", "scan", folder, "--inspect")
    ids = {row["path"]: row["id"] for row in scan["files"]}
    required = ["2024/课程大纲.md", "2026/课程大纲.md", "2026/合并讲义.md",
                "2026/课堂验证.md", "2024/课堂反例.md", "2026/课堂小测.csv"]
    require(all(key in ids for key in required), "演练样例不完整，请检查示例目录")
    material = (folder, "--manifest", out / "本机清单.json")
    where = ("--context", context, "--class-id", "1")
    versions = run("大纲差异", "compare", *material, "--old", ids[required[0]], "--new", ids[required[1]])
    print(f"01   盘点 {len(ids)} 份文件，发现 {len(scan['versionChoices'])} 组同名异版。")
    print("     2024 留档　" + versions["previousOnly"][-1]["excerpt"])
    print("     2026 本期　" + versions["currentOnly"][2]["excerpt"])
    course = run("建课预览", "course", *material, *where, "--title", "多表合并 · 核对本学期范围",
                 "--pick", ids[required[1]]+":SYLLABUS", "--pick", ids[required[2]]+":LESSON",
                 "--pick", ids[required[3]]+":EXERCISE", "--pick", ids[required[0]]+":HISTORY",
                 "--pick", ids[required[4]]+":HISTORY")
    print(f"02   备课保留 {course['localReport']['excerpts']} 个可回查片段。旧大纲和旧反例标为历史。")
    print("     本期大纲　" + course["localReport"]["syllabusChoices"][0])
    paper = run("组卷预览", "paper", *material, *where, "--title", "课堂小测 · 逐行配对与验证",
                "--pick", ids[required[-1]], "--count", "3", "--total", "10", "--minutes", "20")
    report = paper["localReport"]
    require(report["constraintsMet"], "当前题源无法组成目标试卷，请检查候选")
    questions = paper["proposal"]["questions"]
    print(f"03   {report['candidates']} 道候选 → {report['selected']} 道入选，{report['points']:g} 分，预计 {report['minutes']} 分钟。")
    for q in questions:
        if q["selected"]:
            print(f"     {q['points']:g} 分　{q['stem']}")
    conflicts = dict.fromkeys(questions[row["index"]-1]["stem"] for row in report["items"]
                              if "同题答案或选项冲突" in row["issues"])
    for stem in conflicts:
        print("     留给教师　" + stem + "　版本答案或选项冲突")
    run("作业预览", "task", *where, "--type", "HOMEWORK", "--node", "4", "--node", "5",
        "--title", "从三次提交到两笔退款",
        "--description", "甲、乙、丙三人分别提交 1、0、2 次。先逐笔列出左连接结果，再解释两种“三行”答案为什么可能错在不同的地方。",
        "--probe", "换成两家门店各自编号的订单。让学生独立写出正确的匹配键，逐行验算并构造反例。")
    agenda = run("下周备课", "agenda", "--context", context, "--start", "2026-12-28")
    print("04   先核对两班讲义，再决定是否发题。")
    for item in agenda["lessons"][:2]:
        versions = "、".join("V"+str(m["revision"]) for m in item["classMaterials"]) or "待补"
        print(f"     {item['date']}  {item['time']}   {item['className']}   讲义 {versions}")
    print("本轮只写本机预览。没有发送材料、发布任务或调用模型。")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description="使用随附合成样例演练，不读其他文件夹。")
    cli.add_argument("--out", type=Path, help="保存到指定目录。默认用独立临时目录")
    args = cli.parse_args()
    try:
        dest = (args.out or Path(tempfile.mkdtemp(prefix="wenshu-"))).resolve()
        prepare(dest)
        print("结果目录  " + str(dest))
    except Problem as error:
        sys.exit(str(error))
    except (OSError, ValueError, IndexError, KeyError, TypeError):
        sys.exit("请核对示例和输出目录，原文件已保留。")
