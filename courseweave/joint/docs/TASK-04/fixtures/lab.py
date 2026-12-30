"""Repeatable MySQL fixtures only for an isolated copy of TASK-03, never a business schema."""
from datetime import datetime,timedelta
import json,random
def populate(db, groups):
    x=db.cursor()
    def select(q,args=()):
        x.execute(q,args)
        return x.fetchall()
    assert select("select database(),@@port")==(('task04_lab',13317),)
    assert select('select count(*) from exam_publication where task_id in (13,16)')[0][0]==2
    def insert(t,**fields):
        q='insert into `'+t+'` ('+','.join(fields)+') values ('+','.join(['%s']*len(fields))+')'
        x.execute(q,list(fields.values()))
        return x.lastrowid
    def enc(o):return json.dumps(o,ensure_ascii=False,separators=(',',':'))
    def base(at):return dict(created_at=at,updated_at=at,deleted=0)
    def bulk(t,rows):
        if not rows:return
        q='insert into `'+t+'` ('+','.join(rows[0])+') values ('+','.join(['%s']*len(rows[0]))+')'
        x.executemany(q,[tuple(r.values()) for r in rows])
    start=datetime(2026,9,1,8)
    weights=[{'label':'作业','value':30},{'label':'测验','value':20},{'label':'考试','value':50}]
    names='林陈徐孙杨苏郑吴李赵郭叶许周方韩刘冯蒋梁沈温夏马卢秦曹宋于胡'
    given='嘉宁 子扬 书言 天成 佳怡 晓宇 辰安 以诺 明轩 一凡 清越 泽远 之远 文静 可欣 安琪 宇航 清和 知夏 梓涵 明远 雅雯 雨桐 雨泽 子衿 文博 宁远 慧敏 亦涵 云舒'.split()
    db.begin()
    try:
        for cid,n in groups:
            teacher=41002 if cid==702 else 41001
            title={700:'Python 数据分析 01 班',701:'Python 数据分析 02 班',702:'Python 数据分析 01 班',710:'实验统计 30 人班',711:'实验统计 100 人班',712:'实验统计 300 人班'}.get(cid)
            existing=select('select class_name,teacher_id from teaching_class where id=%s',(cid,))
            if existing:
                assert existing[0]==(title,teacher)
                print('already present',cid)
                continue
            rnd=random.Random(cid)
            insert('teaching_class',id=cid,**base(start),class_name=title,class_type='COURSE',course_id=700,
                course_info_json=enc({'gradeWeights':weights}),semester='2026-2027-1',start_date=start.date(),
                end_date=datetime(2027,2,10).date(),status='OPEN',teacher_id=teacher)
            ids=[]
            for j in range(n):
                if cid in (700,701) and j==1:uid=42001
                else:
                    uid=cid*1000+j+1
                    user='lab_four' if cid==700 and not j else f'lab_p{cid}_{j}'
                    name=names[(j+cid)%30]+given[(j+cid//3+j//30)%30]
                    x.execute("""insert into user(id,username,real_name,user_type,status,password_hash,created_at,updated_at,deleted)
                        select %s,%s,%s,user_type,status,password_hash,%s,%s,0 from user where id=42001""",(uid,user,name,start,start))
                    assert x.rowcount==1
                    insert('student_profile',user_id=uid,**base(start),student_no=f'0{cid}{j+1:04}',school='计算机学院',major='计算机科学与技术',grade='2026')
                ids.append(uid)
                insert('class_student',**base(start),class_id=cid,student_id=uid,joined_at=start,status='ACTIVE')
            for k,title2 in enumerate(['变量与表达式作业','控制结构随堂测验','函数与容器练习','Python 程序设计期中考试','数据分析综合测验','文件读写实验报告','数据可视化作业']):
                exam=k in [1,3,4]
                if cid==702 and exam:continue
                at=start+timedelta(days=12*(k+1))
                release=k<5
                maxpts=50 if k in (2,6) else 100
                component='测验' if k in (1,4) else '考试' if exam else '作业'
                paper=None
                if exam:
                    raw=select('select snapshot_json from exam_publication where task_id=%s',(13 if k==1 else 16,))[0][0]
                    paper=json.loads(raw)
                tid=insert('learning_task',**base(at),class_id=cid,creator_id=teacher,task_type='EXAM' if exam else 'HOMEWORK',
                    paper_id=paper['id'] if exam else None,task_title=title2,description='请结合本章知识完成任务。',
                    submit_method='ONLINE' if exam else 'TEXT',start_at=at,deadline_at=at+timedelta(days=2),
                    score_component=component,status='GRADED' if release else 'PUBLISHED',total_score=maxpts,
                    allow_late_submit=0,knowledge_node_ids_json='[]' if exam else '[30,46]',resource_ids_json='[]')
                if exam:insert('exam_publication',task_id=tid,class_id=cid,paper_id=paper['id'],revision=paper['revision'],
                    request_id=f'task04-{cid}-{k}',duration_minutes=paper['durationMinutes'],question_count=len(paper['questions']),
                    snapshot_json=raw,teacher_id=teacher)
                grades=[]
                for j,uid in enumerate(ids):
                    sent=at+timedelta(minutes=20+j%33)
                    outcome='SCORED'
                    if j==n-1 and k in (0,1,3,4,6):
                        if not release:continue
                        outcome='ABSENT' if exam else 'MISSING'
                        sid=None;score=0
                    elif not exam:
                        score=0 if k==0 and j==3 else round(maxpts*(0.54+0.05*(j%7)+rnd.random()*.15),1)
                        pending=k==6 and j%3==0
                        sid=insert('task_submission',**base(sent),student_id=uid,task_id=tid,submit_at=sent,submit_text='我分别用空列表和多项列表验证了处理过程，并比较了两次输出结果。',
                            score=None if pending else score,status='SUBMITTED' if pending else 'GRADED',
                            graded_by=None if pending else teacher,graded_at=None if pending else sent+timedelta(hours=2),
                            teacher_comment=None if pending else ('能说明循环边界，建议再比较负数和空列表的结果。' if j%2 else '处理步骤清楚。建议把重复的判断提取为函数，并说明返回值。'))
                    else:
                        ans=[];obj=sub=0
                        for q in paper['questions']:
                            typ=q['questionType']; full=q['questionScore']; key=json.loads(q['answerJson']);auto=typ!='SHORT'
                            weak=bool(set(q['knowledgeNodeIds'])&{46,47,49,69,94,95,96})
                            chance=(.37 if weak else .74)+(.1 if cid==701 else 0)+.023*(j%7)+.015*k
                            correct=rnd.random()<chance and j!=2
                            if j==0:correct=not weak and q['id']!=308
                            if typ=='FILL':
                                blanks=json.loads(key) if key.startswith('[[') else [[key]]
                                answer=enc([v[0] if correct else 'range' if v[0]!='range' else '' for v in blanks])
                            elif typ=='SHORT':answer='需要先检查有效数据，计算后给出结果并核对样本量。'
                            elif typ=='JUDGE':answer=key if correct else '错' if key=='对' else '对'
                            elif typ=='MULTIPLE':answer=key if correct else key[:1]
                            else:answer=key if correct else ('A' if key!='A' else 'B')
                            points=(full if correct else 0) if auto else (0 if j==2 else round(full*(0.45+0.5*rnd.random())))
                            if auto:obj+=points
                            else:sub+=points
                            ans.append(dict(questionId=q['id'],questionType=typ,answer=answer,score=points,maxScore=full,objective=auto,
                                correct=correct if auto else None,comment=None if auto else '思路正确，可以再补充一个边界条件的实例。',
                                gradingStatus='GRADED',paperRevision=paper['revision'],knowledgeNodeIds=q['knowledgeNodeIds'],knowledgeNodeNames=q['knowledgeNodeNames']))
                        score=obj+sub
                        sid=insert('exam_attempt',task_id=tid,paper_id=paper['id'],student_id=uid,started_at=at,submitted_at=sent,
                            status='GRADED',objective_score=obj,subjective_score=sub,total_score=score,answer_json=enc(ans),save_revision=2)
                    if release:grades.append(dict(class_id=cid,student_id=uid,task_id=tid,source_type='EXAM' if exam else 'HOMEWORK',
                        source_id=sid,total_score=maxpts,score=score,weight=1,graded_at=at+timedelta(days=3),
                        outcome=outcome,published_at=at+timedelta(days=4),audit_version=0))
                bulk('grade_item',grades)
                print(cid,tid,title2,n)
        db.commit()
    except Exception:
        db.rollback()
        raise
