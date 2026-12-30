package com.smartcourse.backend.service;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.*;
import com.smartcourse.backend.common.BusinessException;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.net.URLEncoder;
import java.time.*;
import static com.smartcourse.backend.service.VideoInsights.*;

public final class VideoWorkbook {
    private VideoWorkbook(){}
    static String time(long t){return t==0?"":Instant.ofEpochMilli(t).atZone(ZoneId.of("Asia/Shanghai")).toLocalDateTime().toString();}
    public static ResponseEntity<byte[]> write(String type,Overview overview,Detail detail,VideoCorrelation.Result analysis,String keyword){
        List<Object[]> rows=new ArrayList<>();
        String title;
        switch(type){
            case "videos"->{
                title="视频学习完成情况";
                rows.add(new Object[]{"视频","所属章节","时长（秒）","应学","已完成","学习中","未开始","完成率（%）","平均覆盖（%）","人均有效秒数"});
                for(var v:overview.videos()){
                    var a=v.asset();var s=v.stats();
                    if(keyword!=null&&!a.title().toLowerCase(Locale.ROOT).contains(keyword.trim().toLowerCase(Locale.ROOT)))continue;
                    rows.add(new Object[]{a.title(),a.chapter(),a.duration(),s.expected(),s.completed(),s.learning(),s.untouched(),s.completion(),s.average(),s.meanSeconds()});
                }
            }
            case "chapters"->{
                title="章节视频学习";
                rows.add(new Object[]{"章节","视频数量","已布置","覆盖率（%）","完成率（%）","有效播放（秒）","掌握度（%）"});
                for(var c:overview.chapters())rows.add(new Object[]{c.title(),c.videos(),c.assigned(),c.coverage(),c.completion(),c.seconds(),c.mastery()});
            }
            case "students"->{
                title="视频学习明细";
                rows.add(new Object[]{"学号","姓名","视频","覆盖率（%）","状态","有效秒数","已覆盖秒数","重复秒数","会话数","首次学习","最近学习"});
                for(var row:detail.rows()){
                    var p=row.progress();
                    rows.add(new Object[]{row.person().number(),row.person().name(),detail.video().asset().title(),p.percent(),
                       p.percent()==null?"未知":p.complete()?"已完成":p.covered()>0?"学习中":"未开始",p.seconds(),p.covered(),p.repeated(),p.sessions(),time(p.first()),time(p.last())});
                }
            }
            case "timeline"->{
                title="观看热力统计";
                rows.add(new Object[]{"视频","开始秒","结束秒","应学","观看人数","覆盖率（%）","重复观看人数","重复秒数","累计秒数","平均覆盖秒数"});
                for(var b:detail.timeline())rows.add(new Object[]{detail.video().asset().title(),b.start(),b.end(),b.expected(),b.viewers(),b.rate(),b.reviewers(),b.repeated(),b.content(),b.average()});
            }
            case "analysis"->{
                title="学习行为与考试成绩";
                rows.add(new Object[]{"学号","姓名","考试","统计截止","指标","指标值","覆盖率（%）","完成率（%）","有效秒数","重复秒数","复习次数","成绩（%）","题数","Pearson","Spearman"});
                for(var p:analysis.points())rows.add(new Object[]{p.person().number(),p.person().name(),analysis.exam(),time(analysis.until()),analysis.metric(),p.x(),
                  p.coverage(),p.completion(),p.seconds(),p.repeated(),p.reviews(),p.score(),p.questions(),analysis.stats().pearson(),analysis.stats().spearman()});
            }
            default->throw VideoCatalog.bad("未知导出类型");
        }
        try(var wb=new XSSFWorkbook();var out=new ByteArrayOutputStream()){
            var sheet=wb.createSheet(title);
            var style=wb.createCellStyle();var font=wb.createFont();
            font.setBold(true);font.setColor(IndexedColors.WHITE.getIndex());style.setFont(font);
            style.setFillForegroundColor(IndexedColors.TEAL.getIndex());style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            int index=0;
            for(var line:rows){
                var row=sheet.createRow(index++);
                for(int i=0;i<line.length;i++){
                    var c=row.createCell(i);Object value=line[i];
                    if(index==1){c.setCellStyle(style);sheet.setColumnWidth(i,(i<4||i>=9?29:19)*256);}
                    if(value instanceof Number n)c.setCellValue(n.doubleValue());
                    else if(value!=null)c.setCellValue(value.toString());
                }
            }
            sheet.createFreezePane(2,1);wb.write(out);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header("Content-Disposition","attachment; filename*=UTF-8''"+URLEncoder.encode(title+".xlsx",StandardCharsets.UTF_8)).body(out.toByteArray());
        }catch(IOException e){throw new BusinessException(500,"导出失败");}
    }
}
