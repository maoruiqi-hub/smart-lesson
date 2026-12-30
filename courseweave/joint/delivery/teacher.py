"""Run the built course demo with an existing MySQL database, on loopback only."""
import argparse
import getpass
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import time
import urllib.request as net
from contextlib import ExitStack
from windows.course_access import configure

HOME = Path(__file__).resolve().parents[1]
JAR = HOME/'backend/target/backend-0.0.1-SNAPSHOT.jar'
WEB = HOME/'frontend'
VITE = WEB/'node_modules/vite/bin/vite.js'


def ready(child, url, marker, seconds=100):
    client = net.build_opener(net.ProxyHandler({}))
    for _ in range(seconds):
        if child.poll() is not None:
            raise RuntimeError('启动进程已退出，请检查上方错误')
        try:
            with client.open(url, timeout=2) as response:
                if marker in response.read():
                    return
        except OSError:
            pass
        time.sleep(1)
    raise RuntimeError('等待服务超时 ' + url)


def stop(child):
    if child.poll() is None:
        child.terminate()
        try:
            child.wait(10)
        except subprocess.TimeoutExpired:
            child.kill()
            child.wait()


def main(args):
    tools = ['java','node']
    ports = [18138,15438]
    files = [JAR, VITE, WEB/'dist/index.html']
    for name in tools:
        if not shutil.which(name):
            raise RuntimeError('找不到 ' + name)
    for file in files:
        if not file.is_file():
            raise RuntimeError('缺少文件 ' + str(file))
    for port in ports:
        with socket.socket() as probe:
            if probe.connect_ex(('127.0.0.1',port)) == 0:
                raise RuntimeError('端口已占用，请先检查已有服务 ' + str(port))
    if not os.getenv('SMART_COURSE_DB_URL') or not os.getenv('SMART_COURSE_DB_USERNAME'):
        raise RuntimeError('请先设置 SMART_COURSE_DB_URL 和 SMART_COURSE_DB_USERNAME')
    if args.check:
        print('工具、文件、课程端口和数据库配置项已核对。尚未连接数据库或运行模型。')
        return
    password = os.environ.pop('SMART_COURSE_DB_PASSWORD', '') or getpass.getpass('课程数据库密码：')
    server = dict(os.environ, SERVER_PORT='18138', SERVER_ADDRESS='127.0.0.1',
                  SMART_COURSE_DB_PASSWORD=password)
    if os.environ.get('WENSHU_COURSE_ACCESS'):
        access = Path(os.environ['WENSHU_COURSE_ACCESS'])
        if not access.is_file():
            raise RuntimeError('找不到指定的课程授权文件')
        configure(server, access)
    with ExitStack() as cleanup:
        def launch(cmd, directory, env):
            child = subprocess.Popen(cmd, cwd=directory, env=env)
            cleanup.callback(stop, child)
            return child

        api = launch(['java','-jar',str(JAR)], HOME/'backend', server)
        ready(api,'http://127.0.0.1:18138/v3/api-docs',b'/api/teacher/teaching/lessons')
        web = launch(['node',str(VITE),'preview','--host','127.0.0.1','--port','15438','--strictPort'],
                     WEB,dict({k:v for k,v in os.environ.items() if not k.startswith(('WENSHU_','OPENAI_','DEEPSEEK_'))},COURSE_PROXY='http://127.0.0.1:18138'))
        ready(web,'http://127.0.0.1:15438/',b'<html')
        print('请打开 http://localhost:15438/teacher/assistant?tab=notes',flush=True)
        print('按 Ctrl+C 结束本窗口启动的课程服务。',flush=True)
        while True:
            time.sleep(2)
            if any(p.poll() is not None for p in [api,web]):
                raise RuntimeError('服务意外退出，请检查上方日志')


if __name__ == '__main__':
    os.umask(0o077)
    parser = argparse.ArgumentParser()
    parser.add_argument('--check',action='store_true',help='只检查本机启动条件')
    try:
        main(parser.parse_args())
    except KeyboardInterrupt:
        pass
    except (OSError, RuntimeError, subprocess.CalledProcessError, KeyError) as error:
        sys.exit(str(error))
