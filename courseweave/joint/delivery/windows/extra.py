"""Reviewed classroom examples. Never export operational database rows or assistant history."""
import json
from pathlib import Path


def extend(groups,stamp):
    def add(table,**fields):
        group=next(g for g in groups if g['table']==table)
        row={'created_at':stamp,'updated_at':stamp,'deleted':'0',**fields}
        if not fields.keys()<=set(group['columns']):
            raise ValueError(table)
        group['rows'].append([str(row[k]) if k in row else None for k in group['columns']])

    topics=[
        ('复合键','把门店和订单号共同作为连接键，避免跨门店错配。'),
        ('左连接','保留左表未匹配的行，每一对匹配记录产生一行。'),
        ('一对多匹配','一笔订单若对应两笔合法退款，连接后将得到两行。'),
        ('结果核验','分别核对门店是否错配、无退款订单是否保留，行数相同并不足以证明结果正确。')]
    for i,(name,description) in enumerate(topics,1):
        add('knowledge_node',id=131+i,catalog_node_id=808,formal_course_id=700,description=description,
            difficulty='基础',level=1,node_code='PY-M-'+str(i),node_name=name,source_type='AI',status='CONFIRMED')
    for i,source in enumerate([132,133]):
        add('knowledge_edge',id=268+i,source_node_id=source,target_node_id=135,
            relation_type='PREREQUISITE',source_type='MANUAL',weight='1.00')
    problem,*warmup=json.loads(Path(__file__).with_name('lessons.json').read_text(encoding='utf8'))
    add('question',id=313,analysis=problem['analysis'],answer_json=problem['answerJson'],course_id=700,
        created_by=41001,difficulty='MEDIUM',options_json='[]',question_type='SHORT',
        score=10,status='PUBLISHED',stem=problem['stem'])
    for n in problem['knowledgeNodeIds']:
        add('question_knowledge',id=368+n-133,node_id=n,question_id=313,relevance='1.00')
    for pid,title,questions,minutes,notes in [
        (9,'订单与退款 · 独立练习',[problem],12,'先独立推演，再对照运行结果。交换两表顺序，解释结果是否改变。'),
        (11,'Python 基础 · 课前两问',warmup,15,'先预测运行结果，再解释筛选条件。')]:
        add('exam_paper',id=pid,course_id=700,created_by=41001,duration_minutes=minutes,
            generate_type='MANUAL',paper_title=title,total_score=10,paper_status='READY',paper_revision=1,instructions=notes)
        for i,q in enumerate(questions,1):
            add('exam_paper_question',id=pid*10+i,paper_id=pid,question_id=q['id'],question_score=10//len(questions),
                sort_order=i,knowledge_node_ids_json=json.dumps(q['knowledgeNodeIds']),question_snapshot_json=json.dumps(q,ensure_ascii=False))

    groups.append(dict(table='teaching_record',columns='id created_at deleted updated_at teacher_id course_id kind record_key payload'.split(),rows=[]))
    for i,(room,node,title,note) in enumerate([
        (700,132,'多表合并与连接键','对照订单表和退款表，观察同一订单号在不同门店的匹配结果。'),
        (701,133,'用订单数据理解左连接','先检查右表键是否唯一，再合并。说明未匹配订单为什么保留。'),
        (700,46,'封装可复用的核验函数','分组改写检查逻辑，比较返回值与直接打印的差异。'),
        (701,135,'左连接 · 课后复测','比较两种计数方式的差异，换一组订单独立作答。')],1):
        date='@lesson'+str(i)+'@'
        lesson=dict(classId=room,title=title,start=date+'T10:00',end=date+'T11:30',nodeId=node,resourceId=None,note=note,revision=1)
        add('teaching_record',id=i,teacher_id=41001,course_id=700,kind='LESSON',record_key='python-lesson-'+str(i),
            payload=json.dumps(lesson,ensure_ascii=False))
