package com.smartcourse.backend.controller;

import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.entity.Course;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.entity.QuestionKnowledge;
import com.smartcourse.backend.repository.CourseRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.service.KnowledgeBindingService;
import com.smartcourse.backend.service.PythonCourseService;
import java.util.List;
import java.util.Optional;
import com.smartcourse.backend.service.TeachingScope;
import java.util.Set;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ControllerSecurityFixtures {
    private ControllerSecurityFixtures() {}

    static KnowledgeBindingService bindings(Object controller, QuestionKnowledgeRepository links) {
        CourseRepository courses = mock(CourseRepository.class);
        KnowledgeNodeRepository nodes = mock(KnowledgeNodeRepository.class);
        PythonCourseService course = mock(PythonCourseService.class);
        when(course.courseId()).thenReturn(3L);
        Course current = new Course();
        current.setStatus("ACTIVE");
        when(courses.lockByCode(PythonCourseService.CODE)).thenReturn(Optional.of(current));
        when(nodes.findWithValidChapter(3L)).thenReturn(List.of(11L, 12L, 99L).stream().map(id -> {
            KnowledgeNode n = new KnowledgeNode();
            n.setId(id);
            n.setCourseId(3L);
            n.setCatalogNodeId(8L);
            n.setNodeName("标签" + id);
            n.setStatus("CONFIRMED");
            return n;
        }).toList());
        var service = new KnowledgeBindingService(courses, course, nodes, links);
        ReflectionTestUtils.setField(controller, "bindings", service);
        if (controller instanceof QuestionController || controller instanceof ExamPaperController) {
            ReflectionTestUtils.setField(controller, "course", course);
        }
        return service;
    }

    static QuestionKnowledge link(Long questionId, Long nodeId) {
        QuestionKnowledge link = new QuestionKnowledge();
        link.setQuestionId(questionId);
        link.setNodeId(nodeId);
        return link;
    }

    static ClassAccess teacher(Object controller, Long teacherId, Long classId) {
        var access = mock(ClassAccess.class);
        when(access.isTeacher()).thenReturn(true);
        when(access.teacherId()).thenReturn(teacherId);
        when(access.userId()).thenReturn(teacherId);
        when(access.classIds()).thenReturn(Set.of(classId));
        ReflectionTestUtils.setField(controller, "access", access);
        return access;
    }

    static void tasks(TaskController controller, LearningTaskRepository tasks, Long teacherId, Long studentId) {
        ClassAccess access = teacher(controller, teacherId, 10L);
        when(access.self(studentId)).thenReturn(studentId);
        var scope = new TeachingScope(access, null, tasks, null, null);
        ReflectionTestUtils.setField(controller, "scope", scope);
    }
}
