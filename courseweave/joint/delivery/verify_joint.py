"""Recheck an existing joint demo. Login/logout and GET only, no course writes."""
import argparse
import getpass
import json
import os
import sys
from contextlib import ExitStack
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def check(condition, label):
    if not condition:
        raise ValueError(label)


def run(args):
    origin = args.base.rstrip('/')
    url = urlsplit(origin)
    local = url.hostname in ('localhost', '127.0.0.1', '::1')
    check(url.hostname and not (url.username or url.password or url.path or url.query or url.fragment)
          and (url.scheme == 'https' or (url.scheme == 'http' and local)), '服务地址须为 HTTPS 或回环 HTTP 源')
    opener = build_opener(NoRedirect)

    def request(path, token=None, body=None, expected=200):
        headers = {'Content-Type': 'application/json'}
        if token:
            headers['Authorization'] = 'Bearer ' + token
        data = None if body is None else json.dumps(body).encode()
        req = Request(origin + '/api/' + path, data, headers)
        try:
            response = opener.open(req, timeout=15)
        except HTTPError as exc:
            response = exc
        with response:
            status = response.status
            result = json.load(response)
        code = result.get('code')
        valid = 200 <= status < 300 or (expected != 200 and status == expected)
        check(valid and code == expected, f'{path} 返回 HTTP {status}，业务码 {code}，预期 {expected}')
        return result.get('data')

    room, task = args.class_id, args.task_id
    with ExitStack() as sessions:
        def login(role):
            key = 'JOINT_' + role
            username = os.getenv(key) or input(f'{role} 账号 ')
            password = os.getenv(key + '_PASSWORD') or getpass.getpass(f'{role} 密码 ')
            token = request('auth/login', body=dict(username=username, password=password))['token']
            sessions.callback(request, 'auth/logout', token, {})
            return token

        teacher, student, outsider = map(login, ['TEACHER', 'STUDENT', 'OUTSIDER'])
        uid = request('auth/me', student)['id']
        course = request('course', teacher)['id']
        page = 1
        while True:
            result = request(f'classes?page={page}&pageSize=50', teacher)
            if any(c['id'] == room and c['courseId'] == course for c in result['records']):
                break
            check(result['records'] and page * result['pageSize'] < result['total'], '本课找不到该班')
            page += 1
        tasks = request(f'student/tasks?classId={room}', student)
        check(any(t['id'] == task and t['classId'] == room for t in tasks), '本班缺少目标任务')
        feedback = f'grading/tasks/{task}/feedback'
        record = request(feedback, student)
        check(record['published'] and record['taskId'] == task and record['score'] is not None,
              '需要已发布且有得分的任务')
        insights = f'teacher/insights/classes/{room}'
        detail = request(f'{insights}/students/{uid}', teacher)
        check(detail['studentId'] == uid and detail['classId'] == room and any(
            r['taskId'] == task and r['score'] == record['score'] and r['status'] == 'PUBLISHED'
            for r in detail['published']), '师生两端已发布成绩不一致')
        if args.exam_id:
            stats = request(f'{insights}/association?examId={args.exam_id}&metric=coverage', teacher)
            check(stats['examId'] == args.exam_id and stats['metric'] == 'coverage', '考试关联数据异常')
        print('通过  单门课程、教学班、学生任务、教师学情与学生成绩')
        checks = f'student/checks?classId={room}'
        cards = request(checks, student)
        reports = request(f'teacher/teaching/checks?classId={room}', teacher)
        matches = [c for c in cards if c['classId'] == room and c['taskId'] == args.check_task_id
                   and c['nodeId'] == args.node_id and c['stage'] == 'DONE' and c.get('feedback')]
        check(matches, '需要本班本知识点已完成复测且有讲评的练习')
        for card in matches:
            check(any(r['preview']['stamp'] == card['id'] and r['preview']['nodeId'] == args.node_id
                      and r['preview']['draft']['taskId'] == args.check_task_id
                      and r['first']['submitted'] >= r['retest']['submitted'] >= 1
                      and r['feedback'] == card['feedback'] for r in reports), '课堂反馈或复测回读不一致')
        print('通过  知识点、来源任务、复测完成与讲评回读')
        for path in [f'tasks/{task}', feedback, checks]:
            request(path, outsider, expected=403)
        print('通过  班外学生访问任务、反馈和课堂练习均被拒绝')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', default='http://127.0.0.1:18138')
    for name in ('class-id', 'task-id', 'check-task-id', 'node-id', 'exam-id'):
        parser.add_argument('--' + name, required=name != 'exam-id', type=int)
    try:
        run(parser.parse_args())
    except (OSError, URLError, ValueError, KeyError, TypeError, AttributeError, EOFError) as error:
        sys.exit('核对失败  ' + (str(error) if type(error) is ValueError else type(error).__name__))
