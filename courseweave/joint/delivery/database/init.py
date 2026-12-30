"""仅初始化独立空库。MySQL 8.0+，Python 3.10+。"""
from pathlib import Path
import argparse
import getpass
import json
import os
import re
import pymysql

HERE = Path(__file__).resolve().parent


def initialize(db, demo=False, password=None):
    # 只执行随包发布的结构和种子文件。DDL 使用独立语句，种子文件每物理行一条 INSERT。
    with db.cursor() as cur:
        cur.execute("SELECT DATABASE(), @@version")
        name, version = cur.fetchone()
        if not name or int(version.split('.')[0]) < 8:
            raise ValueError("请连接 MySQL 8.0 或 8.4 的独立空库")
        if demo and not name.endswith('_demo'):
            raise ValueError("演示库名必须以 _demo 结尾")
        cur.execute("SHOW TABLES")
        if cur.fetchone():
            raise ValueError("数据库已有对象，已停止。升级旧库请另看迁移说明。")
        if demo:
            import bcrypt
            password = password or getpass.getpass("为演示账号设置独立密码（12~64 字节） ")
            if not 12 <= len(password.encode()) <= 64:
                raise ValueError("密码长度不符")
            hashed = bcrypt.hashpw(password.encode(), bcrypt.gensalt()).decode()
        cur.execute("SET SESSION sql_mode='STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION'")
        for statement in ''.join((HERE / script).read_text(encoding='utf-8') for script in ('01-schema.sql','04-teaching.sql')).split(';'):
            if statement.strip():
                cur.execute(statement)
        db.begin()
        if demo:
            for uid, username, alias, role in json.loads((HERE / 'accounts.json').read_text(encoding='utf-8')):
                cur.execute("INSERT INTO user(id,username,real_name,user_type,status,deleted,password_hash,created_at,updated_at) "
                            "VALUES (%s,%s,%s,%s,'ENABLED',0,%s,NOW(),NOW())", (uid,username,alias,role,hashed))
        for f in ['02-python.sql'] + (['03-demo.sql'] if demo else []):
            for line in (HERE / f).read_text(encoding='utf-8').splitlines():
                if line.strip():
                    cur.execute(line)
        for table in ('course','knowledge_node','question','teaching_class','grade_item'):
            cur.execute("SELECT COUNT(*) FROM " + table)
            print(table, cur.fetchone()[0])
        cur.execute("SELECT COUNT(*) FROM question q WHERE NOT EXISTS (SELECT 1 FROM question_knowledge k "
                    "JOIN knowledge_node n ON n.id=k.node_id WHERE k.question_id=q.id AND n.deleted=0 AND n.status='CONFIRMED')")
        if cur.fetchone()[0]:
            raise ValueError("题目存在无效绑定，已停止")
        db.commit()


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--database', required=True)
    cli.add_argument('--host', default='127.0.0.1')
    cli.add_argument('--port', type=int, default=3307)
    cli.add_argument('--user', default='root')
    cli.add_argument('--demo', action='store_true')
    args = cli.parse_args()
    if not re.fullmatch('[a-zA-Z0-9_]+', args.database):
        cli.error('库名只允许字母、数字和下划线')
    with pymysql.connect(host=args.host, port=args.port, user=args.user, charset='utf8mb4',
                         password=os.getenv('SMART_COURSE_DB_PASSWORD') or getpass.getpass('MySQL 密码 ')) as db:
        with db.cursor() as cur:
            cur.execute("CREATE DATABASE IF NOT EXISTS " + chr(96) + args.database + chr(96) + " CHARACTER SET utf8mb4")
        db.select_db(args.database)
        initialize(db, args.demo)
