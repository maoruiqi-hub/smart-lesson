package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xslf.usermodel.*;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.web.multipart.MultipartFile;

/** Ordered source fragments. Keep physical page numbers even if a page has no text. */
record MaterialText(List<String> fragments, String unit, int offset) {
    MaterialText(List<String> fragments, String unit) { this(fragments, unit, 0); }
    static final int MAX_CHARS = 24000;

    static MaterialText read(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BusinessException(400, "请选择非空材料");
        if (file.getSize() > 20L * 1024 * 1024) throw new BusinessException(413, "请上传不超过 20 MB 的材料");
        try {
            return parse(file.getOriginalFilename(), file.getBytes());
        } catch (IOException ex) {
            throw new BusinessException(400, "材料读取失败");
        }
    }

    static MaterialText parse(String filename, byte[] bytes) {
        return parse(filename,bytes,false);
    }

    static MaterialText parse(String filename, byte[] bytes, boolean preserveSlideLines) {
        if (bytes.length > 20L * 1024 * 1024) throw new BusinessException(413, "材料过大");
        String name = String.valueOf(filename).toLowerCase(Locale.ROOT);
        List<String> parts = new ArrayList<>();
        String unit = "页";
        try {
            if (name.endsWith(".pdf")) {
                try (var pdf = PDDocument.load(bytes)) {
                    if (!pdf.getCurrentAccessPermission().canExtractContent()) {
                        throw new BusinessException(400, "此 PDF 不允许提取文本");
                    }
                    var stripper = new PDFTextStripper();
                    if (pdf.getNumberOfPages() > 150) throw new BusinessException(413, "请将 PDF 拆分至 150 页以内");
                    for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                        stripper.setStartPage(page);
                        stripper.setEndPage(page);
                        parts.add(stripper.getText(pdf));
                    }
                }
            } else if (name.endsWith(".pptx")) {
                try (var slides = new XMLSlideShow(new java.io.ByteArrayInputStream(bytes))) {
                    for (var slide : slides.getSlides()) {
                        var text = new StringBuilder();
                        appendShapes(slide.getShapes(), text);
                        parts.add(text.toString());
                    }
                } catch(IOException ex){
                    if(!String.valueOf(ex.getMessage()).contains("MAX_FILE_COUNT"))throw ex;
                    parts.clear();
                    parts.addAll(SlideText.read(bytes));
                }
            } else {
                unit = "段";
                String text;
                if (name.endsWith(".docx")) {
                    try (var doc = new XWPFDocument(new java.io.ByteArrayInputStream(bytes));
                         var extractor = new XWPFWordExtractor(doc)) {
                        text = extractor.getText();
                    }
                } else if (name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".py") || name.endsWith(".csv")) {
                    text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                    if (text.indexOf(0) >= 0) throw new BusinessException(400, "文本文件需要 UTF-8 编码");
                } else {
                    throw new BusinessException(400, "请使用 PPTX、PDF、DOCX 或 UTF-8 编码的 TXT、MD 文件");
                }
                text.lines().filter(line -> !line.isBlank()).forEach(parts::add);
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new BusinessException(400, "材料解析失败，请检查格式、文件完整性和文本编码");
        }
        if (preserveSlideLines && name.endsWith(".pptx")) {
            parts.replaceAll(page -> page.lines().map(MaterialText::normalize).filter(line -> !line.isBlank())
                    .collect(java.util.stream.Collectors.joining("\n")));
        } else parts.replaceAll(MaterialText::normalize);
        if (parts.stream().allMatch(String::isBlank)) {
            throw new BusinessException(400, "没有读到可提取的正文，扫描件请先进行文字识别");
        }
        var material = new MaterialText(List.copyOf(parts), unit);
        if (material.context().length() > 240000) {
            throw new BusinessException(413, "正文及定位标记超过 240000 字符，请按章节拆分后上传");
        }
        return material;
    }

    List<MaterialText> batches() {
        return batches(MAX_CHARS);
    }

    List<MaterialText> batches(int limit) {
        if (limit < MAX_CHARS || limit > 64000) throw new IllegalArgumentException("invalid batch size");
        if (context().length() <= limit) return List.of(this);
        var result = new ArrayList<MaterialText>();
        List<String> batch = new ArrayList<>();
        int start = 0, size = 0;
        for (int i = 0; i < fragments.size(); i++) {
            var part = fragments.get(i);
            if (size + part.length() + 20 > limit) {
                if (batch.stream().anyMatch(v -> !v.isBlank())) result.add(new MaterialText(batch, unit, start));
                batch = new ArrayList<>();
                size = 0;
                start = i;
            }
            while (part.length() > limit - 20) {
                int cut = limit - 20;
                if (Character.isHighSurrogate(part.charAt(cut - 1))) cut--;
                result.add(new MaterialText(List.of(part.substring(0, cut)), unit, i));
                part = part.substring(cut);
            }
            size += part.length() + 20;
            batch.add(part);
        }
        if (batch.stream().anyMatch(v -> !v.isBlank())) result.add(new MaterialText(batch, unit, start));
        if (result.size() > 16) throw new BusinessException(413, "材料分段过多，请按章节拆分");
        return result;
    }

    private static void appendShapes(List<XSLFShape> shapes, StringBuilder text) {
        for (var shape : shapes) {
            if (shape instanceof XSLFTextShape box) text.append(box.getText()).append('\n');
            if (shape instanceof XSLFGroupShape group) appendShapes(group.getShapes(), text);
            if (shape instanceof XSLFTable table) {
                for (var row : table.getRows()) {
                    for (var cell : row.getCells()) text.append(cell.getText()).append(' ');
                    text.append('\n');
                }
            }
        }
    }

    static String normalize(String text) {
        return text.replaceAll("(?U)\\s+", " ").strip();
    }

    String context() {
        var result = new StringBuilder();
        for (int i = 0; i < fragments.size(); i++) {
            if (!fragments.get(i).isBlank()) {
                result.append("[第").append(i + 1).append(unit).append("] ").append(fragments.get(i)).append('\n');
            }
        }
        return result.toString();
    }

    String verify(int index, String quote) {
        if (index < 1 || index > fragments.size() || quote.isBlank() || quote.length() > 180
                || !fragments.get(index - 1).contains(quote)) {
            throw new BusinessException(422, "模型引用与材料原文不符，未导入图谱");
        }
        return "第" + (index + offset) + unit;
    }
}
