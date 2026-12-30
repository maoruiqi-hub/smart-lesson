"""Compile only the two public synthetic SQL fixtures into grouped JDBC values."""
from extra import extend
import csv
import json
from pathlib import Path
import re

SOURCE = Path(__file__).resolve().parents[1]/'database'

def fixtures():
    groups = []
    for name in ('02-python.sql','03-demo.sql'):
        for line in (SOURCE/name).read_text(encoding='utf8').splitlines():
            if not line.strip():
                continue
            table,columns,raw = re.fullmatch(r"INSERT INTO `(\w+)` \((.+)\) VALUES \((.*)\);",line).groups()
            columns = columns.replace('`','').split(',')
            raw = re.sub(r"\\(\\|n|r|t)",lambda m:{'n':'\n','t':'\t','r':'\r','\\':'\\\\'}[m[1]],raw)
            items = next(csv.reader([raw],delimiter=',',quotechar="'",escapechar='\\',strict=True))
            if len(columns)!=len(items):
                raise ValueError(table)
            if not groups or groups[-1]['table']!=table or groups[-1]['columns']!=columns:
                groups.append(dict(table=table,columns=columns,rows=[]))
            groups[-1]['rows'].append([None if v=='NULL' else v for v in items])
    # A reproducible ungraded example. An empty score_component excludes it from totals.
    at='2026-11-25 08:00:00'
    def append(table,**fields):
        group=next(item for item in groups if item['table']==table)
        values=dict(created_at=at,updated_at=at,deleted='0',**fields)
        if not values.keys()<=set(group['columns']):
            raise ValueError(table)
        group['rows'].append([values.get(c) for c in group['columns']])
    append('learning_task',id='71022',class_id='700',creator_id='41001',start_at=at,
           deadline_at='2026-11-27 08:00:00',allow_late_submit='0',knowledge_node_ids_json='[2]',
           resource_ids_json='[]',score_component='',status='PUBLISHED',submit_method='TEXT',
           task_title='边界测试 · 列表正数求和',task_type='HOMEWORK',total_score='10',
           description='写一个 Python 函数计算列表内全部正数之和，说明空列表及含零、负数时的结果。')
    append('task_submission',id='901',task_id='71022',student_id='700001',status='SUBMITTED',
           submit_at='2026-11-25 09:00:00',submit_text='正数求和函数如下。\ndef positive_sum(nums):\n    return sum(x for x in nums if x > 0)\n我测试了空列表，结果是 0。输入 [-2, 0, 3, 5] 时返回 8，负数和零不会计入。')
    append('task_submission',id='902',task_id='71022',student_id='700003',status='SUBMITTED',
           submit_at='2026-11-25 09:10:00',submit_text='我用 sum(nums) 加起列表所有元素。输入 [1, 2] 时结果是 3。')
    extend(groups,at)
    return dict(accounts=json.loads((SOURCE/'accounts.json').read_text(encoding='utf8')),tables=groups)

if __name__=='__main__':
    import sys
    Path(sys.argv[1]).write_text(json.dumps(fixtures(),ensure_ascii=False),encoding='utf8')
