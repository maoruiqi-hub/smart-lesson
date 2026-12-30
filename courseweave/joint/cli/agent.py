"""Agent stdio facade. Use the local key store or a legacy foreground session."""
import argparse
import getpass
import json
import os
from pathlib import Path
import socket
import secrets
from contextlib import contextmanager
import stat
import sys

from wenshu_cli.common import Problem, encoded, require
from wenshu_cli.mcp import Bridge, MAX_MESSAGE, tool, NUMBER, string
from wenshu_cli.questions import question_file
from wenshu_cli.transport import Client, preview

# A persistent MCP host can restart at any time. Never put a token in its JSON,
# argv or logs. This private local channel carries only bounded tool requests.
NAMES = ('lesson_agenda', 'prepared_plans', 'preview_quizzes', 'draft_status', 'preview_practice')

def address():
    require(hasattr(os,'getuid') and hasattr(socket,'AF_UNIX'), '会话模式适用于 macOS / Linux')
    folder = Path('/tmp') / ('wenshu-mcp-' + str(os.getuid()))
    folder.mkdir(mode=0o700, exist_ok=True)
    info = folder.lstat()
    require(stat.S_ISDIR(info.st_mode) and info.st_uid == os.getuid() and not info.st_mode & 0o077,
            '请核对临时目录权限')
    return str(folder/'session.sock')

def receive(conn):
    with conn.makefile('rb') as stream:
        line = stream.readline(MAX_MESSAGE+1)
        require(0 < len(line) <= MAX_MESSAGE and line.endswith(b'\n'), '会话消息无效')
        return json.loads(line)

def channel_file():
    return Path(os.environ['LOCALAPPDATA'])/'Wenshu'/'session.json'


@contextmanager
def listening():
    if os.name == 'nt':
        # Per-user loopback capability. This file never contains a course credential.
        import msvcrt
        path=channel_file()
        path.parent.mkdir(parents=True,exist_ok=True)
        with (path.parent/'session.lock').open('a+b') as lock, socket.socket() as server:
            lock.seek(0)
            try:
                msvcrt.locking(lock.fileno(),msvcrt.LK_NBLCK,1)
            except OSError:
                raise Problem('已有会话，请先在原终端按 Ctrl+C 结束') from None
            secret=secrets.token_hex(32)
            server.bind(('127.0.0.1',0))
            server.listen(4)
            server.settimeout(1)
            path.write_text(encoded([server.getsockname()[1],secret]),encoding='utf8')
            try:
                yield server,secret
            finally:
                path.unlink(missing_ok=True)
        return
    endpoint=address()
    with socket.socket(socket.AF_UNIX) as server:
        if os.path.exists(endpoint):
            with socket.socket(socket.AF_UNIX) as probe:
                try:
                    probe.connect(endpoint)
                except ConnectionRefusedError:
                    os.unlink(endpoint)
                else:
                    raise Problem('已有会话，请先在原终端按 Ctrl+C 结束')
        server.bind(endpoint)
        try:
            server.listen(4)
            yield server,None
        finally:
            os.unlink(endpoint)


def dispatch(bridge, name, args):
    require(name in NAMES and isinstance(args,dict), '未开放该操作')
    if name == 'preview_practice':
        required={'classId','nodeId','title','exercise','probe'}
        require(set(args)==required and all(type(args[k]) is int and args[k]>0 for k in ('classId','nodeId'))
                and all(isinstance(args[k],str) and 0<len(args[k].strip())<=n for k,n in
                        [('title',100),('exercise',1200),('probe',300)]),'请核对补练字段')
        ctx=bridge.client.context()
        require(ctx.get('canPreview'),'请教师勾选允许提交预览')
        proposal=dict(kind='TASK',taskType='HOMEWORK',classId=args['classId'],title=args['title'],
                      graphVersion=ctx['graphVersion'],knowledgeNodeIds=[args['nodeId']],
                      description=args['exercise'],probe=args['probe'],aiPolicy='先独立作答，再用工具核对。保留验证过程。')
        return bridge.client.stage([preview(ctx,proposal)])
    require(name not in ('prepared_plans','preview_quizzes') or bridge.pool_id,
            '请教师先在本机指定题源并授权预览')
    return bridge.invoke(name,args)


class Desktop(Bridge):
    def __init__(self):
        super().__init__(None, allow_drafts=True, pool={'requestId':'selected'})
        self.tools = [t for t in self.tools if t['name'] in NAMES]
        for entry in self.tools:
            if entry['name'] == 'preview_quizzes':
                entry['inputSchema']['properties']['requestId'] = {'type':'string','maxLength':100}

        fields=dict(classId=NUMBER,nodeId=NUMBER,title=string(100),exercise=string(1200),probe=string(300))
        self.tools.append(tool('preview_practice','按教师提供的班号和知识点编号生成一份课后补练预览。exercise 写题干，probe 写独立复测要求。禁止学生信息、成绩和答案，不发布。',fields,list(fields),True))

    def invoke(self,name,args):
        from wenshu_cli.credentials import path
        from wenshu_cli.transport import DEFAULT_BASE
        from urllib.parse import urlsplit
        port=urlsplit(os.environ.get("WENSHU_BASE_URL") or DEFAULT_BASE).port
        if os.environ.get('WENSHU_API_KEY') or os.environ.get('WENSHU_TOKEN') or path(port).exists():
            api=Client()
            pool=None
            if name in ('prepared_plans','preview_quizzes'):
                ctx=api.context()
                require(ctx.get('canPreview'),'该密钥仅允许读取课表和图谱')
                root=Path(__file__).resolve().parent
                source=root/'practice.csv'
                if not source.exists():
                    source=root/'示例/课前两问.csv'
                pool=question_file(source,ctx)
            return dispatch(Bridge(api,allow_drafts=bool(pool),pool=pool),name,args)
        try:
            if os.name=='nt':
                port,secret=json.loads(channel_file().read_text(encoding='utf8'))
                family,endpoint,message=socket.AF_INET,('127.0.0.1',port),[secret,name,args]
            else:
                family,endpoint,message=socket.AF_UNIX,address(),[name,args]
            with socket.socket(family) as client:
                client.settimeout(50)
                client.connect(endpoint)
                client.sendall((encoded(message)+'\n').encode())
                data = receive(client)
        except OSError:
            raise Problem('请在教师终端运行 wenshu.py login 配置文枢 API 密钥。') from None
        if 'error' in data:
            raise Problem(data['error'])
        return data['result']

def serve(api, path):
    context = api.context()
    pool = question_file(path, context) if path and context.get('canPreview') else None
    bridge = Bridge(api, allow_drafts=bool(pool and context.get('canPreview')), pool=pool)
    with listening() as (server, secret):
        mode = '可预览组卷与补练' if pool else '可预览补练' if context.get('canPreview') else '只读'
        print('已连接',context.get('courseName'),len(context['classes']),'个班',mode,
              '· 保留本终端，按 Ctrl+C 断开。',flush=True)
        while True:
            try:
                conn,_ = server.accept()
            except socket.timeout:
                continue
            with conn:
                conn.settimeout(10)
                try:
                    message = receive(conn)
                    if secret:
                        supplied,name,args=message
                        require(isinstance(supplied,str) and secrets.compare_digest(supplied,secret),'会话无效')
                    else:
                        name,args=message
                    reply={'result':dispatch(bridge,name,args)}
                    print(name,'完成',flush=True)
                except Problem as e:
                    reply={'error':str(e)}
                except (TypeError,ValueError,KeyError,OSError,IndexError,AttributeError,OverflowError,RecursionError):
                    reply={'error':'请求有误，请检查参数与教学服务'}
                try:
                    conn.sendall((encoded(reply)+'\n').encode())
                except OSError:
                    pass


if __name__=='__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('mode',choices=['config','stdio','connect'])
    parser.add_argument('--questions',type=Path)
    args=parser.parse_args()
    try:
        if args.mode=='config':
            print(json.dumps({'mcpServers':{'wenshu':{'type':'stdio','command':sys.executable,
                  'args':['-B',str(Path(__file__).resolve()),'stdio']}}},ensure_ascii=False,indent=2))
        elif args.mode=='stdio':
            Desktop().run()
        else:
            serve(Client(token=os.environ.get('WENSHU_TOKEN') or getpass.getpass('粘贴文枢 API 密钥（不回显）并回车：').strip()),args.questions)
    except KeyboardInterrupt:
        print('已断开。可在文枢网页撤销本次授权。')
    except (Problem,OSError) as exc:
        sys.exit(str(exc))
