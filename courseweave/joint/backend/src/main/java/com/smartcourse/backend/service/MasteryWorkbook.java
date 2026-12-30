package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class MasteryWorkbook {
    private MasteryWorkbook() {}

    public static byte[] write(KnowledgeMasteryService.Export data, boolean chapters) {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet(chapters ? "章节掌握度" : "知识点掌握度");
            var heading = book.createCellStyle();
            var bold = book.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            heading.setFont(bold);
            heading.setFillForegroundColor(IndexedColors.TEAL.getIndex());
            heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            heading.setWrapText(true);
            heading.setVerticalAlignment(VerticalAlignment.CENTER);
            var number = book.createCellStyle();
            number.setDataFormat(book.createDataFormat().getFormat("0.00%"));
            Row labels = sheet.createRow(0);
            labels.setHeightInPoints(56);
            labels.createCell(0).setCellValue("学号");
            labels.createCell(1).setCellValue("姓名");
            labels.createCell(2).setCellValue("教学班");
            int col = 3;
            for (var metric : data.metrics()) {
                String title = chapters ? metric.name() : metric.chapter()+"\n"+metric.name();
                labels.createCell(col++).setCellValue(title);
            }
            for (int i=0;i<col;++i) {
                sheet.setColumnWidth(i, 256 * (i==1 ? 14 : i==0 ? 20 : 26));
                labels.getCell(i).setCellStyle(heading);
            }
            sheet.createFreezePane(3,1);
            int index=1;
            for (var entry : data.rows()) {
                Row row = sheet.createRow(index++);
                // Explicit strings preserve leading zeroes. Spreadsheet formulas are never inferred from text.
                row.createCell(0,CellType.STRING).setCellValue(entry.student().number());
                row.createCell(1,CellType.STRING).setCellValue(entry.student().name());
                row.createCell(2,CellType.STRING).setCellValue(data.className());
                col=3;
                for (var metric : data.metrics()) {
                    var value = entry.cells().get(metric.id());
                    Cell cell = row.createCell(col++);
                    if (value == null) cell.setCellValue("暂无数据");
                    else {
                        cell.setCellValue(value.mastery().movePointLeft(2).doubleValue());
                        cell.setCellStyle(number);
                    }
                }
            }
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException(500,"无法生成掌握度工作簿，请稍后重试");
        }
    }
}
