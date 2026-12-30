package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.io.*;
import java.math.BigDecimal;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.multipart.MultipartFile;

/** No formulas, macro execution or evaluation of imported code. The template and export share one schema. */
public final class QuestionWorkbook {
    static final List<String> HEADINGS = List.of("题目类型","所属章节编码","题干","选项A","选项B","选项C",
            "选项D","选项E","选项F","正确答案","答案解析或评分要点","难度","建议分值","知识点编码","编程语言","测试用例JSON");
    private static final int MAX_ROWS = 2000;
    private QuestionWorkbook() {}

    public record Input(int row, List<String> values, List<String> errors) {}

    static List<Input> read(MultipartFile file) {
        if (file.isEmpty() || file.getSize()>5*1024*1024 || file.getOriginalFilename()==null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
            throw new BusinessException(400,"请上传不超过 5 MB 的 .xlsx 文件");
        try (InputStream in=file.getInputStream(); var book=new XSSFWorkbook(in)) {
            if (book.getNumberOfSheets()==0 || book.isMacroEnabled()) throw new BusinessException(400,"工作簿无效或含宏");
            var sheet=book.getSheetAt(0);
            if (sheet.getLastRowNum()>MAX_ROWS) throw new BusinessException(400,"每批最多导入 2000 行");
            List<Input> result = new ArrayList<>();
            if (sheet.getRow(0)==null) throw new BusinessException(400,"缺少表头，请使用导入模板");
            for (Row source : sheet) {
                var values = new ArrayList<String>();
                var errors = new ArrayList<String>();
                if (source.getLastCellNum()>HEADINGS.size()) errors.add("存在模板以外的列");
                for (int i=0; i<HEADINGS.size(); ++i) {
                    Cell cell=source.getCell(i);
                    String text = cell==null ? "" : switch(cell.getCellType()) {
                        case STRING -> cell.getStringCellValue();
                        case NUMERIC -> BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
                        case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                        case BLANK -> "";
                        default -> {
                            errors.add(HEADINGS.get(i)+"不支持公式或错误值");
                            yield "";
                        }
                    };
                    values.add(text);
                }
                if (source.getRowNum()==0) {
                    if (!HEADINGS.equals(values) || !errors.isEmpty()) throw new BusinessException(400,"表头与模板不符，请保留第一行字段及顺序");
                } else if (!errors.isEmpty() || values.stream().anyMatch(t -> !t.isBlank())) {
                    result.add(new Input(source.getRowNum()+1,values,errors));
                }
            }
            if (result.isEmpty()) throw new BusinessException(400,"没有可导入的题目");
            return result;
        } catch (BusinessException ex) { throw ex; }
        catch (Exception ex) { throw new BusinessException(400,"工作簿解析失败，请检查格式、加密状态和文件内容"); }
    }

    public static byte[] write(List<List<String>> rows) {
        try (var book=new XSSFWorkbook(); var out=new ByteArrayOutputStream()) {
            Sheet sheet=book.createSheet("Python 题库");
            sheet.createFreezePane(3,1);
            CellStyle header=book.createCellStyle(), body=book.createCellStyle();
            header.setFillForegroundColor(IndexedColors.TEAL.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font bold=book.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(bold);
            body.setWrapText(true);
            body.setDataFormat(book.createDataFormat().getFormat("@"));
            body.setVerticalAlignment(VerticalAlignment.TOP);
            for (int i=0;i<HEADINGS.size();++i) {
                sheet.setColumnWidth(i,(i==2 || i==10 ? 55 : i==9 || i==13 ? 32 : 19)*256);
                sheet.setDefaultColumnStyle(i,body);
            }
            fill(sheet.createRow(0),HEADINGS,header,24);
            int index=0;
            for (var values : rows) fill(sheet.createRow(++index),values,body,80);
            Sheet instructions=book.createSheet("填写说明");
            instructions.setColumnWidth(0,110*256);
            List<String> help=List.of("从第一张工作表第 2 行填写。保留所有列和顺序，单元格使用文本，代码可直接换行。",
                    "题型填写 SINGLE、MULTIPLE、JUDGE、FILL、SHORT、CODING 或对应中文题型。难度填写 EASY、MEDIUM、HARD。",
                    "选项从 A 开始连续填写，单选填 A，多选填 AC 等字母组合，判断填对或错。",
                    "单空可直接填写文本。多空按顺序填二维数组，例如 [[\"for\"],[\"True\",\"真\"]]，内层是允许的等价答案。",
                    "简答题在正确答案列写参考答案，在解析列写评分要点。建议分值为正数，最多两位小数。",
                    "使用正式章节和知识点编码，多个知识点以英文逗号分开。不要填写公式，编程题的测试用例为 JSON。",
                    "导入创建个人题目，已可访问的同题干题目会提示重复。公共题需要编辑时请在题库中复制。");
            for (int i=0;i<help.size();i++) fill(instructions.createRow(i),List.of(help.get(i)),body,35);
            book.write(out);
            return out.toByteArray();
        } catch (IOException ex) { throw new BusinessException(500,"导出工作簿失败"); }
    }

    private static void fill(Row row, List<String> values, CellStyle style, int height) {
        row.setHeightInPoints(height);
        for (int i=0;i<values.size();i++) {
            String value=values.get(i);
            if (value!=null && value.length()>32767) throw new BusinessException(400,"题目字段超出 Excel 单元格长度");
            var cell=row.createCell(i,CellType.STRING);
            cell.setCellStyle(style);
            cell.setCellValue(value);
        }
    }
}
