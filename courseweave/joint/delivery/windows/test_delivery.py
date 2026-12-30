import json
from pathlib import Path
import unittest
from seed import fixtures


class DeliveryTest(unittest.TestCase):
    def test_classroom_materials(self):
        tables = {}
        for g in fixtures()['tables']:
            by_id = tables.setdefault(g['table'], {})
            for values in g['rows']:
                self.assertEqual(len(g['columns']), len(values))
                row = dict(zip(g['columns'], values))
                key = row.get('id',row.get('user_id',row.get('task_id')))
                self.assertIsNotNone(key, g['table'])
                self.assertNotIn(key, by_id, g['table'])
                by_id[key] = row
        for name, count in dict(knowledge_node=132, knowledge_edge=257, question=307,
                                exam_paper=4, teaching_record=4, task_submission=120,
                                learning_task=10, exam_attempt=87).items():
            self.assertEqual(len(tables[name]), count, name)
        for row in tables['exam_paper_question'].values():
            if row['paper_id'] in ('9','11'):
                self.assertIn(row['question_id'], tables['question'])
                for node in json.loads(row['knowledge_node_ids_json']):
                    self.assertIn(str(node), tables['knowledge_node'])
        self.assertEqual(tables['learning_task']['71022']['score_component'], '')
        for sid in ('901','902'):
            self.assertEqual(tables['task_submission'][sid]['status'], 'SUBMITTED')
        for n in range(1,5):
            self.assertIn(f'@lesson{n}@', json.dumps(tables['teaching_record']))

    def test_teaching_workflow(self):
        app = json.loads(Path(__file__).with_name('teaching.yml').read_text(encoding='utf8'))
        flow = app['workflow']
        self.assertEqual(app['app']['mode'], 'workflow')
        self.assertEqual([v['value'] for v in flow['environment_variables']], [''])
        nodes = {n['data']['type']:n['data'] for n in flow['graph']['nodes']}
        self.assertEqual({v['variable'] for v in nodes['start']['variables']},
                         {'system_prompt', 'chat_context'})
        self.assertTrue(nodes['http-request']['url'].startswith('https://api.deepseek.com/v1/responses'))
        self.assertIn('end', nodes)
        self.assertEqual(nodes['http-request']['authorization']['config']['api_key'],'{{#env.DEEPSEEK_API_KEY#}}')
        pack,parse=[x['data']['code'] for x in flow['graph']['nodes'] if x['data']['type']=='code']
        scope={}
        exec(pack,scope)
        body=json.loads(scope['main']('生成 JSON','课程材料')['request'])
        self.assertEqual(body['model'],'deepseek-flash')
        self.assertFalse(body['store'])
        self.assertIn('JSON',body['input'])
        exec(parse,scope)
        result=scope['main'](json.dumps(dict(status='completed',output=[
            dict(type='message',content=[dict(type='output_text',text='{}')])])))
        self.assertEqual(result['result'],'{}')


class CourseAccessTest(unittest.TestCase):
    def test_system_network_preserves_direct_access_and_avoids_credentials(self):
        from start import system_network
        from unittest.mock import patch
        with patch('urllib.request.getproxies', return_value={'https':'http://localhost:3128'}):
            self.assertEqual(system_network(),['-Dhttps.proxyHost=localhost','-Dhttps.proxyPort=3128'])
        for url in ['', 'http://user:private@localhost:3128', 'http://localhost:wrong']:
            with patch('urllib.request.getproxies', return_value={'https':url}):
                self.assertEqual(system_network(),['-Djava.net.useSystemProxies=true'])

    def test_invitation_does_not_inherit_host_or_key(self):
        from course_access import configure, read_access
        from tempfile import TemporaryDirectory
        from unittest.mock import patch
        env = dict(WENSHU_DEEPSEEK_API_KEY='developer-only', WENSHU_DEEPSEEK_BASE_URL='https://example.org/v1')
        with patch.dict('os.environ', env), TemporaryDirectory() as folder:
            path = Path(folder)/'course-access.json'
            old = dict(env)
            configure(env, path)
            self.assertEqual(env, old)
            url = 'https://course.example.net/v1'
            token = 'wc1_'+'0'*64
            path.write_text(json.dumps(dict(url=url,grant=token)))
            configure(env, path)
            self.assertEqual(env, dict(WENSHU_DEEPSEEK_API_KEY=token,WENSHU_DEEPSEEK_BASE_URL=url))
            endpoint='https://abcdefghijklmnopqrst.supabase.co/functions/v1/wenshu/v1'
            path.write_text(json.dumps(dict(url=endpoint,grant=token)))
            configure(env,path)
            self.assertEqual(env['WENSHU_DEEPSEEK_BASE_URL'],endpoint)
            for bad in [dict(url=endpoint.replace('wenshu','other'),grant=token),
                        dict(url=endpoint+'?target=other',grant=token),
                        dict(url=endpoint.replace('supabase.co','example.com'),grant=token),
                        dict(url=url,grant='sk-not-an-invitation'),dict(url=url,grant=token,key='raw'),
                        dict(url='http://demo.example.net/v1',grant=token),dict(url=url+'?key=test',grant=token),
                        dict(url='https://api.deepseek.com/v1',grant=token)]:
                path.write_text(json.dumps(bad))
                with self.assertRaises(ValueError):
                    read_access(path)
                configure(env,path)
                self.assertEqual(env,{})
