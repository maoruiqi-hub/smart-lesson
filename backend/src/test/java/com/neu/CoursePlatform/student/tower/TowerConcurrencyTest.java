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

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:tower_race;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "spring.sql.init.schema-locations=classpath:profile-projection-chain-schema.sql,classpath:migration-t62-a.sql",
    "app.performance-indexes.enabled=false"})
class TowerConcurrencyTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.neu.CoursePlatform.agentic.AgenticClient client;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired BattleService service;

    private JsonNode send(String op, ObjectNode body) throws Exception {
        return json.valueToTree(service.apply("7701","1","R7",op,json.treeToValue(body,BattleService.Action.class)));
    }

    private JsonNode race(String op, ObjectNode body, boolean sameKey) throws Exception {
        var start=new CyclicBarrier(2);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var calls=new ArrayList<Future<JsonNode>>();
            for (int i=0;i<2;i++) {
                var copy=body.deepCopy();
                if (i==1 && !sameKey) copy.put("actionId","other"+body.path("actionId").asText());
                calls.add(pool.submit(()->{
                    start.await(5,TimeUnit.SECONDS);
                    try { return send(op,copy); }
                    catch (ResponseStatusException conflict) {
                        assertThat(conflict.getStatusCode().value()).isEqualTo(409);
                        return null;
                    }
                }));
            }
            var results=new ArrayList<JsonNode>();
            for(var call:calls) results.add(call.get(10,TimeUnit.SECONDS));
            results.removeIf(Objects::isNull);
            assertThat(results).hasSize(sameKey?2:1);
            if (sameKey) assertThat(results.get(1)).isEqualTo(results.get(0));
            return results.get(0);
        } finally { pool.shutdownNow(); }
    }

    @Test @Sql({"/tower-d5.sql","/tower-d6.sql"})
    void twoTabsCannotSpendOrSettleTwice() throws Exception {
        var release = new CountDownLatch(1);
        org.mockito.Mockito.when(client.isConfiguredForRealAi()).thenReturn(true);
        org.mockito.Mockito.when(client.invoke(org.mockito.ArgumentMatchers.eq("tower-diagnosis-report"),
                org.mockito.ArgumentMatchers.any())).thenAnswer(call->{
            release.await(8,TimeUnit.SECONDS);
            throw new IllegalStateException("simulated upstream failure");
        });
        db.update("insert into student(student_no,name) values ('7701','D7')");
        var buy=json.createObjectNode().put("actionId","buy").put("nodeId","S").put("revision",1).put("choice","strong");
        var bag=race("actions",buy,false);
        assertThat(bag.get("coins").asInt()).isEqualTo(35);
        assertThat(bag.get("shields").size()).isOne();
        var rest=buy.deepCopy().put("actionId","rest").put("nodeId","R").put("revision",2).put("choice","rest");
        assertThat(race("actions",rest,true).get("life").asInt()).isEqualTo(70);
        var b=send("event",rest.deepCopy().put("actionId","begin").put("nodeId","N3").put("revision",3).put("choice","rush"));
        int i=0;
        for (String answer:List.of("A","AC","C","A","C","AD")) {
            var turn=json.createObjectNode().put("actionId","turn"+(++i)).put("nodeId","N4").put("turnIndex",i)
                .put("revision",b.get("revision").asLong()).put("evaluationId",b.get("evaluationId").asText())
                .put("packId",b.get("packId").asText()).put("questionId",b.at("/question/questionId").asText());
            if (answer.length()==1) turn.put("studentAnswer",answer);
            else turn.putArray("studentAnswer").add("A").add(answer.substring(1));
            if (i==1) turn.put("shieldItemId",bag.get("shields").fieldNames().next());
            b=race("turns",turn,i%2==0);
        }
        var id=b.get("evaluationId").asText();
        var pending=json.valueToTree(service.report("7701","1","R7",id));
        assertThat(pending.at("/ai/status").asText()).isEqualTo("pending");
        release.countDown();
        org.awaitility.Awaitility.await().atMost(6,TimeUnit.SECONDS).untilAsserted(()->{
            var failed=json.valueToTree(service.report("7701","1","R7",id));
            assertThat(failed.at("/ai/status").asText()).isEqualTo("failed");
            assertThat(failed.get("turns").size()).isEqualTo(6);
        });
        org.mockito.Mockito.verify(client,org.mockito.Mockito.times(1)).invoke(
                org.mockito.ArgumentMatchers.eq("tower-diagnosis-report"),org.mockito.ArgumentMatchers.any());
        assertThat(b.get("shields").size()).isZero();
        assertThat(b.get("stamina").asInt()).isEqualTo(30);
        assertThat(b.get("coins").asInt()).isEqualTo(65);
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence",Integer.class)).isEqualTo(6);
        assertThat(db.queryForObject("select count(*) from tower_v2_action where turn_index=6",Integer.class)).isOne();
    }
}
