package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.KnowledgeNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.LessonExtraction.*;

class PythonTaggingTest {
    private static KnowledgeNode node(String name){
        var n=new KnowledgeNode();
        n.setId(1L);
        n.setNodeName(name);
        return n;
    }
    @Test void matchCallsWithoutTreatingStringsAndCommentsAsExecutedCode(){
        var nodes=List.of("数据分组","数据表连接","左连接","列表推导式","数组创建","JSON数据处理","散点图")
            .stream().map(PythonTaggingTest::node).toList();
        for(String code:List.of("msg = \"df.groupby('x')\"","mygroupby(x)","df = 1 # df.groupby('a')",
            "label = 'np.zeros(3)'","print('plt.scatter(x,y)')","note = '左连接'")){
            assertThat(matches(List.of(new Source("第1段",code)),nodes,"sample.py")).as(code).isEmpty();
        }
        for(String code:List.of("df.merge(b) # how='left'","df.merge(b, on='左连接')"))
            assertThat(matches(List.of(new Source("第1段",code)),nodes,"sample.py"))
                .extracting(Suggestion::name).containsExactly("数据表连接");
        var code="df.merge(b, how='left') # 下周再讲";
        var rows=matches(List.of(new Source("第1段",code),new Source("第2段","[x for x in values]"),
            new Source("第3段","json.loads(data)"),new Source("第4段","ax.scatter(x,y)")),nodes,"sample.py");
        assertThat(rows).extracting(Suggestion::name).containsExactly("数据表连接","左连接","列表推导式","JSON数据处理","散点图");
        assertThat(rows.get(1).evidence().text()).isEqualTo(code);
        assertThat(matches(List.of(new Source("第1段","下周再讲左连接，今天学习数据分组")),nodes))
            .extracting(Suggestion::name).containsExactly("数据分组");
    }
    @Test void ignoreMultilineExamplesAcrossParagraphs(){
        for(String q:List.of("\"\"\"", "'".repeat(3))){
            var parts=List.of(new Source("1",q+"example"),new Source("2","df.merge(b, how='left')"),
                new Source("3","# 左连接"),new Source("4",q+"; df.merge(b, how='left')"));
            var hits=matches(parts,List.of(node("左连接")),"test.py");
            assertThat(hits).singleElement().satisfies(hit->assertThat(hit.evidence().location()).isEqualTo("4"));
        }
    }
}
