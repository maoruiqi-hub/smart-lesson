package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

import com.neu.CoursePlatform.ai.ExternalAiClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:tower_tutor;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "spring.sql.init.schema-locations=classpath:profile-projection-chain-schema.sql,classpath:migration-t62-a.sql,classpath:migration-t62-b.sql",
    "app.performance-indexes.enabled=false"})
class TowerTutorTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean ExternalAiClient ai;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired TutorService tutor;
    @Autowired BattleService battles;

    private TutorService.Ask request(String id) {
        var b=battles.latest("R7");
        return new TutorService.Ask(id,b.revision,b.evaluationId,1,"q","提示一下");
    }

    private TutorService.Reply ask(TutorService.Ask a) {
        return tutor.ask("7701","1","R7","N4",a);
    }

    private void fixture(Battle b) throws Exception {
        db.update("update tower_v2_action set snapshot_json=? where run_id='R7' and revision=1",json.writeValueAsString(b));
    }

    @Test @Sql({"/tower-d5.sql","/tower-d6.sql"})
    void permissionsFailuresRaceAndReplay() throws Exception {
        db.update("insert into student(student_no,name) values ('7701','D7')");
        var b=battles.latest("R7");
        assertThat(b.tutorRewardedNodes).isEmpty();
        b.begin(new TowerPlanner.Room("N4","102","列表切片","elite",1,1,List.of(),false,null,"",null,2,20),
                List.of(new Battle.Card("q","single","题干秘密",Map.of("A","左","B","右"),List.of("A"),"102"),
                        new Battle.Card("next","single","后续题目",Map.of(),List.of(),"102")),false);
        fixture(b);
        var a=request("tutor1");
        assertThatThrownBy(()->tutor.ask("7702","1","R7","N4",a)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->ask(new TutorService.Ask("x",1L,b.evaluationId,1,"next","问"))).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(ai);
        when(ai.complete(anyString(),anyString())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(()->ask(a)).isInstanceOf(ResponseStatusException.class);
        assertThat(json.valueToTree(battles.latest("R7")).equals(json.valueToTree(b))).isTrue();
        doAnswer(call->{
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat((String)call.getArgument(1)).contains("列表切片","题干秘密","提示一下","左","右")
                    .doesNotContain("后续题目","key","7701");
            return Optional.of("正确答案是 A");
        }).when(ai).complete(anyString(),anyString());
        b.review=true;
        fixture(b);
        assertThat(ask(a).rewardDelta()).isZero();
        b.review=false;
        b.drill=true;
        b.phase="drill";
        fixture(b);
        assertThat(ask(a).reply()).doesNotContain("正确答案");
        assertThat(battles.latest("R7").revision).isOne();
        b.drill=false;
        b.phase="bonus";
        fixture(b);
        doAnswer(call->{
            b.phase="answering";
            b.revision++;
            fixture(b);
            return Optional.empty();
        }).when(ai).complete(anyString(),anyString());
        assertThatThrownBy(()->ask(a)).isInstanceOf(ResponseStatusException.class);
        b.revision=1;
        fixture(b);
        var barrier=new CyclicBarrier(2);
        doAnswer(call->{barrier.await(5,TimeUnit.SECONDS);return Optional.empty();}).when(ai).complete(anyString(),anyString());
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->ask(a));
            var second=pool.submit(()->ask(a));
            assertThat(first.get(10,TimeUnit.SECONDS).rewardDelta()+second.get(10,TimeUnit.SECONDS).rewardDelta()).isEqualTo(5);
        } finally { pool.shutdownNow(); }
        b.coins+=5;
        b.revision++;
        b.tutorRewardedNodes.add("N4");
        assertThat(json.valueToTree(battles.latest("R7")).equals(json.valueToTree(b))).isTrue();
        assertThat(ask(a).rewardDelta()).isZero();
        assertThat(ask(a).coins()).isEqualTo(b.coins);
        assertThatThrownBy(()->ask(request("tutor1"))).isInstanceOfSatisfying(ResponseStatusException.class,
                e->assertThat(e.getStatusCode().value()).isEqualTo(409));
        doReturn(Optional.empty()).when(ai).complete(anyString(),anyString());
        var repeat=ask(request("another"));
        assertThat(repeat.source()).isEqualTo("local");
        assertThat(repeat.rewardDelta()).isZero();
        assertThat(repeat.revision()).isEqualTo(2);
        var next=battles.latest("R7");
        next.nodeId="B";
        next.phase="bonus";
        next.evaluationId="second";
        db.update("update tower_v2_action set snapshot_json=? where run_id='R7' and revision=2",json.writeValueAsString(next));
        var bonus=tutor.ask("7701","1","R7","B",request("bonus"));
        assertThat(bonus.rewardDelta()).isEqualTo(5);
        assertThat(ask(a).coins()).isEqualTo(bonus.coins());
        assertThat(ask(a).revision()).isEqualTo(bonus.revision());
        next=battles.latest("R7");
        next.nodeId="N4";
        next.evaluationId="retry";
        next.phase="answering";
        db.update("update tower_v2_action set snapshot_json=? where run_id='R7' and revision=3",json.writeValueAsString(next));
        assertThat(ask(request("retry")).rewardDelta()).isZero();
        assertThat(db.queryForObject("select request_json from tower_v2_action where action_id='tutor1'",String.class))
                .doesNotContain("提示一下","题干秘密");
    }
}
