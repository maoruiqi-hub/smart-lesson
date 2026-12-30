package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.CourseChapterRepository;
import com.smartcourse.backend.repository.CourseRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class PythonCourseIntegrationTest {
    @Autowired PythonCourseService course;
    @Autowired CourseRepository courses;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeNodeRepository knowledge;

    private List<PythonCourseService.Entry> catalog() {
        return new ArrayList<>(chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId())
                .stream().map(n -> new PythonCourseService.Entry(n.getId(),n.getParentId(),n.getTitle(),
                        n.getNodeType(),n.getCode(),n.getPublished(),null)).toList());
    }

    private TeachingClass section(String name) {
        TeachingClass tc = new TeachingClass();
        tc.setClassName(name);
        tc.setCourseId(course.courseId());
        tc.setCourseInfoJson("{\"courseName\":\"旧名称\",\"catalogNodes\":[],\"gradeWeights\":[1]}");
        return tc;
    }

    @Test
    void reinitializationKeepsKeysAndDoesNotSeedKnowledge() {
        var initial = catalog();
        long nodes = knowledge.count();
        course.run(null);
        course.run(null);
        assertThat(courses.count()).isOne();
        assertThat(catalog()).hasSize(12).isEqualTo(initial);
        assertThat(knowledge.count()).isEqualTo(nodes);
    }

    @Test
    void twoClassesSeeSameDatabaseIdsAndOnlyPublishedChaptersReachStudent() {
        var entries = catalog();
        entries.add(new PythonCourseService.Entry(-1L,null,"项目实训","章","A",false,null));
        entries.add(new PythonCourseService.Entry(-2L,-1L,"代码审阅","节","A1",true,List.of("边界值")));
        course.replace(new PythonCourseService.Catalog(0L, entries),91L);
        var saved = catalog();
        assertThat(saved.get(12).id()).isPositive();
        assertThat(saved.get(13).parentId()).isEqualTo(saved.get(12).id());
        assertThat(knowledge.findByCourseIdAndDeletedFalse(course.courseId()))
                .anyMatch(n -> n.getCatalogNodeId().equals(saved.get(13).id()));
        var first = course.courseInfo(section("甲"));
        var second = course.courseInfo(section("乙"));
        assertThat(first).containsEntry("courseName", PythonCourseService.NAME).containsKey("gradeWeights");
        assertThat(first.get("catalogNodes")).isEqualTo(second.get("catalogNodes"));
        assertThat((List<?>) first.get("catalogNodes")).hasSize(14);
        assertThat((List<?>) course.studentCourseInfo(section("甲")).get("catalogNodes")).hasSize(12);
    }

    @Test
    void nonEditorCannotChangeSharedCatalog() {
        var draft = new PythonCourseService.Catalog(0L, catalog());
        assertThatThrownBy(() -> course.replace(draft,92L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("维护教师");
    }

    @Test
    void staleEditCannotOverwriteNewerChanges() {
        var entries = catalog();
        java.util.Collections.swap(entries, 0, 1);
        var changed = new PythonCourseService.Catalog(0L,entries);
        Map<String,Object> saved = course.replace(changed,91L);
        assertThat(saved.get("revision")).isEqualTo(1L);
        assertThat(catalog()).isEqualTo(entries);
        assertThatThrownBy(() -> course.replace(changed,91L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("刷新");
    }
}
