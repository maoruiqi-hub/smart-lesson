package com.smartcourse.backend.service;

import com.smartcourse.backend.controller.ExamPaperController;
import com.smartcourse.backend.controller.QuestionController;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.repository.CourseChapterRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ActiveProfiles("test")
@SpringBootTest(properties="smart-course.catalog-editors=91")
@Transactional
class PublicPaperPersistenceTest {
    @MockitoBean AiRouter router;
    @Autowired ExamPaperController papers;
    @Autowired QuestionController questions;
    @Autowired PythonCourseService course;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeGraphService graph;
    @Autowired QuestionRepository bank;
    @Autowired EntityManager em;

    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void onlyRankingIsStubbedAndScopeIsRecheckedBeforeSaving(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
            91L,null,List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        String auth="Bearer user-91";
        var form=new KnowledgeGraphService.Form();
        form.nodeName="公共题测试点";
        form.catalogNodeId=chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).get(0).getId();
        var tags=List.of(graph.save(null,form).getId());
        var ids=new ArrayList<Long>();
        for(int i=1;i<=5;i++){
            var q=questions.createQuestion(auth,new CreateQuestionRequest(null,null,"SINGLE","验算 "+i,
                List.of("甲","乙"),"A",null,"MEDIUM",BigDecimal.TEN,null,null,tags,91L)).getData();
            q.setBankCode("TEST"+i);
            q.setCreatedBy(92L);
            bank.save(q);
            ids.add(q.getId());
        }
        em.flush();em.clear();
        var request=new HashMap<String,Object>();
        request.put("knowledgeNodeIds",tags);
        request.put("questionTypeCounts",Map.of("single",5));
        request.put("difficultyRatios",Map.of("medium",1));
        request.put("totalScore",25);
        request.put("durationMinutes",20);
        assertThatThrownBy(()->papers.generateAiPaper(auth,request)).hasMessageContaining("不足");
        verify(router,never()).generate(eq(AiScene.PAPER),anyString(),anyString());
        request.put("includePublic",true);
        String order="{\"order\":"+ids+"}";
        when(router.generate(eq(AiScene.PAPER),anyString(),anyString())).thenReturn(order).thenAnswer(call->{
            var q=bank.findById(ids.get(0)).orElseThrow();
            q.setBankCode(null);
            em.flush();
            return order;
        });
        var paper=papers.generateAiPaper(auth,request).getData();
        em.flush();em.clear();
        var coverage=papers.coverage(paper.getId()).getData();
        assertThat(coverage.totalScore()).isEqualByComparingTo("25");
        assertThat(coverage.hasSnapshot()).isTrue();
        assertThat(coverage.questions()).extracting(PaperKnowledgeService.QuestionCoverage::questionId)
            .containsExactlyInAnyOrderElementsOf(ids);
        assertThatThrownBy(()->papers.generateAiPaper(auth,request)).hasMessageContaining("不足");
    }
}
