"""离线执行。默认仅演练。显式清单需按业务行、旧引用、正式编码与所属章节逐项复核。"""
import argparse
import getpass
import json
from graphlib import TopologicalSorter
from pathlib import Path
import pymysql


def reconcile(db, approved, apply=False, quarantine=False):
    x = db.cursor()

    def rows(sql, args=()):
        x.execute(sql, args)
        return x.fetchall()

    def require(ok, reason):
        if not ok:
            raise ValueError(reason)

    def audit(kind, oid, original, new, state):
        x.execute("INSERT INTO knowledge_migration_review(kind,row_id,original_json,result_json,decision)"
                  " VALUES(%s,%s,%s,%s,%s)", (kind, oid, json.dumps(original, default=str),
                                              json.dumps(new), state))

    db.begin()
    try:
        [(course,)] = rows("SELECT id FROM course WHERE course_code='PYTHON-DA-001' AND deleted=0 FOR UPDATE")
        if rows("SELECT 1 FROM knowledge_migration_review WHERE kind='TASK02' AND row_id=%s", (course,)):
            print("Already reconciled")
            db.rollback()
            return
        require(not rows("SELECT 1 FROM course WHERE id<>%s AND deleted=0", (course,)), "请先完成单课程核对")
        chapters = {row[0] for row in rows("SELECT id FROM course_chapter WHERE course_id=%s AND deleted=0", (course,))}
        nodes, codes, parents = {}, {}, {}
        for nid, cid, chapter, code, name, status, parent, level, diff in rows(
                "SELECT id,formal_course_id,catalog_node_id,node_code,node_name,status,parent_id,level,difficulty"
                " FROM knowledge_node WHERE deleted=0 FOR UPDATE"):
            require(cid == course and (chapter in chapters or (chapter is None and status != 'CONFIRMED')),
                    f"请核对知识点课程和章节 {nid}")
            require(name and name.strip() and code and code.strip() and code.upper() not in codes, f"请核对名称编码 {nid}")
            require(status in ('CONFIRMED','DRAFT','DISABLED'), f"请核对状态 {nid}")
            nodes[nid] = (chapter, status, level, diff)
            codes[code.upper()] = nid
            if parent is not None:
                parents[nid] = parent
        edges, prereq = set(), TopologicalSorter()
        for eid, a, b, rel in rows("SELECT id,source_node_id,target_node_id,relation_type FROM knowledge_edge WHERE deleted=0"):
            require(a != b and a in nodes and b in nodes and rel in ('RELATED','PREREQUISITE','CONTAINS'), f"无效关系 {eid}")
            if rel == 'RELATED':
                a, b = sorted([a, b])
            require((a,b,rel) not in edges, f"重复关系 {eid}")
            edges.add((a,b,rel))
            if rel == 'PREREQUISITE':
                prereq.add(b,a)
            if rel == 'CONTAINS':
                require(parents.get(b) == a, f"层级冲突 {eid}")
        list(prereq.static_order())
        for nid, (_, _, level, diff) in nodes.items():
            seen, cursor = set(), nid
            while cursor in parents:
                require(cursor not in seen and parents[cursor] in nodes, f"父节点无效 {nid}")
                seen.add(cursor)
                cursor = parents[cursor]
            if nid in parents and (parents[nid],nid,'CONTAINS') not in edges:
                x.execute("INSERT INTO knowledge_edge(created_at,updated_at,deleted,source_node_id,target_node_id,"
                          "relation_type,source_type,weight) VALUES(NOW(),NOW(),0,%s,%s,'CONTAINS','MIGRATION',1)", (parents[nid],nid))
            norm = {'EASY':'入门','MEDIUM':'基础','HARD':'进阶',None:'基础','':'基础'}.get(diff,diff)
            require(norm in ('入门','基础','进阶','综合'), f"请核对难度 {nid}")
            if norm != diff or level != len(seen)+1:
                audit('knowledge_node',nid,[level,diff],[len(seen)+1,norm],'normalized')
                x.execute("UPDATE knowledge_node SET level=%s,difficulty=%s WHERE id=%s", (len(seen)+1,norm,nid))

        mapping = {(a['kind'],a['rowId'],a['oldId']): a for a in approved}
        require(len(mapping) == len(approved), "清单重复")
        pending = 0

        def resolve(kind, oid, old):
            if type(old) != int:
                return None
            entry = mapping.pop((kind,oid,old),None)
            if not entry:
                return None
            target = codes.get(entry['code'].upper())
            require(target and nodes[target][0] == entry['chapterId'] and nodes[target][1] != 'DRAFT',
                    f"映射需复核 {kind} {oid}")
            return target

        # 保留主记录。先存全量原关联与属性，再统一重建已确认的题目关系，避免交换 ID 时触发唯一键。
        restore, used = [], set()
        qks = rows("SELECT k.id,k.question_id,k.node_id,k.created_at,k.relevance,q.id,q.course_id,c.course_id,q.class_id"
                   " FROM question_knowledge k LEFT JOIN question q ON q.id=k.question_id"
                   " LEFT JOIN teaching_class c ON c.id=q.class_id ORDER BY k.id FOR UPDATE")
        for oid,q,old,dt,rel,exists,cid,legacy,class_id in qks:
            valid = (exists and (cid if cid is not None else legacy) == course
                     and (class_id is None or legacy == course))
            target = resolve('question_knowledge',oid,old) if valid else None
            if not target or (q,target) in used:
                pending += 1
                state = 'duplicate' if target else 'review'
            else:
                used.add((q,target))
                state = 'verified'
                restore.append((oid,q,target,dt,rel))
            audit('question_knowledge',oid,[q,old,dt,rel],target,state)
        if qks:
            x.executemany("DELETE FROM question_knowledge WHERE id=%s", [(r[0],) for r in qks])
            if restore:
                x.executemany("INSERT INTO question_knowledge(id,question_id,node_id,created_at,relevance) VALUES(%s,%s,%s,%s,%s)", restore)
        for kind in ('course_resource','course_video','learning_task'):
            for oid,raw,cid in rows(f"SELECT x.id,x.knowledge_node_ids_json,c.course_id FROM {kind} x"
                                   " LEFT JOIN teaching_class c ON c.id=x.class_id WHERE x.knowledge_node_ids_json IS NOT NULL FOR UPDATE"):
                original = json.loads(raw)
                value = original
                if isinstance(value,str):
                    try:
                        value = json.loads(value)
                    except ValueError:
                        value = None
                if value == []:
                    continue
                selected, review = [], not isinstance(value,list)
                for old in dict.fromkeys(v for v in value if type(v) == int) if isinstance(value,list) else ():
                    target = resolve(kind,oid,old) if cid == course else None
                    if not target:
                        review = True
                    elif target not in selected:
                        selected.append(target)
                review |= isinstance(value,list) and any(type(v) != int for v in value)
                pending += int(review)
                audit(kind,oid,original,selected,'review' if review else 'verified')
                x.execute(f"UPDATE {kind} SET knowledge_node_ids_json=%s WHERE id=%s", (json.dumps(selected),oid))
        require(not mapping, "清单存在找不到的原记录或跨课程项")
        print("pending:",pending,"verified question links:",len(restore))
        if apply:
            require(not pending or quarantine, "仍有待核对记录，提交前须明确同意隔离或补充清单")
            audit('TASK02',course,{},1,'complete')
            db.commit()
        else:
            db.rollback()
    except BaseException:
        db.rollback()
        raise
    finally:
        x.close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--port',type=int,required=True)
    parser.add_argument('--database',required=True)
    parser.add_argument('--user',required=True)
    parser.add_argument('--manifest',type=Path)
    parser.add_argument('--apply',action='store_true')
    parser.add_argument('--quarantine',action='store_true')
    args = parser.parse_args()
    entries = json.loads(args.manifest.read_text(encoding='utf8')) if args.manifest else []
    with pymysql.connect(host='127.0.0.1',port=args.port,user=args.user,password=getpass.getpass(),
                         database=args.database,charset='utf8mb4') as conn:
        reconcile(conn,entries,args.apply,args.quarantine)
