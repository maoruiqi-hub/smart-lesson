"""Local synthetic fixture only. No model, uploads persist no files. Requires portable server."""
import argparse
import getpass, sys
import json
import urllib.request as http
from collections import Counter

# Each entry is one expected set of teaching topics in the bundled course.
SAMPLES = [
    ("frame.groupby('city')", "数据分组"),
    ("frame.dropna()", "缺失值处理"),
    ("frame.sort_values('v')", "数据排序"),
    ("series.agg('sum')", "聚合运算"),
    ("pd.read_csv('orders.csv')", "CSV文件处理 数据文件读取"),
    ("np.arange(8).reshape(2,4)", "数组创建 ndarray数组 数组形状变换"),
    ("frame.iloc[0]", "loc与iloc索引"),
    ("frame.merge(ref, how='left')", "数据表连接 左连接"),
    ("json.loads(payload)", "JSON数据处理"),
    ("plt.scatter(x,y)", "散点图"),
    ("fig.savefig('scatter.png')", "图表保存"),
    ("pd.to_datetime(col)", "日期时间处理"),
    ("[v for v in values]", "列表推导式 for循环"),
    ("frame.duplicated()", "重复值处理"),
    ("frame.isnull()", "缺失值识别"),
    ("frame.to_excel('out.xlsx')", "数据导出"),
    ("dict(pairs)", "字典"),
    ("set(values)", "集合"),
    ("list(values)", "列表"),
    ("pd.DataFrame(rows)", "DataFrame对象"),
]


class LocalOnly(http.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def run(port):
    base = 'http://127.0.0.1:' + str(port)
    opener = http.build_opener(http.ProxyHandler({}), LocalOnly())
    if opener.open(base+'/portable-ready', timeout=5).read() != b'course-ready':
        raise RuntimeError('需要隔离便携合成库')
    body = json.dumps(dict(username='demoTeacher', password=getpass.getpass('合成库口令 ') if sys.stdin.isatty() else sys.stdin.readline().strip())).encode()
    login = http.Request(base+'/api/auth/login', body, {'Content-Type': 'application/json'})
    token = json.load(opener.open(login, timeout=10))['data']['token']
    auth = {'Authorization': 'Bearer '+token}
    count = Counter()
    try:
        for code, labels in SAMPLES:
            cases = [('py', code, labels), ('py', 'result = '+code, labels),
                     ('py', 'x = '+code+' # 下周再讲', labels), ('py', 'text = "'+code+'"', ''),
                     ('md', '本节不涉及'+code, ''), ('md', '下周才讲左连接。今天学习'+code, labels)]
            for ext, text, expected in cases:
                data = ('--testTags\r\nContent-Disposition: form-data; name="file"; filename="demo.'+
                        ext+'"\r\nContent-Type: text/plain\r\n\r\n'+text+'\r\n--testTags--\r\n').encode()
                request = http.Request(base+'/api/teacher/teaching/inspect', data,
                                       dict(auth, **{'Content-Type':'multipart/form-data; boundary=testTags'}))
                found = {m['name'] for m in json.load(opener.open(request, timeout=10))['data']['matches']}
                wanted = set(expected.split())
                count.update(cases=1, exact=int(found == wanted), hits=len(found & wanted),
                             extra=len(found-wanted), missed=len(wanted-found))
                if wanted != found:
                    print(ext, text, '额外', sorted(found-wanted), '遗漏', sorted(wanted-found))
    finally:
        opener.open(http.Request(base+'/api/auth/logout', b'{}', auth), timeout=5).close()
    print(dict(count))
    return count['exact'] == count['cases']


if __name__ == '__main__':
    cli = argparse.ArgumentParser()
    cli.add_argument('port', type=int)
    raise SystemExit(0 if run(cli.parse_args().port) else 1)
