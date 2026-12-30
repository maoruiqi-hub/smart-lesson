"""Teacher demo launcher. Keep all persistent state separate from the supplied fixtures."""
from contextlib import ExitStack
from datetime import date, timedelta
from urllib.parse import urlsplit
import os
from pathlib import Path
import secrets
import shutil
import tempfile
import socket
import subprocess
import sys
import time
import urllib.request
import webbrowser
from course_access import configure

ROOT = Path(__file__).resolve().parent
PORT = 18438
URL = f'http://127.0.0.1:{PORT}'
JAVA = ROOT/'java/bin/java.exe'
http = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def busy(port):
    with socket.socket() as probe:
        probe.settimeout(.5)
        return probe.connect_ex(('127.0.0.1',port)) == 0


def wait_for(child,url,expected):
    for _ in range(100):
        if child.poll() is not None:
            return False
        try:
            with http.open(url,timeout=2) as response:
                if response.read(100)==expected:
                    return True
        except OSError:
            pass
        time.sleep(1)
    return False


def close(child):
    if child.poll() is None:
        child.stdin.close()
        try:
            child.wait(15)
        except subprocess.TimeoutExpired:
            child.terminate()
            child.wait()


def runtime(stack, env):
    # Some Windows launchers use the ANSI code page to locate java.dll.
    if os.name!='nt' or str(JAVA).isascii():
        return JAVA
    def works(path):
        check=subprocess.run([str(path),'-version'],stdin=subprocess.DEVNULL,
                             stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,
                             timeout=25,env=env)
        return check.returncode==0
    if works(JAVA):
        return JAVA
    print('检测到路径兼容问题，正在临时加载随包运行库。',flush=True)
    folder=Path(stack.enter_context(tempfile.TemporaryDirectory(prefix='Wenshu-',ignore_cleanup_errors=True)))
    destination=folder/'java'
    shutil.copytree(ROOT/'java',destination)
    temp_java=destination/'bin/java.exe'
    if not works(temp_java):
        raise RuntimeError('此电脑无法从当前路径加载 Java。请将整个 Wenshu 文件夹移到可写的纯英文短路径后再启动。')
    return temp_java


def system_network():
    # The embedded JVM does not read HTTPS_PROXY by default. Never forward proxy credentials.
    try:
        proxy = urlsplit(urllib.request.getproxies().get('https', ''))
        if (proxy.scheme == 'http' and proxy.hostname and proxy.port
                and not proxy.username and not proxy.password and not proxy.query and not proxy.fragment
                and proxy.path in ('', '/') and all(c.isalnum() or c in '.-:' for c in proxy.hostname)):
            return ['-Dhttps.proxyHost='+proxy.hostname, '-Dhttps.proxyPort='+str(proxy.port)]
    except (OSError, ValueError):
        pass
    return ['-Djava.net.useSystemProxies=true']


def launch():
    os.chdir(ROOT)
    if busy(PORT):
        raise RuntimeError('18438 端口已有服务。请先检查是否已启动文枢。')
    state = ROOT/'data'
    state.mkdir(exist_ok=True)
    account = state/'demo-password.txt'
    if not account.is_file():
        if (state/'course.mv.db').exists():
            raise RuntimeError('原演示库的口令文件缺失，请恢复原 data 目录或另行解压一份。')
        with account.open('x',encoding='ascii') as handle:
            handle.write(secrets.token_hex(8))
    if not (state/'course.mv.db').exists():
        data=(ROOT/'course-data.json').read_text(encoding='utf8')
        for i in range(1,5):
            data=data.replace('@lesson'+str(i)+'@',(date.today()+timedelta(days=i)).isoformat())
        (ROOT/'seed.json').write_text(data,encoding='utf8')
    password = account.read_text(encoding='ascii').strip()
    # Never inherit cloud model settings, old class databases, or real mail credentials.
    base = {k:v for k,v in os.environ.items() if not k.upper().startswith(
        ('AI_', 'OPENAI_', 'DEEPSEEK_', 'DIFY_', 'SILICONFLOW_', 'JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'SPRING_', 'SMART_COURSE_', 'WENSHU_', 'TEACHING_', 'SERVER_', 'GEMINI_', 'FILE_UPLOAD_', 'LOADER_'))}
    invitation = ROOT/'course-access.json'
    invited = invitation.exists() or invitation.is_symlink()
    school = not invited and os.environ.get('WENSHU_AI_PROVIDER')=='school'
    url=(os.environ.get('WENSHU_DIFY_URL','https://api.dify.ai/v1') if school else 'https://api.dify.ai/v1').rstrip('/')
    target=urlsplit(url)
    if (not target.hostname or target.username or target.query or target.fragment or not target.path.endswith('/v1')
        or (target.scheme!='https' and not (target.scheme=='http' and target.hostname in ('127.0.0.1','localhost')))):
        raise RuntimeError('课程服务地址无效，请联系课程负责人。')
    ticket=secrets.token_urlsafe(32)
    env = dict(base,WENSHU_ENTRY=ticket,WENSHU_DIFY_URL=url,SPRING_PROFILES_ACTIVE='portable',SPRING_DATASOURCE_USERNAME='sa',
               SPRING_DATASOURCE_PASSWORD='',SPRING_DATASOURCE_DRIVER_CLASS_NAME='org.h2.Driver',
               SPRING_DATASOURCE_URL='jdbc:h2:file:./data/course;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER,VALUE,LEVEL',
               SPRING_JPA_HIBERNATE_DDL_AUTO='update',SPRING_WEB_RESOURCES_STATIC_LOCATIONS='file:./web/',
               SMART_COURSE_CATALOG_EDITORS='41001',SMART_COURSE_MAIL_ENABLED='false',
               SERVER_ADDRESS='127.0.0.1',SERVER_PORT=str(PORT),FILE_UPLOAD_DIR='data/uploads',
               WENSHU_DEMO_PASSWORD=password,WENSHU_MONITOR='1')
    # A packaged invitation never inherits another provider, endpoint or upstream key.
    if invited:
        configure(env, invitation)
    else:
        env['WENSHU_AI_PROVIDER']=os.environ.get('WENSHU_AI_PROVIDER','course')
        if env['WENSHU_AI_PROVIDER']=='school':
            env['WENSHU_SCHOOL_DIFY_KEY']=os.environ.get('WENSHU_SCHOOL_DIFY_KEY','')
        elif env['WENSHU_AI_PROVIDER']=='course':
            configure(env, None)
    with ExitStack() as stack:
        def start(cmd,params,log):
            output=stack.enter_context((state/log).open('wb'))
            process=subprocess.Popen(cmd,stdin=subprocess.PIPE,stdout=output,stderr=subprocess.STDOUT,env=params)
            stack.callback(close,process)
            return process
        print('正在打开文枢，首次启动需准备课程数据。',flush=True)
        server=start([str(runtime(stack,base)),*system_network(),'-Xmx1024m','-Dfile.encoding=UTF-8','-Duser.timezone=Asia/Shanghai',
                      '-cp','course.jar'+os.pathsep+'h2.jar','org.springframework.boot.loader.launch.JarLauncher'],
                     env,'course.log')
        if not wait_for(server,URL+'/portable-ready',b'course-ready'):
            raise RuntimeError('课程服务未就绪。请检查 data/course.log，保留原 data 目录。')
        entry=URL+'/entry.html#'+ticket
        print('课程已就绪。如未自动打开，请复制本次地址到浏览器。\n'+entry,flush=True)
        if '--no-open' not in sys.argv:
            webbrowser.open(entry)
        print('手动登录 · 教师 demoTeacher    学生 demo01\n本机演示密码 '+password,flush=True)
        input('使用期间保持此窗口开启。按回车结束本次服务。')


if __name__=='__main__':
    try:
        launch()
    except KeyboardInterrupt:
        pass
    except (OSError,RuntimeError,ValueError,subprocess.CalledProcessError) as exc:
        print('未完成启动',exc)
        sys.exit(1)
