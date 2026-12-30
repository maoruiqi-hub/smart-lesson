package com.smartcourse.backend.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.ClassroomChecks.*;

class JoinEvidenceTest {
    Mark mark(int total,List<Integer> rows){
        var d=new Draft(1L,"lesson",1,null,"JOIN",List.of(1,0,2),List.of(0,3,0,1));
        var p=new Preview("",d,"",1L,"","",exercise("JOIN",d.first()),exercise("JOIN",d.retest()),true);
        return evaluate(new Answer(1L,"FIRST",total,"SURE",false,rows),p);
    }
    @Test void equalTotalsDoNotProveEqualReasoning(){
        assertThat(mark(3,List.of(1,0,2)).evidence()).isEqualTo("漏留未匹配行");
        assertThat(mark(3,List.of(1,1,1)).evidence()).isEqualTo("漏展开重复匹配");
        assertThat(mark(4,List.of(2,1,1)).correct()).isFalse();
        assertThat(mark(4,List.of(1,0,2)).evidence()).isEqualTo("合计与逐行不符");
        assertThat(mark(4,List.of(1,1,2)).correct()).isTrue();
        assertThatThrownBy(()->mark(4,null)).hasMessageContaining("过程");
        assertThatThrownBy(()->mark(4,List.of(4))).hasMessageContaining("每个左表行");
    }
}
