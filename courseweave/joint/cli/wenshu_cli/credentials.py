"""Local per-service key store. No tokens in project files, command lines or MCP JSON."""
import ctypes
import os
from pathlib import Path
import stat
import tempfile

from .common import Problem, require


def path(port, create=False):
    root = (Path(os.environ['LOCALAPPDATA']) / 'Wenshu' / 'keys' if os.name == 'nt'
            else Path.home() / '.wenshu')
    if create:
        root.mkdir(mode=0o700, exist_ok=True, parents=True)
    if root.exists():
        info = root.lstat()
        require(stat.S_ISDIR(info.st_mode) and (os.name == 'nt' or
                (info.st_uid == os.getuid() and not info.st_mode & 0o077)), '请检查文枢密钥目录权限')
    return root / f'loopback-{int(port)}.key'


def windows_protect(value, encrypt):
    class Blob(ctypes.Structure):
        _fields_ = [('size', ctypes.c_uint32), ('data', ctypes.c_void_p)]
    buf = ctypes.create_string_buffer(value)
    source, result = Blob(len(value), ctypes.addressof(buf)), Blob()
    crypt = ctypes.windll.crypt32
    call = crypt.CryptProtectData if encrypt else crypt.CryptUnprotectData
    require(call(ctypes.byref(source), None, None, None, None, 1, ctypes.byref(result)),
            '无法使用 Windows 用户凭据，请在本人账户下重新登录')
    try:
        return ctypes.string_at(result.data, result.size)
    finally:
        ctypes.windll.kernel32.LocalFree(ctypes.c_void_p(result.data))


def save(port, token):
    dest = path(port, True)
    data = token.encode('ascii')
    if os.name == 'nt':
        data = windows_protect(data, True)
    with tempfile.NamedTemporaryFile(dir=dest.parent, delete=False) as tmp:
        tmp.write(data)
    try:
        os.replace(tmp.name, dest)
    finally:
        Path(tmp.name).unlink(missing_ok=True)


def load(port):
    src = path(port)
    if not src.exists():
        return ''
    info = src.lstat()
    require(stat.S_ISREG(info.st_mode) and info.st_size <= 8192 and (os.name == 'nt' or
            (info.st_uid == os.getuid() and not info.st_mode & 0o077)), '请检查文枢密钥文件权限')
    data = src.read_bytes()
    return (windows_protect(data, False) if os.name == 'nt' else data).decode('ascii')
