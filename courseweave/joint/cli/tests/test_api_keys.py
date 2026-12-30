import os
import tempfile
import unittest
from unittest.mock import patch
from wenshu_cli import credentials
from wenshu_cli.main import execute, parser
from wenshu_cli.common import Problem
from wenshu_cli.transport import Client


class ApiKeys(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        env = patch.dict(os.environ, dict(HOME=tmp.name, LOCALAPPDATA=tmp.name,
                        WENSHU_TOKEN='', WENSHU_API_KEY='', WENSHU_BASE_URL='http://127.0.0.1:18138'))
        env.start()
        self.addCleanup(env.stop)

    def test_login_reuse_and_remove(self):
        key = 'cw_' + 'x'*43
        with patch('sys.stdin.isatty', return_value=False), patch('sys.stdin.readline', return_value=key), \
             patch.object(Client, 'context', return_value={'courseName':'Demo','canPreview':False}):
            self.assertNotIn(key, str(execute(parser().parse_args(['login']))))
            self.assertEqual(Client().token, key)
            self.assertTrue(execute(parser().parse_args(['status']))['connected'])
            self.assertFalse(credentials.load(18438))
            execute(parser().parse_args(['logout']))
            with self.assertRaises(Problem):
                Client()

    def test_failed_validation_keeps_prior_key(self):
        key = 'cw_' + 'y'*43
        credentials.save(18138,key)
        with patch('sys.stdin.isatty',return_value=False), patch('sys.stdin.readline',return_value='cw_'+'a'*43), \
             patch.object(Client,'context',side_effect=Problem('invalid')),self.assertRaises(Problem):
            execute(parser().parse_args(['login']))
        self.assertEqual(credentials.load(18138),key)
        with patch.object(Client, 'status', return_value={}) as status:
            execute(parser().parse_args(['status','8']))
            status.assert_called_once_with(8)

    @unittest.skipIf(os.name=='nt','POSIX permissions')
    def test_unprotected_file_rejected(self):
        credentials.save(18138,'cw_'+'x'*43)
        f = credentials.path(18138)
        self.assertEqual(f.stat().st_mode & 0o777,0o600)
        f.chmod(0o644)
        with self.assertRaises(Problem):
            credentials.load(18138)
