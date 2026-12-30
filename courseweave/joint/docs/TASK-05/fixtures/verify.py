"""Run only on the disposable TASK-05 lab with pre-authenticated HTTP clients."""
from concurrent.futures import ThreadPoolExecutor
from statistics import correlation
import io, time
import openpyxl

def verify(api,db):
    x=db.cursor()
    def get(q,args=()):
        x.execute(q,args)
        return x.fetchall()
    assert get('select database(),@@port') == (('task05_lab',13317),)
    assert db.get_autocommit()
    def call(path='',cid=700,w='t',body=None,expect=200,**args):
        return api(w,'GET' if body is None else 'POST','/video-study'+path,body,
                   params=dict(classId=cid,**args),expect=expect)
    def detail(key='RESOURCE:70001',**kw):
        return call('/detail',asset=key,**kw)
    first=detail()
    assert first['timeline'][0]['viewers']==24 and first['timeline'][0]['rate']==80
    assert first['timeline'][0]['repeated']==90 and first['timeline'][0]['reviewers']==9
    second=detail(cid=701)
    assert second['video']['stats']['expected']==32 and first['video']['stats']['expected']==30
    assert first['timeline']!=second['timeline']
    for attr in ['completion','meanSeconds']:
        assert first['video']['stats'][attr]!=second['video']['stats'][attr]
    print('19 class isolation, timeline and roster OK')
    detail(w='four',studentId=42001,expect=403)
    detail(w='other',expect=403)
    call('/analysis',w='four',examId=21,expect=403)
    call('/export',w='four',type='videos',expect=403)
    call('/analysis',examId=28,expect=403)
    print('20,21 cross student/teacher, exports and wrong exam denied')
    resource=detail(w='four')['video']['mine']
    standalone=detail('VIDEO:70001',w='four')['video']
    assert resource['seconds']>0 and standalone['mine']['seconds']!=resource['seconds']
    assert standalone['asset']['key']=='VIDEO:70001'
    print('22 collision isolated')
    assert not call(w='four')['outstanding']
    assert call()['outstanding']
    before=call(w='four')
    old_records=get("select count(*) from video_learning_log where client_session_id like 'lab-archive-05-%%'")[0][0]
    if not old_records:
        for key,ref in [(70001,None),(-70001,None),(-70001,70001)]:
            x.execute("""insert into video_learning_log(video_id,resource_id,student_id,play_start_second,
            play_end_second,watched_seconds,action_type,event_at,client_session_id,deleted)
            values(%s,%s,700001,0,105,105,'PAUSE',now(),%s,0)""",
            (key,ref,'lab-archive-05-'+str(key)+'-'+str(ref)))
    after=call(w='four')
    assert after['legacyRows']>=3
    assert before['meanSeconds']==after['meanSeconds'] and before['meanCoverage']==after['meanCoverage']
    assert detail()['timeline']==first['timeline']
    print('archive: all three legacy encodings kept outside precise statistics')
    for cid,e,options in [(700,21,{}),(701,28,{}),(700,22,dict(metric='node',nodeId=46)),(700,21,dict(metric='chapter',chapterId=804))]:
        data=call('/analysis',cid=cid,examId=e,**options)
        points=data['points']
        assert len(set(p['person']['id'] for p in points))==len(points)
        assert len(points)+sum(data['excluded'].values())==data['total']
        if not options:
            grades=dict(get('select student_id,score*100/total_score from grade_item where task_id=%s',(e,)))
            assert all(abs(float(grades[p['person']['id']])-p['score'])<0.01 for p in points)
        r=correlation([p['x'] for p in points],[p['score'] for p in points])
        assert abs(r-data['stats']['pearson'])<1e-9
        print('23',cid,e,options,len(points),round(r,8),data['excluded'])
    assert get("select status from learning_task where id=21")==(('GRADED',),)
    try:
        x.execute("update learning_task set status='PUBLISHED' where id=21")
        assert all(e['id']!=21 for e in call(w='four')['exams'])
        call('/analysis',w='four',examId=21,expect=403)
        call('/analysis',examId=21,expect=403)
    finally:
        x.execute("update learning_task set status='GRADED' where id=21")
    print('25 graded but unpublished exam blocked')
    asset=first['video']['asset']
    assert asset['markers']
    old=get("select file_url,file_size,duration_seconds from course_resource where id=70001")[0]
    replacement=get("select file_url,file_size,duration_seconds from course_resource where id=70002")[0]
    assert old[2]==105 and replacement[2]==60 and old[0]!=replacement[0]
    replace_file="update course_resource set file_url=%s,file_size=%s,duration_seconds=%s where id=70001"
    try:
        x.execute(replace_file,replacement)
        assert x.rowcount==1
        new=detail()['video']
        assert new['asset']['revision']!=asset['revision'] and not new['asset']['markers']
        assert new['stats']['started']==0 and new['asset']['duration']==60
        call('/sessions',w='four',body=dict(asset=asset['key'],revision=asset['revision']),expect=409)
    finally:
        x.execute(replace_file,old)
    assert detail()['video']==first['video']
    print('26 revision isolates sessions, markers and history')
    open_body=dict(asset='VIDEO:70001',revision=standalone['asset']['revision'])
    call('/sessions',w='four',body=dict(**open_body,studentId=42001),expect=403)
    t=call('/sessions',w='four',body=open_body)
    start=t['serverTime']
    def event(i):
        return dict(session=t['session'],eventKey=str(i),began=start+i*350,ended=start+(i+1)*350,
                    fromMs=i*350,toMs=(i+1)*350,speed=1,positionMs=(i+1)*350,close=False)
    time.sleep(.75)
    call('/events',w='s',body=event(0),expect=403)
    call('/events',w='four',body=dict(event(0),toMs=90000),expect=400)
    with ThreadPoolExecutor(max_workers=4) as pool:
        receipts=list(pool.map(lambda i:call('/events',w='four',body=event(i)),[0,1,0,0]))
    assert sum(r['duplicate'] for r in receipts)==2
    assert get("select count(*),sum(to_ms-from_ms) from video_span where session_id=%s",(t['session'],))==((2,700),)
    mine=detail('VIDEO:70001',w='four')
    assert abs(mine['video']['mine']['seconds']-t['progress']['seconds']-.7)<.000001
    assert mine['position']==.7 and detail(w='four')['video']['mine']==resource
    print('6,27 adjacent concurrent segments and triple retry OK')
    for kind in ['videos','chapters','students','timeline','analysis']:
        extra={'asset':'RESOURCE:70001'} if kind in ['students','timeline'] else {'examId':21} if kind=='analysis' else {}
        def rows(**p):
            r=api('t','GET','/video-study/export',params=dict(classId=700,type=kind,**extra,**p),raw=True)
            assert r.status_code==200 and r.content[:2]==b'PK'
            return list(openpyxl.load_workbook(io.BytesIO(r.content),read_only=True).active.values)[1:]
        result=rows()
        if kind=='videos':
            lookup={r[0]:r[1:] for r in result}
            for v in call()['videos']:
                stat=v['stats']
                assert lookup[v['asset']['title']][2:8]==tuple(stat[k] for k in ['expected','completed','learning','untouched','completion','average'])
            assert len(rows(keyword='原始录播'))==1
        if kind=='timeline': assert len(result)==len(first['timeline'])
        if kind=='students': assert len(result)==30
        if kind=='analysis': assert len(result)==29
        print('export',kind,len(result))

if __name__=='__main__':
    import os,pymysql,requests
    db=pymysql.connect(host='127.0.0.1',port=13317,user=os.environ['LAB_USER'],
        password=os.environ['LAB_PASSWORD'],database='task05_lab',autocommit=True)
    def api(who,method,path,data=None,params=None,expect=200,raw=False):
        with requests.Session() as client:
            client.trust_env=False
            r=client.request(method,'http://127.0.0.1:18090/api'+path,params=params,json=data,
                headers={'Authorization':'Bearer '+os.environ['LAB_'+who.upper()]},
                allow_redirects=False,timeout=60)
        if raw:return r
        value=r.json()
        assert value['code']==expect,(path,value['code'],expect)
        return value.get('data')
    try:verify(api,db)
    finally:db.close()
