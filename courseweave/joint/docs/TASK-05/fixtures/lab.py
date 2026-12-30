"""Isolated video test fixtures. Only raw intervals. Nothing reads scores or creates derived analytics."""
from pathlib import Path
import uuid,hashlib,random,json,shutil
from datetime import datetime,timezone,timedelta
def epoch(at):return int(at.replace(tzinfo=timezone(timedelta(hours=8))).timestamp()*1000)
def rev(url,size,dur):
    return str(uuid.UUID(bytes=hashlib.md5(f'{url}|{size}|{dur}'.encode()).digest(),version=3))
def populate(db,root=Path('backend/target/task05/uploads')):
    x=db.cursor()
    def get(q,args=()):
        x.execute(q,args)
        return x.fetchall()
    if get("select database(),@@port")!=(('task05_lab',13317),): raise ValueError('isolated copy required')
    if get("select count(*) from grade_item where task_id=57")[0][0]!=2:raise ValueError('expected TASK-04 sample')
    start=datetime(2026,9,1,8)
    rng=random.Random(50127)
    def insert(t,**fields):
        x.execute('insert into '+t+' ('+','.join(fields)+') values ('+','.join(['%s']*len(fields))+')',tuple(fields.values()))
        return x.lastrowid
    topics=[
        ('函数定义与返回值',804,[46,47,48],0),
        ('for 循环与条件判断',802,[30,32],1),
        ('列表创建与切片',803,[37,38],2),
        ('函数的参数传递',804,[46,47],0),
        ('按条件遍历成绩列表',802,[30],1),
        ('列表索引练习',803,[37],2),
        ('函数返回值练习',804,[46],0),
        ('遍历数据与筛选',802,[30],1),
        ('用切片提取子序列',803,[37,38],2),
        ('函数应用复习',804,[46,47],0),
        ('循环结构复习',802,[30],1),
        ('容器基础复习',803,[37],2)]
    target=root/'2026/09';target.mkdir(exist_ok=True,parents=True)
    db.begin()
    try:
        shared=[]
        for cid,n,amount in [(700,12,0),(701,12,0),(702,12,0),(710,21,10000),(711,21,10000),(712,21,100000)]:
            if get("select id from learning_task where class_id=%s and id=%s",(cid,cid*100+1)):continue
            teacher=41002 if cid==702 else 41001
            people=[i[0] for i in get("select student_id from class_student where class_id=%s and deleted=0 and status='ACTIVE' order by student_id",(cid,))]
            spans=[];sessions=[]
            for j in range(n):
                title,chapter,nodes,idx=topics[j%len(topics)]
                if j>=12:title+=' · 随堂复习'
                dur=[105,60,15][idx];rid=cid*100+j+1
                if cid==701:
                    res,url,version=shared[j]
                else:
                    res=rid
                    file=target/(str(uuid.uuid5(uuid.NAMESPACE_URL,'task05-'+str(res)))+'.mp4')
                    if not file.exists():shutil.copyfile(root/f'py{idx}.mp4',file)
                    url='/uploads/2026/09/'+file.name
                    version=rev(url,file.stat().st_size,dur)
                    info=dict(id=res,created_at=start,updated_at=start,deleted=0,class_id=cid,uploader_id=teacher,sort_order=j,
                              duration_seconds=dur,file_url=url,file_name=file.name,file_size=file.stat().st_size,mime_type='video/mp4',knowledge_node_ids_json=json.dumps(nodes))
                    insert('course_resource',**info,resource_title=title,catalog_node_id=chapter,download_enabled=1,preview_status='READY',resource_type='VIDEO')
                    if j==0:insert('course_video',**info,title='函数示例 · 原始录播',chapter_title='第5章 函数与模块')
                    if cid==700:shared.append((res,url,version))
                key='RESOURCE:'+str(res)
                insert('learning_task',id=rid,class_id=cid,catalog_node_id=chapter,creator_id=teacher,task_title=title,task_type='VIDEO',
                       status='PUBLISHED',start_at=start,deadline_at=datetime(2027,2,1),created_at=start,updated_at=start,deleted=0,
                       score_component='',total_score=10,resource_ids_json=json.dumps([res]),knowledge_node_ids_json=json.dumps(nodes),
                       submit_method='ONLINE',allow_late_submit=0,video_threshold=90)
                for index,node in enumerate(nodes[:2]):
                    insert('video_marker',class_id=cid,asset=key,revision=version,node_id=node,from_ms=0 if index==0 else int(dur*500),to_ms=dur*1000 if index or len(nodes)==1 else int(dur*550))
                for k,uid in enumerate(people):
                    if uid==700001 and j==2:continue
                    if not amount and (k==len(people)-1 or rng.random()<.1):continue
                    # Disjoint wall-time slots, generated before and after the independent October exam.
                    t=start+timedelta(days=rng.randrange(1,46),minutes=j*20)
                    length=rng.choice([.15,.35,.5,.65,.83,.93,1,1,1])
                    pieces=[(0,int(dur*length))]
                    if k%4==2 and length>=.65:pieces=[(0,int(dur*.3)),(int(dur*.5),int(dur*length))]
                    if j==0 and length>=.5 and k%3!=1:pieces.append((32,51))
                    elif rng.random()<.24:pieces.append((0,max(1,dur//4)))
                    if not amount and k%3==0:pieces.append((0,min(10,dur)))
                    if amount:
                        count=amount//(n*len(people))+(j*len(people)+k<amount%(n*len(people)))
                        pieces=[(i*5%dur,min(dur,i*5%dur+5)) for i in range(count)]
                    for part,(a,b) in enumerate(pieces):
                        ts=t+timedelta(seconds=part*(10 if amount else 240))
                        if not amount and part==len(pieces)-1 and k%3==0:ts=datetime(2026,12,21+k%7,9)+timedelta(minutes=j*20)
                        at=epoch(ts);speed=1 if amount else rng.choice([1,1,1,1.5,2])
                        sid=str(uuid.uuid5(uuid.NAMESPACE_URL,f'study-{cid}-{uid}-{j}-{0 if amount else part}'))
                        if not amount or part==0:
                            sessions.append((sid,cid,uid,rid,key,version,at,at+int((b-a)*1000/speed),b*1000,1))
                        for p in range(a,b,10):
                            q=min(p+10,b)
                            spans.append((cid,uid,key,version,sid,f'lab-{part}-{p}',p*1000,q*1000,at+int((p-a)*1000/speed),at+int((q-a)*1000/speed),speed))
            for table,cols,rows in [('video_study_session','id,class_id,student_id,task_id,asset,revision,opened_at,last_at,position_ms,closed',sessions),
                                    ('video_span','class_id,student_id,asset,revision,session_id,event_key,from_ms,to_ms,began,ended,speed',spans)]:
                x.executemany('insert into '+table+' ('+cols+') values ('+','.join(['%s']*len(rows[0]))+')',rows)
            print(cid,len(people),len(spans))
        db.commit()
    except Exception:
        db.rollback()
        raise
