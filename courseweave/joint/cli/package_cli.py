"""Build a portable CLI archive from an explicit source allowlist."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import sys

root = Path(__file__).resolve().parent
with ZipFile(sys.stdout.buffer, 'w', compression=ZIP_DEFLATED) as z:
    for f in [root/'wenshu.py', root/'agent.py', *sorted((root/'wenshu_cli').glob('*.py'))]:
        z.write(f, 'wenshu/'+f.relative_to(root).as_posix())
    z.write(root/'示例/课前两问.csv', 'wenshu/practice.csv')
    if '--portable' in sys.argv:
        z.writestr('wenshu/portable.flag','')
    z.writestr('wenshu/README.txt','Python 3.10+\npython wenshu.py login\npython wenshu.py status\npython agent.py config\npython wenshu.py logout\n')
