package com.smartcourse.backend.service;

import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.*;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.service.GradebookService.*;

public final class GradeWorkbook {
    private GradeWorkbook() {}
    private static final Map<String,String> LABELS=Map.ofEntries(
        Map.entry("UPCOMING","未开始"),Map.entry("NOT_SUBMITTED","未提交"),Map.entry("IN_PROGRESS","作答中"),
        Map.entry("PENDING","待批改"),Map.entry("READY","待发布"),Map.entry("PUBLISHED","已发布"),
        Map.entry("CORRECTED","已更正"),Map.entry("ABSENT","缺考"),Map.entry("MISSING","未提交"),
        Map.entry("EXEMPT","免计入"),Map.entry("UNKNOWN","暂无成绩"));

    static void row(Sheet sheet,CellStyle style,Object... values) {
        var line=sheet.createRow(sheet.getPhysicalNumberOfRows());
        for(int i=0;i<values.length;i++) {
            var cell=line.createCell(i);
            if(style!=null) cell.setCellStyle(style);
            if(values[i] instanceof Number n) cell.setCellValue(n.doubleValue());
            else if(values[i]!=null) cell.setCellValue(values[i].toString());
        }
    }
    private static void item(Sheet sheet,Book book,Student s,Entry r) {
        row(sheet,null,s.studentNo(),s.name(),book.className(),r.taskTitle(),r.component(),r.score(),r.totalScore(),
                r.percent(),LABELS.get(r.status()),r.published()?"已发布":"未发布",r.counted()?"是":"否",
                r.submittedAt(),r.publishedAt(),r.comment());
    }
    public static ResponseEntity<byte[]> download(Book book,Filter f) {
        boolean detail=f.studentId()!=null || f.taskId()!=null;
        String title=f.taskId()!=null ? book.tasks().stream().filter(t->t.taskId().equals(f.taskId()))
                .map(Task::taskTitle).findFirst().orElse("任务成绩") : f.studentId()==null?"综合成绩":"个人成绩明细";
        try(var wb=new XSSFWorkbook();var out=new ByteArrayOutputStream()) {
            var sheet=wb.createSheet(detail?"成绩明细":"综合成绩");
            var style=wb.createCellStyle();
            var font=wb.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            style.setFont(font);
            style.setFillForegroundColor(IndexedColors.TEAL.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            if(detail) {
                row(sheet,style,"学号","姓名","教学班","任务","组成","得分","满分","百分制","状态","发布","计入","提交时间","发布时间","评语");
                for(Student student:book.students()) {
                    if(student.records()!=null) for(var r:student.records()) item(sheet,book,student,r);
                    else if(student.record()!=null) item(sheet,book,student,student.record());
                }
            } else {
                List<String> heading=new ArrayList<>(List.of("学号","姓名","教学班","学期"));
                book.weights().forEach(w->heading.add(w.label()+"（"+w.value()+"%）"));
                heading.addAll(List.of("阶段成绩","已完成权重（%）","最终成绩","核算状态"));
                row(sheet,style,heading.toArray());
                for(Student s:book.students()) {
                    List<Object> v=new ArrayList<>(Arrays.asList(s.studentNo(),s.name(),book.className(),book.semester()));
                    s.components().forEach(w->v.add(w.percent()));
                    v.addAll(Arrays.asList(s.stageScore(),s.completedWeight(),s.finalScore(),
                            s.finalScore()!=null?"已核算":s.stageScore()==null?"暂无成绩":"未完成最终核算"));
                    row(sheet,null,v.toArray());
                }
            }
            sheet.createFreezePane(2,1);
            for(int i=0;i<sheet.getRow(0).getLastCellNum();i++) sheet.setColumnWidth(i,(i==3 || i>=11?34:21)*256);
            wb.write(out);
            String filename=book.className()+"-"+book.classId()+"-"+title+(f.studentId()==null?"":"-"+f.studentId())+".xlsx";
            return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header("Content-Disposition","attachment; filename*=UTF-8''"+URLEncoder.encode(filename,StandardCharsets.UTF_8).replace("+","%20"))
                .body(out.toByteArray());
        } catch(IOException e) { throw new BusinessException(500,"成绩导出失败"); }
    }
}
