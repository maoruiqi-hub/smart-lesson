"""Build reproducible-input Windows demo archives without a local config or account."""
import argparse
import hashlib
from course_access import read_access
import subprocess
import json
from pathlib import Path
from shutil import copyfile, copytree, ignore_patterns
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZIP_STORED, ZIP_DEFLATED
from seed import fixtures

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[1]
PINS = json.loads((HERE/'dependencies.json').read_text(encoding='utf8'))


def digest(path):
    with path.open('rb') as stream:
        value = hashlib.sha256()
        for chunk in iter(lambda:stream.read(1024*1024), b''):
            value.update(chunk)
        return value.hexdigest()


def command(dest, text):
    script = ['@echo off','setlocal','chcp 65001 >nul','cd /d "%~dp0"',
              'set PYTHONUTF8=1',*text,'if errorlevel 1 pause','']
    dest.write_bytes('\r\n'.join(script).encode('ascii'))


def assemble(root, files, access=None):
    root.mkdir()
    jar = PROJECT/'backend/target/backend-0.0.1-SNAPSHOT.jar'
    with ZipFile(jar) as app:
        if app.read('BOOT-INF/classes/application.properties') != (PROJECT/'backend/config/application-defaults.properties.example').read_bytes():
            raise ValueError('请使用默认配置清洁构建后端')
        app.getinfo('BOOT-INF/classes/com/smartcourse/backend/config/PortableDemo.class')
    copyfile(jar,root/'course.jar')
    copyfile(files['h2.jar'],root/'h2.jar')
    copytree(PROJECT/'frontend/dist',root/'web',ignore=ignore_patterns('*.map','.DS_Store','.env*'))
    copytree(PROJECT/'cli/wenshu_cli',root/'cli/wenshu_cli',ignore=ignore_patterns('__pycache__','*.pyc','.DS_Store'))
    (root/'cli/portable.flag').touch()
    copyfile(PROJECT/'cli/wenshu.py',root/'cli/wenshu.py')
    (root/'web/wenshu-cli.zip').write_bytes(subprocess.check_output(
        [sys.executable,'-B',str(PROJECT/'cli/package_cli.py'),'--portable']))
    copyfile(PROJECT/'cli/agent.py',root/'cli/agent.py')
    copyfile(PROJECT/'cli/示例/课前两问.csv',root/'cli/practice.csv')
    (root/'course-data.json').write_text(json.dumps(fixtures(),ensure_ascii=False),encoding='utf8')
    for file in ('start.py','course_access.py','README.html','dependencies.json'):
        copyfile(HERE/file,root/file)
    if access is not None:
        (root/'course-access.json').write_text(json.dumps(read_access(access)),encoding='ascii')
    index=root/'web/index.html'
    index.write_text(index.read_text(encoding='utf8').replace('<head>','<head><meta name="wenshu-portable" content="1">'),encoding='utf8')
    copyfile(HERE/'entry.html',root/'web/entry.html')
    (root/'Dify').mkdir()
    flow=json.loads((HERE/'teaching.yml').read_text(encoding='utf8'))['workflow']
    if [v['value'] for v in flow['environment_variables']]!=['']:
        raise ValueError('工作流密钥必须留空')
    http,=[n['data'] for n in flow['graph']['nodes'] if n['data']['type']=='http-request']
    if http['authorization']['config']['api_key']!='{{#env.DEEPSEEK_API_KEY#}}':
        raise ValueError('工作流必须使用 Dify 环境变量')
    copyfile(HERE/'teaching.yml',root/'Dify/teaching.yml')
    with ZipFile(files['jdk.zip']) as jre:
        jre.extractall(root)
        (root/jre.namelist()[0].split('/')[0]).rename(root/'java')
    with ZipFile(files['python.zip']) as python:
        python.extractall(root/'python')
    (root/'python/python311._pth').write_text('python311.zip\n.\n..\n..\\cli\nimport site\n',encoding='ascii')
    py = r'"python\python.exe" -X utf8 -B '
    command(root/'START.cmd',[py+'start.py'])
    command(root/'AGENT.cmd',[py+r'cli\wenshu.py login','if errorlevel 1 (pause & exit /b 1)',
            py+r'cli\agent.py config','pause'])
    for exe in ('java/bin/java.exe','python/python.exe','web/index.html'):
        if not (root/exe).is_file():
            raise ValueError(exe)


def archive(root, target):
    with ZipFile(target,'w',compression=ZIP_DEFLATED,compresslevel=5) as out:
        for path in sorted(root.rglob('*')):
            if path.is_file():
                out.write(path,path.relative_to(root.parent),compress_type=ZIP_STORED if path.suffix=='.jar' else ZIP_DEFLATED)
    with ZipFile(target) as check:
        bad=check.testzip()
        if bad:
            raise ValueError(bad)
    return digest(target)+'  '+target.name


def build(vendor,h2,output,access=None):
    files={name:vendor/name for name in PINS}
    files['h2.jar']=h2
    for name,path in files.items():
        if digest(path)!=PINS[name]['sha256']:
            raise ValueError('SHA-256 校验失败 '+name)
    output.mkdir(parents=True,exist_ok=True)
    with TemporaryDirectory() as stage:
        root=Path(stage)/'Wenshu'
        assemble(root,files,access)
        sums=[archive(root,output/'Wenshu-Windows-x64.zip')]
    (output/'SHA256SUMS.txt').write_text('\n'.join(sums)+'\n',encoding='utf8')
    copyfile(HERE/'README.html',output/'先读我.html')
    print(*sums,sep='\n')


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    for name in ('vendor','h2','output'):
        parser.add_argument(name,type=Path)
    parser.add_argument('--course-access',type=Path)
    args=parser.parse_args()
    build(args.vendor,args.h2,args.output,args.course_access)
