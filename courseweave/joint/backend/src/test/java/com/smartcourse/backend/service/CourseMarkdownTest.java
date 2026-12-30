package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.KnowledgeNode;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.LessonExtraction.*;

class CourseMarkdownTest {
    private static List<Source> paragraphs(String... lines){
        return IntStream.range(0,lines.length).mapToObj(i->new Source("第"+(i+1)+"段",lines[i])).toList();
    }
    private static KnowledgeNode node(long id,String name){
        var n=new KnowledgeNode();n.setId(id);n.setNodeName(name);return n;
    }
    @Test void onlyConnectExplicitUniqueEndpointsAndKeepCodeLocation(){
        var parts=paragraphs("# 正数计数","## 比较运算符","先修关系：比较运算符 → 正数计数",
            "先修关系:比较运算符 -> 正数计数","先修关系：正数计数 → 正数计数","先修关系：缺失 → 正数计数",
            "```python","label = \"df.groupby('zone')\"","# 数据分组","count = 0","for t in temperatures:",
            "count += 1 # 数据分组","```","下周再讲数据分组");
        var nodes=List.of(node(1,"数据分组"),node(2,"比较运算符"),node(3,"for循环"),node(4,"循环中的累加器"));
        var preview=new LessonExtraction(null,null,null).propose(new TeachingWorkspace.Snapshot(1,nodes,List.of()),
            "lesson.md",parts,false,"","auto");
        assertThat(preview.nodes()).extracting(Candidate::name).containsExactly("比较运算符","for循环","循环中的累加器","正数计数");
        assertThat(preview.edges()).containsExactly(new Link("N2","K3","PREREQUISITE"));
        assertThat(preview.nodes().get(1).evidence().location()).isEqualTo("第11段");
        assertThat(preview.nodes().get(2).evidence().text()).isEqualTo("count += 1 # 数据分组");
    }
    @Test void noImplicitEdgesOrArbitraryTitlesFromLaterFenceBatch(){
        var parts=paragraphs("# 甲","~~~py","n = 0","先修关系：甲 → 乙","~~~","## 乙","~~~text","df.groupby(x)","~~~");
        var md=new CourseMarkdown("unit.md",parts);
        var snap=new TeachingWorkspace.Snapshot(1,List.of(node(1,"数据分组")),List.of());
        var lesson=new LessonExtraction(null,null,null).propose(snap,"unit.md",parts.subList(2,parts.size()),false,"","auto",md);
        assertThat(lesson.nodes()).extracting(Candidate::name).containsExactly("乙");
        assertThat(lesson.edges()).isEmpty();
    }
    @Test void supportsListBlockquoteAndChainedPrerequisites(){
        var parts=paragraphs("# 变量赋值","# 条件判断","# 循环累加",
            "- 先修关系：变量赋值 → 条件判断 → 循环累加",
            "> 先修关系：条件判断 -> 循环累加",
            "> - 先修关系：变量赋值 → ");
        var snap=new TeachingWorkspace.Snapshot(1,List.of(),List.of());
        var preview=new LessonExtraction(null,null,null).propose(snap,"chain.md",parts,false,"","auto");
        assertThat(preview.nodes()).extracting(Candidate::name).containsExactly("变量赋值","条件判断","循环累加");
        assertThat(preview.edges()).containsExactly(
            new Link("K0","K1","PREREQUISITE"),
            new Link("K1","K2","PREREQUISITE"));
    }
    @Test void unclosedFenceRecoversAtNextHeadingWithoutSwallowingProse(){
        var parts=paragraphs("# 第一节","```python","count = 0","for x in data:","## 第二节",
            "本节讲解左连接保留左表行。","```python","y = 1","# 数据分组","```");
        var nodes=List.of(node(1,"左连接"),node(2,"数据分组"),node(3,"for循环"));
        var preview=new LessonExtraction(null,null,null).propose(new TeachingWorkspace.Snapshot(1,nodes,List.of()),
            "unclosed.md",parts,false,"","auto");
        assertThat(preview.nodes()).extracting(Candidate::name).contains("for循环","左连接","第一节","第二节")
            .doesNotContain("数据分组");
    }
}
