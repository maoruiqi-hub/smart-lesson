package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.service.PythonCourseService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class GradeScopeIntegrationTest {
    @Autowired TeachingClassRepository classes;
    @Autowired LearningTaskRepository tasks;
    @Autowired ClassStudentRepository members;
    @Autowired GradeItemRepository grades;
    @Autowired PythonCourseService course;
    @Autowired TeacherGradeController teacher;
    @Autowired GradeController grade;
    @Autowired StudentController student;
    @Autowired InsightsController insights;

    @Test
    void externalInsightsStayInsideManagedClass() {
        Long own = createClass(8501, "秋季");
        Long other = createClass(8502, "秋季");
        publish(own, 8301, 80, "实验");
        em.flush();
        em.clear();
        login(8501, "TEACHER");
        assertThat(insights.overview(own).getData().classId()).isEqualTo(own);
        assertThatThrownBy(() -> insights.student(own, 8302L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> insights.overview(other)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> insights.videos(other)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> insights.association(other, 1L, "coverage")).isInstanceOf(BusinessException.class);
        login(8301, "STUDENT");
        assertThatThrownBy(() -> insights.student(own, 8301L)).isInstanceOf(BusinessException.class);
    }
    @Autowired EntityManager em;

    private void login(long id, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(id, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private Long createClass(long teacherId, String semester) {
        TeachingClass tc = new TeachingClass();
        tc.setTeacherId(teacherId);
        tc.setCourseId(course.courseId());
        tc.setClassName("实验班");
        tc.setSemester(semester);
        tc.setStatus("OPEN");
        tc.setCourseInfoJson("{}");
        return classes.save(tc).getId();
    }

    private void publish(Long id, long studentId, int score, String title) {
        ClassStudent membership = new ClassStudent();
        membership.setStudentId(studentId);
        membership.setClassId(id);
        membership.setStatus("ACTIVE");
        membership.setJoinedAt(LocalDateTime.now());
        members.save(membership);

        LearningTask task = new LearningTask();
        task.setCreatorId(classes.findById(id).orElseThrow().getTeacherId());
        task.setClassId(id);
        task.setTaskTitle(title);
        task.setTotalScore(BigDecimal.valueOf(100));
        task.setTaskType("HOMEWORK");
        task.setScoreComponent("作业");
        task.setAllowLateSubmit(false);
        task.setSubmitMethod("TEXT");
        task.setStatus("GRADED");
        tasks.save(task);

        GradeItem value = new GradeItem();
        value.setClassId(id);
        value.setStudentId(studentId);
        value.setTaskId(task.getId());
        value.setSourceType("HOMEWORK");
        value.setScore(BigDecimal.valueOf(score));
        value.setTotalScore(BigDecimal.valueOf(100));
        value.setWeight(BigDecimal.ONE);
        value.setGradedAt(LocalDateTime.now());
        grades.save(value);
    }

    @Test
    void sameNameClassesRetainIndependentWeightsAndSegmentsAfterReload() {
        login(8501, "TEACHER");
        Long autumn = createClass(8501, "秋季");
        Long spring = createClass(8501, "春季");
        Long foreign = createClass(8502, "秋季");
        publish(autumn, 8301, 80, "秋季实验");
        publish(spring, 8301, 95, "春季实验");
        var weights = List.of(Map.of("label","作业","value",50), Map.of("label","考试","value",50));
        var segments = List.of(Map.of("label","全段","min",0,"max",100));
        teacher.updateCourseGradeSettings(null, autumn, Map.of("weights", weights));
        teacher.updateCourseGradeSettings(null, autumn, Map.of("distribution", segments));
        em.flush();
        em.clear();
        var settings = teacher.getCourseGradeSettings(null, autumn).getData();
        assertThat(settings.get("distribution").toString()).contains("全段");
        assertThat(settings.get("weights").toString()).contains("作业", "考试");
        assertThat(teacher.getCourseGradeSettings(null, spring).getData().toString()).doesNotContain("全段", "考试");
        assertThat(teacher.getClassStats(null).getData())
                .extracting(row -> row.get("averageScore")).containsExactlyInAnyOrder(80.0, 95.0);
        var personal = teacher.getStudentStats(null,autumn).getData().get(0);
        assertThat(personal).containsEntry("contribution",new BigDecimal("40.00"))
                .containsEntry("stageScore",new BigDecimal("80.00")).containsEntry("finalScore",null);
        assertThat(settings).containsEntry("version",1);
        assertThat(teacher.getClassAnalysis(null,List.of(autumn)).getData().get("distribution").toString())
                .contains("全段","count=1");
        String csv = new String(teacher.exportTeacherGrades(null,null,autumn,8301L).getBody(),StandardCharsets.UTF_8);
        assertThat(csv).contains("阶段成绩","80.00","秋季实验").doesNotContain("春季实验");
        assertThatThrownBy(() -> teacher.getClassAnalysis(null, List.of(autumn, foreign))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> teacher.updateCourseGradeSettings(null, foreign, Map.of("weights", weights))).isInstanceOf(BusinessException.class);
    }

    @Test
    void studentGradesReportTasksAndExportRespectClassAndOwner() {
        Long autumn = createClass(8501, "秋季");
        Long spring = createClass(8501, "春季");
        Long foreign = createClass(8502, "秋季");
        publish(autumn, 8301, 80, "秋季实验");
        publish(spring, 8301, 95, "春季实验");
        publish(foreign, 8302, 70, "其他教师实验");
        em.flush();
        em.clear();
        login(8301, "STUDENT");
        for (Long classId : List.of(autumn, spring)) {
            boolean first = classId.equals(autumn);
            int expected = first ? 80 : 95;
            assertThat(student.getMyTasks(null, classId).getData()).singleElement()
                    .satisfies(row -> assertThat(row.get("classId")).isEqualTo(classId));
            assertThat(student.getReport(null, classId).getData())
                    .containsEntry("averageScore", BigDecimal.valueOf(expected).setScale(1)).containsEntry("totalTasks", 1);
            assertThat(grade.listGrades(classId, 8301L, 1, 10).getData().getRecords()).singleElement()
                    .satisfies(g -> assertThat(g.getScore()).isEqualByComparingTo(String.valueOf(expected)));
            String csv = new String(grade.exportStudentGrades(classId, 8301L).getBody(), StandardCharsets.UTF_8);
            assertThat(csv).contains(first ? "秋季实验" : "春季实验").doesNotContain(first ? "春季实验" : "秋季实验");
        }
        assertThatThrownBy(() -> student.getReport(null, foreign)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> grade.listGrades(autumn, 8302L, 1, 10)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> grade.exportStudentGrades(foreign, 8302L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void legacyEndpointsUseReleasedGradesOnlyAndPreferFormalExemptionsOverHistoricalAttempts() {
        Long id = createClass(8501, "历史数据");
        publish(id, 8301, 80, "=公式测试");
        var task = tasks.findByClassIdAndDeletedFalse(id).get(0);
        var homework = grades.findByClassId(id).get(0);
        task.setStatus("PUBLISHED");
        LearningTask exam = new LearningTask();
        exam.setClassId(id);
        exam.setCreatorId(8501L);
        exam.setTaskType("EXAM");
        exam.setTaskTitle("历史考试");
        exam.setScoreComponent("考试");
        exam.setPaperId(987L);
        exam.setAllowLateSubmit(false);
        exam.setSubmitMethod("TEXT");
        exam.setTotalScore(BigDecimal.valueOf(20));
        exam.setStatus("GRADED");
        tasks.save(exam);
        var attempt = new com.smartcourse.backend.entity.ExamAttempt();
        attempt.setTaskId(exam.getId());
        attempt.setStudentId(8301L);
        attempt.setPaperId(987L);
        attempt.setStatus("GRADED");
        attempt.setTotalScore(BigDecimal.TEN);
        attempt.setSubmittedAt(LocalDateTime.now());
        em.persist(attempt);
        em.flush();
        login(8301, "STUDENT");
        var displayed=student.getMyTasks(null,id).getData();
        assertThat(displayed).filteredOn(t->exam.getId().equals(t.get("id"))).singleElement()
                .satisfies(t->assertThat((BigDecimal)t.get("score")).isEqualByComparingTo("10"));
        assertThat(displayed).filteredOn(t->task.getId().equals(t.get("id"))).singleElement()
                .satisfies(t->assertThat(t.get("score")).isNull());
        var summary = grade.summary(id).getData();
        assertThat(summary).containsEntry("count",1).containsEntry("averageScore",new BigDecimal("50.00"));
        assertThat(summary.get("trend").toString()).contains("历史考试").doesNotContain("公式测试","8301");
        assertThat((List<?>)summary.get("distribution")).hasSize(5);
        assertThat(grade.listGrades(id,8301L,1,1).getData().getRecords()).singleElement()
                .satisfies(g->assertThat(g.getSourceId()).isEqualTo(attempt.getId()));
        assertThat(new String(grade.exportStudentGrades(id,8301L).getBody(),StandardCharsets.UTF_8))
                .contains("历史考试").doesNotContain("公式测试");
        assertThat(grades.findByClassId(id)).hasSize(1);

        task.setStatus("GRADED");
        homework.setCorrectedAt(LocalDateTime.now());
        GradeItem exempt = new GradeItem();
        exempt.setTaskId(exam.getId());
        exempt.setClassId(id);
        exempt.setStudentId(8301L);
        exempt.setSourceType("EXAM");
        exempt.setOutcome("EXEMPT");
        exempt.setScore(BigDecimal.ZERO);
        exempt.setTotalScore(BigDecimal.valueOf(20));
        exempt.setWeight(BigDecimal.ONE);
        exempt.setGradedAt(LocalDateTime.now());
        grades.save(exempt);
        em.flush();
        assertThat(grade.summary(id).getData()).containsEntry("averageScore",new BigDecimal("80.00"));
        var page = grade.listGrades(id,8301L,1,1).getData();
        assertThat(page.getTotal()).isEqualTo(2);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(grade.listGrades(id,8301L,1,10).getData().getRecords())
                .filteredOn(g->g.getTaskId().equals(exam.getId())).singleElement()
                .satisfies(g->assertThat(g.getScore()).isNull());
        assertThat(new String(grade.exportStudentGrades(id,8301L).getBody(),StandardCharsets.UTF_8))
                .contains("'=公式测试","已更正","免计入").doesNotContain("50%");
        assertThat(exempt.getScore()).isEqualByComparingTo("0");
    }
}
