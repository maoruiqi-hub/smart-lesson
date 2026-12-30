package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.LessonExtraction.*;
import com.smartcourse.backend.entity.KnowledgeNode;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import java.io.ByteArrayOutputStream;

class TeachingEvidenceTest {
    private KnowledgeNode node(String name){
        var n=new KnowledgeNode();
        n.setId(1L);
        n.setNodeName(name);
        return n;
    }

    @Test void preferBodyAndRecognizeWholeApiNames(){
        var hits=matches(List.of(new Source("第1段","目录 左连接"),
            new Source("第2段","下周才讲左连接和for循环，本讲不涉及数据分组与异常处理"),
            new Source("第3段","mygroupby(x)"),
            new Source("第4段","左连接保留左表行。"),
            new Source("第5段","df.merge(b, how='left')")),
            List.of(node("左连接"),node("数据分组"),node("try与except"),node("for循环")));
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).evidence().location()).isEqualTo("第4段");
        assertThat(hits.get(0).alternatives().get(0).location()).isEqualTo("第5段");
        var names=List.of("数据分组","缺失值处理","数据排序","数组创建","数组形状变换","while循环","try与except","聚合运算");
        assertThat(matches(List.of(new Source("第1页","df.dropna().groupby('a').agg('sum').sort_values('a')\nnp.arange(6).reshape(2,3)\nwhile x:\ntry:")),
            names.stream().map(this::node).toList())).extracting(Suggestion::name).containsExactlyElementsOf(names);
    }

    @Test void shortCodeAndNegativeHeadingsAreNotNewConcepts(){
        var engine=new LessonExtraction(null,null,null);
        var snap=new TeachingWorkspace.Snapshot(1,List.of(node("数据分组")),List.of());
        var preview=engine.propose(snap,"analysis.py",List.of(new Source("第1段","# 下周才讲左连接"),
            new Source("第2段","df.groupby('a')"),new Source("第3段","i = 0")),false,"","auto");
        assertThat(preview.nodes()).extracting(Candidate::name).containsExactly("数据分组");
    }

    MaterialText document(String format,String text)throws Exception{
        var bytes=new ByteArrayOutputStream();
        if(format.equals("docx")){
            try(var doc=new XWPFDocument()){
                doc.createParagraph().createRun().setText(text);
                doc.write(bytes);
            }
        }else if(format.equals("pptx")){
            try(var doc=new XMLSlideShow()){
                doc.createSlide().createTextBox().setText(text);
                doc.write(bytes);
            }
        }else bytes.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return MaterialText.parse("test."+format,bytes.toByteArray());
    }
    @Test void shortRevisionsAndAmbiguity()throws Exception{
        for(var ext:List.of("md","docx","py","pptx")){
            boolean code=ext.equals("pptx")||ext.equals("py");
            var a=document(ext,code?"df.merge(a, b, how='left')":"填充缺失值");
            var b=document(ext,code?"df.merge(a, b, how='left', on=['store','id'])":"填充 NaN 缺失值");
            assertThat(EditionComparison.compareText("a","b",a,b).changed()).as(ext).isOne();
        }
        var old=new MaterialText(List.of("填充缺失值"),"段");
        var next=new MaterialText(List.of("填充NaN缺失值","填充NAN缺失值"),"段");
        assertThat(EditionComparison.compareText("a","b",old,next).ambiguous()).isOne();
        var warnings=new HashSet<String>();
        EditionComparison.checkReferences(List.of(new Match(1,"缺失值处理",new Source("第1段","填充缺失值")),
            new Match(2,"另一个点",new Source("第1段","填充NAN缺失值"))),next,warnings);
        assertThat(String.join("",warnings)).contains("新版未找到原句","新版移至第2段");
    }

    @Test void flagsSuspectedCodeSymbolsWithoutDroppingOrFalseAlarmingConcepts(){
        assertThat(LessonExtraction.symbolWarning("计数器 count",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("变量（night_temp）",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("计数器 count",9L)).isNull();
        assertThat(LessonExtraction.symbolWarning("count",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("night_temp",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("rowCount",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("df.shape",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("count += 1",null)).contains("疑似代码符号");
        assertThat(LessonExtraction.symbolWarning("count",12L)).isNull();
        assertThat(LessonExtraction.symbolWarning("温室夜温",null)).isNull();
        assertThat(LessonExtraction.symbolWarning("for循环",null)).isNull();
        assertThat(LessonExtraction.symbolWarning("DataFrame",null)).isNull();
        assertThat(LessonExtraction.symbolWarning("Left Join",null)).isNull();
        assertThat(LessonExtraction.symbolWarning("pandas",null)).isNull();

        var parser=new AiKnowledgeGraphService(null,null,null,null,null);
        var engine=new LessonExtraction(null,parser,null){
            @Override String engine(boolean useAi,String requested){return "AI 提取";}
            @Override String model(String text,String eng){
                return "{\"nodes\":["
                    +"{\"code\":\"K1\",\"name\":\"温室夜温\",\"description\":\"夜间温度监测\",\"level\":0,\"parentCode\":null,\"difficulty\":\"基础\"},"
                    +"{\"code\":\"K2\",\"name\":\"count\",\"description\":\"计数变量\",\"level\":0,\"parentCode\":null,\"difficulty\":\"基础\"}"
                    +"],\"edges\":[]}";
            }
        };
        var parts=List.of(new Source("第1段","温室夜温统计使用 count 记录低温次数。"));
        var preview=engine.propose(new TeachingWorkspace.Snapshot(1,List.of(),List.of()),"greenhouse.md",parts,true,"","auto");
        assertThat(preview.nodes()).hasSize(2);
        assertThat(preview.nodes().get(0).warning()).isNull();
        assertThat(preview.nodes().get(1).name()).isEqualTo("count");
        assertThat(preview.nodes().get(1).warning()).contains("疑似代码符号");
    }
}
