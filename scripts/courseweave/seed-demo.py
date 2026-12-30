"""Initialize only the dedicated local Compose database, never an external database."""
import os
from pathlib import Path
import sys

import pymysql

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'courseweave/joint/delivery/database'))
from init import initialize

with pymysql.connect(host='127.0.0.1', port=13307, user='lesson_app',
                     password=os.environ['SMART_COURSE_DB_PASSWORD'], database='smart_lesson_demo',
                     charset='utf8mb4', connect_timeout=8) as db:
    with db.cursor() as cur:
        cur.execute("SHOW TABLES")
        empty = cur.fetchone() is None
    if empty:
        initialize(db, demo=True, password=os.environ['LESSON_DEMO_LOGIN'])
    with db.cursor() as cur:
        cur.execute("SELECT id,username FROM user WHERE id IN (700001,42001,41001)")
        if dict(cur.fetchall()) != {700001:'demo01', 42001:'demo02', 41001:'demoTeacher'}:
            raise RuntimeError('演示库已有其他数据或未初始化完成，已停止，不会覆盖')
print('PASS demo database initialized' if empty else 'PASS existing demo database reused')
