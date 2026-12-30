package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class QuestionBankIntegrationTest {
    @Autowired PythonKnowledgeInitializer knowledge;
    @Autowired PythonCourseService course;
    @Autowired QuestionBankService bank;
    @Autowired QuestionRepository questions;
    @Autowired QuestionKnowledgeRepository links;
    @Autowired KnowledgeBindingService bindings;
    @Autowired EntityManager em;

    private void login(long teacher) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                teacher,null,List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
    }

    @BeforeEach
    void setup() {
        login(91L);
        knowledge.initialize();
    }

    @AfterEach
    void logout() { SecurityContextHolder.clearContext(); }

    @Test
    void courseBankIsCompleteIdempotentAndSharedReadOnly() {
        assertThat(bank.initialize().added()).isEqualTo(300);
        long count=links.count();
        em.flush();
        em.clear();
        assertThat(bank.initialize()).isEqualTo(new QuestionBankService.BankResult(0,300));
        assertThat(links.count()).isEqualTo(count);
        var all=questions.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(course.courseId());
        assertThat(all).hasSize(300).allMatch(q->q.getCreatedBy()==null && QuestionRules.usable(q));
        assertThat(all.stream().collect(Collectors.groupingBy(Question::getQuestionType,Collectors.counting())))
                .isEqualTo(Map.of("SINGLE",100L,"MULTIPLE",50L,"JUDGE",50L,"FILL",60L,"SHORT",40L));
        assertThat(all.stream().collect(Collectors.groupingBy(Question::getDifficulty,Collectors.counting())))
                .isEqualTo(Map.of("EASY",120L,"MEDIUM",120L,"HARD",60L));
        bindings.displayQuestions(all);
        assertThat(all).allMatch(q -> !q.getValidKnowledgeNodeIds().isEmpty());
        assertThat(all.stream().flatMap(q->q.getValidKnowledgeNodeIds().stream()).distinct()).hasSize(120);
        var base=all.get(0);
        login(92L);
        var personal=bank.copy(base.getId());
        assertThat(personal.getCreatedBy()).isEqualTo(92L);
        assertThat(personal.getBankCode()).isNull();
        var page = org.springframework.data.domain.PageRequest.of(0, 10);
        var mine = questions.pageForTeacher(92L, base.getCourseId(), java.util.Set.of(), page);
        assertThat(mine.getContent()).hasSize(10);
        assertThat(mine.getContent().get(0).getId()).isEqualTo(personal.getId());
        assertThat(mine.getTotalElements()).isEqualTo(301);
        assertThat(questions.pageForTeacher(93L, base.getCourseId(), java.util.Set.of(), page)
                .getTotalElements()).isEqualTo(300);
        assertThat(personal.getKnowledgeNodeIds()).isEqualTo(base.getKnowledgeNodeIds());
        assertThatThrownBy(() -> bank.update(new QuestionBankService.Batch(List.of(base.getId()),null,"DISABLED")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(bank::initialize).isInstanceOf(BusinessException.class);
        login(91L);
        assertThatThrownBy(() -> bank.export(List.of(personal.getId()))).isInstanceOf(BusinessException.class);
    }

    @Test
    void spreadsheetPreviewNeverWritesAndConfirmationRechecksAllCodes() {
        var valid=List.of("SINGLE","PY-3","for i in range(2):\n    print(\"a,b\", i)",
                "两行","三行","","","","","A","检查范围","EASY","3.25","PY-03-08,PY-03-10","","");
        var invalid=new ArrayList<>(valid);
        invalid.set(13,"PY-03-99");
        var multi=new ArrayList<>(valid);
        multi.set(9,"AB");
        var file=new MockMultipartFile("file","questions.xlsx","application/octet-stream",
                QuestionWorkbook.write(List.of(valid,invalid,multi,valid)));
        long original=questions.count();
        var preview=bank.upload(file,false);
        assertThat(preview.valid()).isOne();
        assertThat(preview.rows().get(1).row()).isEqualTo(3);
        assertThat(preview.rows().get(1).errors().get(0)).contains("PY-03-99");
        assertThat(preview.rows().get(2).errors().get(0)).contains("单选");
        assertThat(preview.rows().get(3).errors().get(0)).contains("重复");
        assertThat(questions.count()).isEqualTo(original);
        assertThat(bank.upload(file,true).imported()).isOne();
        em.flush();
        em.clear();
        assertThat(bank.upload(file,true).imported()).isZero();
        var q=questions.findByCreatedByAndDeletedFalse(91L).stream()
                .filter(t->t.getStem().equals(valid.get(2))).findFirst().orElseThrow();
        var excel=new MockMultipartFile("file","export.xlsx","application/octet-stream",bank.export(List.of(q.getId())));
        assertThat(QuestionWorkbook.read(excel).get(0).values()).isEqualTo(valid);
        login(92L);
        assertThat(bank.upload(excel,true).imported()).isOne();
    }

    @Test
    void invalidWorkbookDoesNotPretendSuccess() {
        assertThatThrownBy(()->bank.upload(new MockMultipartFile("file","bad.xlsx","application/octet-stream",new byte[]{1,2}),true))
                .isInstanceOf(BusinessException.class).hasMessageContaining("工作簿");
    }
}
