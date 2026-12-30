"""Run after 01/02 against a backed-up, offline MySQL 8 clone. Requires PyMySQL."""
import argparse
import getpass
import json
import pymysql

CODE = 'PYTHON-DA-001'
NAME = 'Python编程与数据分析基础'
DEFAULTS = ["Python概述与开发环境","变量与基础数据类型","运算符与控制结构","Python容器","函数与模块","文件操作与异常处理","面向对象基础","NumPy数值计算","Pandas数据分析","数据清洗与预处理","数据可视化","综合数据分析实践"]


def migrate(db, approved, graph_classes):
    x = db.cursor()
    db.begin()

    def review(table, identity, reason):
        x.execute("INSERT IGNORE INTO task01_review VALUES(%s,%s,%s)", (table, identity, reason))

    def change(table, identity, cls, old=None, new=None, note='linked'):
        x.execute("INSERT INTO task01_changes VALUES(%s,%s,%s,%s,%s,%s)",
                  (table, identity, cls, old, new, note))

    x.execute("SELECT id,status,deleted+0 FROM course WHERE course_code=%s FOR UPDATE", [CODE])
    course = x.fetchone()
    if course and course[1:] != ('ACTIVE', 0):
        raise ValueError("编码已占用且停用，需人工核对")
    if course:
        cid = course[0]
    else:
        x.execute("""INSERT INTO course(course_code,course_name,status,revision,deleted,created_at,updated_at)
                     VALUES (%s,%s,'ACTIVE',0,0,NOW(),NOW())""", (CODE, NAME))
        cid = x.lastrowid
    # Never reinterpret a formal chapter ID on a second run or process new production records.
    x.execute("SELECT 1 FROM task01_changes WHERE entity='completed' AND row_id=%s", [cid])
    if x.fetchone():
        db.rollback()
        return 'already migrated'
    x.execute("SELECT id,course_info_json,class_type FROM teaching_class WHERE course_id IS NULL ORDER BY id")
    catalogs = {}
    basic = {}
    for cls, raw, cls_type in x.fetchall():
        try:
            info = json.loads(raw or '{}')
            if isinstance(info, str):
                info = json.loads(info)
            if not isinstance(info, dict):
                raise ValueError
        except (ValueError, TypeError):
            review('teaching_class', cls, '旧资料格式需核对')
            continue
        title = str(info.get('courseName') or '').strip().strip('《》')
        code = str(info.get('courseCode') or '').strip()
        matches = (title == NAME and code in ('', CODE)) or (not title and code == CODE)
        if cls_type not in ('COURSE', '', None) or not (matches or cls in approved):
            review('teaching_class', cls, '未确认属于目标课程或属于行政班，保留原值')
            continue
        x.execute("UPDATE teaching_class SET course_id=%s WHERE id=%s", (cid, cls))
        change('teaching_class', cls, cls)
        nodes = info.get('catalogNodes') or []
        if not isinstance(nodes, list):
            review('catalog', cls, '原目录格式异常')
            nodes = []
        catalogs[cls] = nodes
        fields = ('courseDescription','objectives','department','credit','hours','examType',
                  'prerequisite','textbook','coverUrl')
        basic[cls] = {k: info[k] for k in fields if info.get(k) not in (None, '')}
    if not course and basic:
        agreed = {k: v for row in basic.values() for k, v in row.items()
                  if all(k not in other or other[k] == v for other in basic.values())}
        x.execute("UPDATE course SET details_json=%s WHERE id=%s", (json.dumps(agreed), cid))
        for cls, fields in basic.items():
            if set(fields) - set(agreed):
                review('details', cls, '课程资料不一致，保留原 JSON 待维护教师确认')

    x.execute("SELECT id,parent_id,title,code,published+0,sort_order FROM course_chapter WHERE course_id=%s AND deleted=0 ORDER BY id", [cid])
    existing = x.fetchall()
    index = {}
    order = max((row[5] for row in existing), default=-1)

    def remember(key, nid):
        index[key] = None if key in index else nid
    for nid, parent, title, code, pub, _ in existing:
        remember((parent, title, code or '', bool(pub)), nid)

    def insert(parent, title, code, pub):
        nonlocal order
        order += 1
        x.execute("""INSERT INTO course_chapter(course_id,parent_id,title,code,node_type,published,
            sort_order,created_at,updated_at,deleted) VALUES (%s,%s,%s,%s,%s,%s,%s,NOW(),NOW(),0)""",
                  (cid, parent, title, code, '节' if parent else '章', pub, order))
        return x.lastrowid

    mapping = {}
    for cls, nodes in catalogs.items():
        ids = [n.get('id') for n in nodes if isinstance(n, dict)]
        used = set()
        for child in (False, True):
            for n in nodes:
                if not isinstance(n, dict) or type(n.get('id')) is not int or ids.count(n['id']) != 1:
                    review('catalog', cls, '章节标识缺失或重复')
                    continue
                old = n['id']
                pid = n.get('parentId')
                if (pid is not None) != child:
                    continue
                parent = mapping.get((cls, pid)) if type(pid) is int else None
                title = str(n.get('title') or '').strip()
                code = str(n.get('code') or '').strip()
                pub = n.get('published', False)
                if (child and (not parent or parent not in roots) or not title or len(title)>255
                        or len(code)>80 or pub not in (True, False)):
                    review('catalog', cls, '章节字段无效或父章未确认')
                    continue
                key = (parent, title, code, bool(pub))
                if key in index and (not index[key] or index[key] in used):
                    review('catalog', cls, '存在重复目录项，请人工确认')
                    continue
                if key not in index:
                    remember(key, insert(*key))
                new = index[key]
                used.add(new)
                mapping[(cls, old)] = new
                x.execute("INSERT INTO task01_chapter_map VALUES(%s,%s,%s)", (cls, old, new))
            if not child:
                roots = used.copy()
    if not index:
        for i, name in enumerate(DEFAULTS, 1):
            insert(None, f'第{i}章 {name}', f'PY-{i}', True)

    # Table/column names are fixed here. All user-provided values are bound parameters.
    for table in ('knowledge_node','question','exam_paper','course_resource','learning_task'):
        graph = table == 'knowledge_node'
        owner = 'course_id' if graph else 'class_id'
        chapter = 'NULL' if table == 'exam_paper' else 'catalog_node_id'
        formal = {'knowledge_node':'formal_course_id','question':'course_id','exam_paper':'course_id'}.get(table)
        where = f' WHERE {formal} IS NULL' if formal else ''
        x.execute(f'SELECT id,{owner},{chapter} FROM {table}'+where)
        for rid, cls, old in x.fetchall():
            if cls not in catalogs or graph and cls not in graph_classes:
                review(table, rid, '未确认课程归属或旧图谱字段语义')
                continue
            new = mapping.get((cls, old))
            if old is not None and not new:
                review(table, rid, '旧章节未匹配，保存原引用并暂时解除错误关联')
            values = {}
            if formal:
                values[formal] = cid
            if old is not None:
                values[chapter] = new
            if values:
                change(table, rid, cls, old, new)
                assignments = ','.join(k+'=%s' for k in values)
                x.execute(f'UPDATE {table} SET {assignments} WHERE id=%s', (*values.values(), rid))
    change('completed', cid, None)
    db.commit()
    return 'migrated'


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    for name in ('host','database','user'):
        parser.add_argument('--'+name, required=True)
    parser.add_argument('--port', type=int, required=True)
    parser.add_argument('--approved', nargs='*', type=int, default=[], help='已人工确认旧课程归属的教学班 ID')
    parser.add_argument('--graph-classes', nargs='*', type=int, default=[], help='确认旧图谱 course_id 确实代表的教学班 ID')
    args = parser.parse_args()
    with pymysql.connect(host=args.host,port=args.port,user=args.user,database=args.database,
                         password=getpass.getpass(),charset='utf8mb4') as db:
        print(migrate(db, set(args.approved), set(args.graph_classes)))
