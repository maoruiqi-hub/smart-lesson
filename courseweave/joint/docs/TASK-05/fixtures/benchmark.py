"""Measure the existing TASK-05 isolated lab. Provide a teacher session via LAB_T."""
import os,requests
from pathlib import Path
tmp=Path('backend/target/task05')
tmp.mkdir(exist_ok=True,parents=True)
client=requests.Session()
client.trust_env=False
def go(method,path,params,raw=True):
    return client.request(method,'http://127.0.0.1:18090/api'+path,
        params=params,headers={'Authorization':'Bearer '+os.environ['LAB_T']},
        allow_redirects=False,timeout=60)
import time,statistics,json
out=[]
for cid,n in [(710,30),(711,100),(712,300)]:
 for title,path,args in [
 ('概览','',{}),('完成情况','',dict(asset=f'RESOURCE:{cid*100+1}')),
 ('时间轴和矩阵','/detail',dict(asset=f'RESOURCE:{cid*100+1}',step=10,pageSize=12)),
 ('个人轨迹','/detail',dict(asset=f'RESOURCE:{cid*100+1}',studentId=cid*1000+1)),
 ('关联分析','/analysis',dict(examId={710:39,711:46,712:53}[cid])),
 ('导出统计','/export',dict(type='videos'))]:
  for i in range(4):
   ts=time.perf_counter()
   r=go('GET','/video-study'+path,params=dict(classId=cid,**args),raw=True);dur=(time.perf_counter()-ts)*1000
   if path=='/export':assert r.content[:2]==b'PK'
   else:
    j=r.json()
    assert j['code']==200,(cid,title,j.get('message'))
    if not path:assert j['data']['people']==n
    if path=='/analysis':assert len(j['data']['points'])>=n-3
   if i:out.append([n,title,i,round(dur,2),len(r.content)])
  print(n,title,round(statistics.mean(l[3] for l in out[-3:]),1))
  (tmp/'perf-repeat.json').write_text(json.dumps(out,ensure_ascii=False),encoding='utf8')
