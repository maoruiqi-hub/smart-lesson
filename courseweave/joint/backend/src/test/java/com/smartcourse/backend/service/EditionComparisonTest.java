package com.smartcourse.backend.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class EditionComparisonTest {
    private MaterialText pages(String... text){return new MaterialText(List.of(text),"页");}

    @Test void flagChangesBelowRecurringHeaders(){
        String x="01"+"abc".repeat(13),y="02"+"def".repeat(13),z="03"+"ghi".repeat(13);
        var result=EditionComparison.compareText("A","B",
            pages("旧版 "+x,"旧版 "+y+"原文","旧版 "+z),pages("新版 "+x,"新版 "+y+"追问","新版 "+z));
        assertThat(result.notice()).contains("旧版","新版");
        assertThat(result.unchanged()).isEqualTo(2);
        assertThat(result.changed()).isOne();
        assertThat(result.details().get(0).replacement()).contains("追问");
    }
    @Test void preservePageNumbersAndRejectTies(){
        var result=EditionComparison.compareText("A","B",pages("相同","移动","删除"),pages("移动","","相同","相同","新增"));
        assertThat(result.moved()).isOne();
        assertThat(result.ambiguous()).isOne();
        assertThat(result.missing()).isOne();
        assertThat(result.added()).isOne();
        assertThat(result.details().get(0).to()).isEmpty();
    }
    @Test void shortSlidesWithChangedHeaderStayReviewable(){
        var r=EditionComparison.compareText("a","b",
            pages("Python 数据分析 认识连接键","Python 数据分析 df.merge(a, b, how='left')","Python 数据分析 核对输出行数"),
            pages("Python 2026秋季 认识连接键","Python 2026秋季 df.merge(a, b, how='left', on=['store','id'])","Python 2026秋季 核对输出行数"));
        assertThat(r.changed()).isOne();
        assertThat(r.unchanged()).isEqualTo(2);
    }
}
