package com.neu.CoursePlatform.student.study;

import com.neu.CoursePlatform.ai.ExternalAiClient;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.student.StudentStudySchema;
import com.neu.CoursePlatform.student.tower.TowerRoutes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:study_goal;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "spring.sql.init.data-locations=classpath:study-demo.sql,classpath:second-course-demo.sql",
    "T62_CURRICULUM_URL=","app.performance-indexes.enabled=false"})
@AutoConfigureMockMvc
class StudyGoalTest {
    @DynamicPropertySource static void schema(DynamicPropertyRegistry props) throws Exception {
        StudentStudySchema.register(props);
    }
    @MockitoBean ExternalAiClient ai;
    @MockitoBean TowerRoutes routes;
    @Autowired StudyGoalService goals;
    @Autowired StudyService study;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;

    private StudyGoalService.Change change(long version) {
        return new StudyGoalService.Change("1","custom","我想强化切片",version,false);
    }
    @Test
    void namedTopicsKeepTheirOrderAndExcludeUnrelatedModelChoices() throws Exception {
        var graph = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
                {"nodes":[{"kpId":"a","name":"排序与键函数","chapter":"算法应用"},
                          {"kpId":"b","name":"二分查找","chapter":"算法应用"},
                          {"kpId":"c","name":"字符串处理"}, {"kpId":"d","name":"索引"}],
                 "edges":[{"from":"d","to":"b"},{"from":"c","to":"d"}]}
                """);
        var ids = List.of("a", "c", "b", "d");
        assertThat(GoalStore.focused(graph, "面试练二分查找和排序", ids)).containsExactly("b", "a", "d");
        assertThat(GoalStore.focused(graph, "复习算法应用", ids)).containsExactly("a", "b", "d");
        assertThat(GoalStore.focused(graph, "二分查找", List.of("c"))).isEmpty();
        assertThat(GoalStore.focused(graph, "准备面试", ids)).isEqualTo(ids);
    }

    @Test
    void coachingUsesOnlyTheSignedInStudentsCourseAndFallsBackIfNeeded() throws Exception {
        String path = "/api/student/study/ability-advice?courseCode=1&abilityId=";
        var user = new Student();
        user.setStudentNo("7701");
        var session = new MockHttpSession();
        session.setAttribute("student", user);
        mvc.perform(get(path + "201")).andExpect(status().isUnauthorized());
        mvc.perform(get(path + "999").session(session)).andExpect(status().isNotFound());
        when(ai.complete(anyString(), anyString())).thenReturn(Optional.of("B"),
                Optional.of("列表切片 a[1:3] 等于 a[1] + a[2]"),
                Optional.of("访问 https://invalid.example 查看列表切片"));
        mvc.perform(get(path + "201").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpId").value("102")).andExpect(jsonPath("$.data.source").value("ai"))
                .andExpect(jsonPath("$.data.strategy", org.hamcrest.Matchers.containsString("临界值")));
        mvc.perform(get(path + "201").session(session)).andExpect(jsonPath("$.data.source").value("rule"))
                .andExpect(jsonPath("$.data.strategy", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("a[1]"))));
        mvc.perform(get(path + "201").session(session)).andExpect(jsonPath("$.data.source").value("rule"));
        verify(ai, times(3)).complete(anyString(), argThat(input -> !input.contains("7701") && input.contains("列表切片")));
    }

    @Test
    void selfCheckComesFromOneCourseLineOnly() {
        assertThat(AbilityCoach.challenge("说明\r\n易错点：包含起点\r\n自测：终点向后移动一位会怎样？\r\n后续材料"))
                .isEqualTo("终点向后移动一位会怎样？");
        assertThat(AbilityCoach.challenge("普通讲义")).isEmpty();
    }

    @Test @Sql("/migration-t62-b.sql")
    void saveFallbackConcurrentUpdateAndRollback() throws Exception {
        String path="/api/student/study/goal";
        String body="""
            {"courseCode":"1","preset":"custom","text":"切片","version":0}
            """;
        var user=new Student();
        user.setStudentNo("7701");
        var session=new MockHttpSession();
        session.setAttribute("student",user);
        mvc.perform(put(path).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        when(routes.reorder(anyString(),anyString(),anyList())).thenReturn("ok");
        when(ai.complete(anyString(),anyString())).thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY,"导师暂时无法回复"));
        mvc.perform(put(path).session(session).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.goal.source").value("rule"))
                .andExpect(jsonPath("$.data.goal.recommended[0]").value("102"))
                .andExpect(jsonPath("$.data.goal.recommended[1]").value("101"));
        mvc.perform(put(path).session(session).contentType("application/json").content(body)).andExpect(status().isConflict());
        assertThat(study.snapshot("7702","1").at("/goal/version").asLong()).isZero();
        assertThat(study.snapshot("7701","2").at("/goal/version").asLong()).isZero();
        doReturn(Optional.of("bad-json"),Optional.of("[99999]"),Optional.empty()).when(ai).complete(anyString(),anyString());
        for(long i=1;i<=3;i++) {
            var saved=(GoalStore.Goal)goals.save("7701",change(i)).get("goal");
            assertThat(saved.source()).isEqualTo("rule");
            assertThat(saved.recommended()).contains("102");
        }
        var start=new CyclicBarrier(2);
        doAnswer(call->{
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat((String)call.getArgument(1)).doesNotContain("7701","mastery");
            start.await(10,TimeUnit.SECONDS);
            return Optional.of("[101,101,999]");
        }).when(ai).complete(anyString(),anyString());
        var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> save=()->{
                try {goals.save("7701",change(4));return 200;}
                catch (StudySupport.Problem conflict) {return conflict.code;}
            };
            var one=pool.submit(save);
            var two=pool.submit(save);
            assertThat(List.of(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        } finally { pool.shutdownNow(); }
        var saved=study.snapshot("7701","1").path("goal");
        assertThat(saved.path("source").asText()).isEqualTo("ai");
        assertThat(saved.path("recommended").size()).isOne();
        assertThat(saved.at("/recommended/0").asText()).isEqualTo("101");
        var clear=new StudyGoalService.Change("1",null,null,5L,true);
        doThrow(new IllegalStateException("rollback")).when(routes).reorder(anyString(),anyString(),anyList());
        assertThatThrownBy(()->goals.save("7701",clear)).isInstanceOf(IllegalStateException.class);
        assertThat(study.snapshot("7701","1").path("goal")).isEqualTo(saved);
        doReturn("ok").when(routes).reorder(anyString(),anyString(),anyList());
        goals.save("7701",clear);
        assertThat(study.snapshot("7701","1").at("/goal/recommended").isEmpty()).isTrue();
        assertThat(db.queryForObject("select count(*) from t62_student_goal",Integer.class)).isOne();
    }
}
