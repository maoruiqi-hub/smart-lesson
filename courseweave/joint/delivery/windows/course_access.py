"""An optional, revocable invitation to the course service, never a DeepSeek key."""
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import sys


def read_access(path):
    data = json.loads(path.read_text(encoding='utf8'))
    if (not isinstance(data, dict) or set(data) != {'url', 'grant'}
            or not isinstance(data['url'], str) or not isinstance(data['grant'], str)
            or not (re.fullmatch(r'https://(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}/v1', data['url'])
                    or re.fullmatch(r'https://[a-z0-9]{20}\.supabase\.co/functions/v1/wenshu/v1', data['url']))
            or data['url'] == 'https://api.deepseek.com/v1'
            or not re.fullmatch('wc1_[a-f0-9]{64}', data['grant'])):
        raise ValueError('课程授权文件无效，请联系课程负责人。')
    return data


def configure(env, path):
    # In particular never combine an inherited key with a host specified by a package.
    for key in ('WENSHU_DEEPSEEK_API_KEY', 'WENSHU_DEEPSEEK_BASE_URL'):
        env.pop(key, None)
    if path is not None and path.exists():
        try:
            access = read_access(path)
        except (OSError, ValueError):
            print('课程授权无效，已关闭课程 AI。仍可手动操作。')
            return
        env.update(WENSHU_DEEPSEEK_API_KEY=access['grant'], WENSHU_DEEPSEEK_BASE_URL=access['url'])
    elif path is None or not path.is_symlink():
        for key in ('WENSHU_DEEPSEEK_API_KEY', 'WENSHU_DEEPSEEK_BASE_URL'):
            if os.environ.get(key):
                env[key] = os.environ[key]


if __name__ == '__main__':
    os.umask(0o077)
    url, dest = sys.argv[1:]
    path = Path(dest)
    grant = 'wc1_' + secrets.token_hex(32)
    with path.open('x', encoding='utf8') as f:
        json.dump(dict(url=url, grant=grant), f)
    read_access(path)
    print('GRANT_SHA256=' + hashlib.sha256(grant.encode()).hexdigest())
