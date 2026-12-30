import json
from pathlib import Path
import subprocess
import sys
import unittest
from unittest.mock import patch
from agent import dispatch, Desktop, NAMES, Problem, question_file, serve

BASE = Path(__file__).resolve().parents[1]


class DesktopTools(unittest.TestCase):
    def test_config_contains_command_only(self):
        result = subprocess.check_output([sys.executable, '-B', str(BASE/'agent.py'), 'config'])
        server = json.loads(result)['mcpServers']['wenshu']
        self.assertEqual(set(server), {'type','command','args'})
        self.assertEqual(server['args'], ['-B', str(BASE/'agent.py'), 'stdio'])
        self.assertEqual({t['name'] for t in Desktop().tools}, set(NAMES))

    def test_disconnected(self):
        with patch('agent.address', return_value='/not-a-session/absent.sock'), \
                patch.dict('os.environ', {'WENSHU_TOKEN':'','WENSHU_API_KEY':''}), \
                patch('wenshu_cli.credentials.path',return_value=Path('/not-a-session/no.key')):
            with self.assertRaisesRegex(Problem, '教师终端'):
                Desktop().invoke('lesson_agenda', {})

    def test_read_only_skips_local_file(self):
        with patch('agent.Client') as api, patch('agent.question_file') as load, \
                patch('agent.address', side_effect=Problem('stop')):
            api.context.return_value = {'canPreview': False}
            with self.assertRaisesRegex(Problem,'stop'):
                serve(api, Path('any.csv'))
            load.assert_not_called()

    def test_starter_uses_standard_nodes(self):
        names = ['序列','列表','索引','切片','元组','字典']
        ctx = dict(schema='wenshu.context.v1',courseId=700,graphVersion=1,topicInput='names',
                   nodes=[dict(id=i+1,name=n) for i,n in enumerate(names)],classes=[dict(id=700,name='A')])
        group = question_file(BASE/'示例/课前两问.csv', ctx)
        self.assertEqual(group['localReport']['selected'],4)
        self.assertEqual(group['localReport']['points'],20)

    def test_practice_needs_grant_and_known_topic(self):
        with patch('agent.Bridge') as bridge:
            ctx = dict(schema='wenshu.context.v1',courseId=700,graphVersion=1,canPreview=False,
                       nodes=[dict(id=2,name='列表')],classes=[dict(id=700,name='A')])
            bridge.client.context.return_value = ctx
            args=dict(classId=700,nodeId=2,title='补练',exercise='写出正数和',probe='空列表呢？')
            with self.assertRaises(Problem):
                dispatch(bridge,'preview_practice',args)
            ctx['canPreview']=True
            for change in [dict(nodeId=99),dict(classId=701),dict(nodeId=True),dict(score=90),dict(probe='')]:
                with self.assertRaises(Problem):
                    dispatch(bridge,'preview_practice',{**args,**change})
            bridge.client.stage.assert_not_called()
            dispatch(bridge,'preview_practice',args)
            proposal=bridge.client.stage.call_args.args[0][0]['proposal']
            self.assertEqual(proposal['taskType'],'HOMEWORK')
            self.assertEqual(proposal['knowledgeNodeIds'],[2])
            self.assertFalse(proposal['share'])
