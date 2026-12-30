import hashlib
import json
import os
from pathlib import Path
import re
import stat
import tempfile
import unicodedata


class Problem(ValueError):
    """Expected, safe to display problem. Do not echo file contents or credentials."""


def require(condition, message):
    if not condition:
        raise Problem(message)


def normalized(text):
    value = unicodedata.normalize("NFKC", str(text))
    return "".join(c for c in value if unicodedata.category(c) != "Cf")


def key(text):
    return " ".join(normalized(text).casefold().split())


SECRET = re.compile(
    r"(?:学号|姓名|电话|手机号|身份证号|密码|password|api[_ -]?key|access[_ -]?token|secret[_ -]?key)\s*[:=]\s*\S+|"
    r"[\w.+-]+@[\w.-]+\.[a-z]{2,}|(?<!\d)1[3-9]\d{9}(?!\d)|(?<!\d)\d{17}[\dx](?!\d)|"
    r"sk-[\w-]{16,}|cw_[\w-]{40,}|-----BEGIN [A-Z ]*PRIVATE KEY|(?:^|\s)Bearer +[\w.-]{8,}|"
    r"(?:^|[\t,| ])(?:学号|姓名|身份证|手机号|邮箱|成绩)(?:[\t,| ]|$)", re.I | re.M
)


def sensitive(text):
    return bool(SECRET.search(normalized(text)))


def encoded(obj):
    return json.dumps(obj, ensure_ascii=False, allow_nan=False, sort_keys=True, separators=(",", ":"))


def sha(value):
    return hashlib.sha256(value if isinstance(value, bytes) else value.encode("utf-8")).hexdigest()


def dump(value):
    return json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False) + "\n"


def load_json(path, maximum=12 * 1024 * 1024):
    p = Path(path)
    require(not p.is_symlink() and p.is_file() and p.stat().st_size <= maximum, "请选择普通的本地 JSON 文件，检查路径和大小")
    with p.open("rb") as fp:
        data = fp.read(maximum + 1)
    require(len(data) <= maximum, "JSON 文件超过限制")
    try:
        return json.loads(data.decode("utf-8-sig"), parse_constant=lambda _: (_ for _ in ()).throw(Problem("无效数值")))
    except (ValueError, UnicodeError, RecursionError):
        raise Problem("请检查 JSON 格式与 UTF-8 编码") from None


def save(path, obj, outside=None):
    """No in-place overwrites. An identical repeated run reuses the previous output."""
    p = Path(path).expanduser().absolute()
    if outside is not None:
        root = Path(outside).resolve(strict=True)
        require(root != p.resolve() and root not in p.resolve().parents, "请把输出放在课程原件目录之外")
    require(not p.is_symlink(), "不能向链接写入")
    raw = dump(obj).encode("utf-8")
    if p.exists():
        require(p.is_file() and p.stat().st_size == len(raw) and p.read_bytes() == raw, "输出已存在且内容不同，请指定新文件名")
        return
    p.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    temp = tempfile.NamedTemporaryFile(mode="wb", delete=False, dir=p.parent)
    try:
        with temp:
            temp.write(raw)
            temp.flush()
            os.fsync(temp.fileno())
        # Publishing a new name with a hard link cannot replace a concurrent writer.
        os.link(temp.name, p)
    finally:
        Path(temp.name).unlink(missing_ok=True)


def relative(name):
    require(isinstance(name, str) and "\x00" not in name and "\\" not in name and ":" not in name
            and all(item and item not in (".", "..") and not item.startswith((".", "~$"))
                    for item in name.split("/")), "清单路径不合法")
    return name.split("/")


def read_member(root, name, limit, collect=True):
    """Walk only non-link directories. Use anchored descriptors on POSIX including macOS."""
    parts = relative(name)
    root = Path(root)
    require(not root.is_symlink() and root.is_dir(), "请选择真实的资料目录")
    flags = os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0) | getattr(os, "O_NONBLOCK", 0)
    if os.open in getattr(os, "supports_dir_fd", ()) and hasattr(os, "O_NOFOLLOW"):
        at = os.open(root, flags | os.O_DIRECTORY)
        try:
            for part in parts[:-1]:
                new_at = os.open(part, flags | os.O_DIRECTORY, dir_fd=at)
                os.close(at)
                at = new_at
            fd = os.open(parts[-1], flags, dir_fd=at)
        finally:
            os.close(at)
    else:
        path = root.resolve()
        for part in parts:
            path = path / part
            info = path.lstat()
            require(not path.is_symlink() and not getattr(info, "st_file_attributes", 0) & 0x400, "跳过链接或重解析点")
        require(root.resolve() in path.resolve().parents, "文件不在授权目录")
        fd = os.open(path, flags | getattr(os, "O_BINARY", 0))
    with os.fdopen(fd, "rb") as stream:
        info = os.fstat(fd)
        require(stat.S_ISREG(info.st_mode) and info.st_nlink == 1, "非普通文件或硬链接")
        require(info.st_size <= limit, "超出处理大小上限")
        digest = hashlib.sha256()
        chunks = []
        size = 0
        while True:
            piece = stream.read(512 * 1024)
            if not piece:
                break
            size += len(piece)
            require(size <= limit, "读取时文件变大")
            digest.update(piece)
            if collect:
                chunks.append(piece)
        after = os.fstat(fd)
        require(info.st_size == size == after.st_size and info.st_mtime_ns == after.st_mtime_ns, "读取时文件发生变化")
        return digest.hexdigest(), b"".join(chunks), size
