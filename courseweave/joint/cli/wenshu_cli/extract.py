"""Bounded text extraction for teaching materials. Never opens embedded objects, notes or code."""
from dataclasses import dataclass, field
import csv
import io
import json
from pathlib import PurePosixPath
import posixpath
import re
import xml.etree.ElementTree as ET
import zipfile

from .common import Problem, require, sensitive

MAX_FILE = 20 * 1024 * 1024
FORMATS = {".txt", ".md", ".csv", ".py", ".ipynb", ".docx", ".pptx", ".xlsx", ".pdf", ".srt", ".vtt", ".json"}


@dataclass
class Document:
    lines: list = field(default_factory=list)
    warnings: set = field(default_factory=set)
    size: int = 0
    formula_rows: set = field(default_factory=set)

    def add(self, location, text):
        text = str(text).strip(" \r\n")
        if not text.strip():
            return
        self.size += len(text)
        require(self.size <= 1500000 and len(self.lines) < 30000, "文字量过大，请拆分")
        require("\x00" not in text and not any(0xd800 <= ord(c) <= 0xdfff for c in text), "无效文字")
        self.lines.append((location, text))

    def verify(self):
        require(self.lines, "未读到文字，图像扫描件请先人工识别")
        require(not sensitive("\n".join(t for _, t in self.lines)), "正文可能含个人信息或密钥")
        return self


def tag(el):
    return el.tag.rsplit("}", 1)[-1]


def attr(el, field_name, default=""):
    return next((v for k, v in el.attrib.items() if k.rsplit("}", 1)[-1] == field_name), default)


def elements(root, name):
    return (n for n in root.iter() if tag(n) == name)


def rich_text(node):
    parts = []
    for el in node.iter():
        if tag(el) == "t":
            parts.append(el.text or "")
        elif tag(el) == "tab":
            parts.append(" ")
        elif tag(el) in ("br", "cr"):
            parts.append("\n")
    return "".join(parts).strip()


def xml(archive, member):
    data = archive.read(member)
    # Only plain UTF-8 Office XML, no DTD/entity processing or external resolver.
    require(len(data) <= 16 * 1024 * 1024 and b"\x00" not in data and
            not re.search(br"<!\s*(?:doctype|entity)", data, re.I), "受限或不支持的 XML")
    root = ET.fromstring(data.decode("utf-8-sig"))
    return root


def members(archive, main, entry, expected, target_pattern):
    """Resolve the document's physical order instead of guessing from slide1.xml."""
    rel = posixpath.join(posixpath.dirname(main), "_rels", posixpath.basename(main) + ".rels")
    rels = {}
    for link in elements(xml(archive, rel), "Relationship"):
        if attr(link, "TargetMode") == "External":
            continue
        name = posixpath.normpath(posixpath.join(posixpath.dirname(main), attr(link, "Target"))).lstrip("/")
        if re.fullmatch(target_pattern, name):
            rels[attr(link, "Id")] = name
    items = []
    for item in elements(xml(archive, main), entry):
        ident = next((v for k, v in item.attrib.items() if k.endswith("}id")), "")
        if ident in rels:
            items.append((item, rels[ident]))
        else:
            raise Problem("页序或工作表关系异常")
    require(0 < len(items) <= expected, "请检查页数或拆分文档")
    return items


def docx(archive, doc):
    root = xml(archive, "word/document.xml")
    body = next(elements(root, "body"))
    index = table = 0
    for child in body:
        if tag(child) == "p":
            index += 1
            doc.add(f"第{index}段", rich_text(child))
        elif tag(child) == "tbl":
            table += 1
            for r, row in enumerate(elements(child, "tr"), 1):
                fields = [rich_text(cell).replace("\t", " ").replace("\n", " ") for cell in row if tag(cell) == "tc"]
                doc.add(f"表{table}第{r}行", "\t".join(fields))
        elif tag(child) != "sectPr":
            doc.warnings.add("存在特殊段落，需对照原件")
    tags = {tag(n) for n in body.iter()}
    require(not tags.intersection({"vanish", "webHidden", "del", "ins", "altChunk", "object", "instrText"}),
            "文档含隐藏文字、域、修订或嵌入对象，请先导出干净副本")
    if tags & {"drawing", "pict", "oMath", "oMathPara", "sym"}:
        doc.warnings.add("含图片或公式，请对照原件补录")


def pptx(archive, doc):
    pages = members(archive, "ppt/presentation.xml", "sldId", 500, r"ppt/slides/slide\d+\.xml")
    for number, (_, member) in enumerate(pages, 1):
        slide = xml(archive, member)
        if attr(slide, "show") in ("0", "false"):
            doc.warnings.add("已跳过隐藏幻灯片")
            continue
        if any(attr(e, "hidden") in ("1", "true") for e in slide.iter()):
            doc.warnings.add("含隐藏对象，已跳过该页")
            continue
        lines = [rich_text(p) for p in elements(slide, "p")]
        if not any(lines):
            doc.warnings.add(f"第{number}页无可提取正文")
        doc.add(f"幻灯片第{number}页", "\n".join(t for t in lines if t))


def column_number(coordinate):
    m = re.fullmatch(r"([A-Z]{1,3})[1-9][0-9]*", coordinate)
    require(m, "表格坐标错误")
    index = 0
    for c in m[1]:
        index = index * 26 + ord(c) - 64
    require(index <= 256, "工作表列过多")
    return index - 1


def xlsx(archive, doc):
    strings = []
    if "xl/sharedStrings.xml" in archive.namelist():
        strings = [rich_text(n) for n in elements(xml(archive, "xl/sharedStrings.xml"), "si")]
    sheets = members(archive, "xl/workbook.xml", "sheet", 50, r"xl/worksheets/sheet\d+\.xml")
    for number, (sheet, member) in enumerate(sheets, 1):
        if attr(sheet, "state", "visible") != "visible":
            doc.warnings.add("已跳过隐藏工作表")
            continue
        root = xml(archive, member)
        require(not any(attr(col, "hidden") in ("1", "true") for col in elements(root, "col")),
                "含隐藏列，请先导出需用列")
        for i, row in enumerate(elements(root, "row"), 1):
            if attr(row, "hidden") in ("1", "true"):
                doc.warnings.add("已跳过隐藏行")
                continue
            fields = []
            has_formula = False
            for cell in elements(row, "c"):
                index = column_number(attr(cell, "r"))
                fields.extend([""] * (index + 1 - len(fields)))
                if any(tag(n) == "f" for n in cell):
                    has_formula = True
                    doc.warnings.add("跳过公式单元格，请核对原件")
                    continue
                value = next((n.text or "" for n in cell if tag(n) == "v"), "")
                if attr(cell, "t") == "s":
                    require(value.isdigit() and int(value) < len(strings), "表格文本索引错误")
                    value = strings[int(value)]
                elif attr(cell, "t") == "inlineStr":
                    value = rich_text(cell)
                fields[index] = value.replace("\t", " ").replace("\n", " ")
            number_in_sheet = attr(row, "r", str(i))
            require(number_in_sheet.isdigit(), "无效行号")
            location = f"表{number}第{number_in_sheet}行"
            if has_formula:
                doc.formula_rows.add(location)
            doc.add(location, "\t".join(fields))


def office(ext, raw, doc):
    require(not raw.startswith(bytes.fromhex("d0cf11e0")), "加密或旧版 Office 文件")
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        members_list = archive.infolist()
        names = archive.namelist()
        require(len(members_list) <= 4000 and len(set(names)) == len(names)
                and sum(i.file_size for i in members_list) <= 96 * 1024 * 1024, "压缩包过大或成员重复")
        for entry in members_list:
            name = entry.filename.casefold()
            require(not (entry.flag_bits & 1) and not name.startswith("/") and ".." not in PurePosixPath(name).parts
                    and not any(x in name for x in ("vbaproject", "activex/", "/embeddings/")),
                    "加密、宏或嵌入对象")
            if any(x in name for x in ("/notesslides/", "/comments", "/media/", "/drawings/")):
                doc.warnings.add("备注、批注和媒体不读取，请核对可见正文")
        {".docx": docx, ".pptx": pptx, ".xlsx": xlsx}[ext](archive, doc)


def pdf(raw, doc):
    try:
        import fitz
    except ImportError:
        raise Problem("未安装可选 PyMuPDF，无法解析 PDF") from None
    require(hasattr(fitz, "open"), "请使用 PyMuPDF")
    with fitz.open(stream=raw, filetype="pdf") as file:
        require(not file.needs_pass and file.permissions & fitz.PDF_PERM_COPY, "PDF 加密或禁止提取")
        require(file.page_count <= 150, "PDF 请拆分至 150 页以内")
        for i, page in enumerate(file, 1):
            text = page.get_text("text", sort=True)
            if page.get_images() or not text.strip():
                doc.warnings.add("图像或无文字页面需回到原件核对")
            doc.add(f"第{i}页", text)


def plain(ext, raw, doc):
    text = raw.decode("utf-8-sig")
    require("\x00" not in text, "文本编码异常")
    if ext == ".ipynb":
        for i, cell in enumerate(json.loads(text)["cells"], 1):
            if cell.get("cell_type") not in ("code", "markdown"):
                continue
            if cell.get("outputs") or cell.get("attachments"):
                doc.warnings.add("已剔除 Notebook 输出及附件")
            if cell.get("metadata", {}).get("jupyter", {}).get("source_hidden"):
                doc.warnings.add("已跳过隐藏单元格")
                continue
            doc.add(f"单元格{i}", "".join(cell.get("source", [])))
    elif ext == ".csv":
        reader = csv.reader(io.StringIO(text, newline=""), strict=True)
        for values in reader:
            require(len(values) <= 256, "CSV 列过多")
            doc.add(f"第{reader.line_num}行", "\t".join(c.replace("\t", " ").replace("\n", " ") for c in values))
    elif ext in (".srt", ".vtt"):
        for block in re.split(r"\n\s*\n", text.replace("\r", "").strip()):
            m = re.search(r"(?m)^((?:\d\d:)?\d\d:\d\d[.,]\d{3})\s+-->[^\n]*\n([\s\S]+)$", block)
            if m:
                doc.add(m[1], m[2])
    elif ext == ".json":
        # No Notebook contents or unknown metadata as a general document.
        data = json.loads(text)
        require(isinstance(data, list) and all(isinstance(q, dict) for q in data), "JSON 只接受题目数组")
        for i, item in enumerate(data, 1):
            doc.add(f"第{i}题", json.dumps(item, ensure_ascii=False, allow_nan=False))
    else:
        for i, line in enumerate(text.splitlines(), 1):
            doc.add(f"第{i}行", line)


def extract(ext, raw):
    require(ext in FORMATS and len(raw) <= MAX_FILE, "不支持此格式或大于 20 MiB")
    d = Document()
    try:
        if ext in (".docx", ".pptx", ".xlsx"):
            office(ext, raw, d)
        elif ext == ".pdf":
            pdf(raw, d)
        else:
            plain(ext, raw, d)
        return d.verify()
    except Problem:
        raise
    except (ValueError, TypeError, KeyError, AttributeError, RuntimeError, OSError, IndexError,
            EOFError, StopIteration, ET.ParseError, zipfile.BadZipFile, csv.Error, OverflowError):
        raise Problem("解析失败，请检查损坏、加密或格式错误") from None
