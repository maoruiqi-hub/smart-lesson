package com.smartcourse.backend.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.springframework.mock.web.MockMultipartFile;

final class DifyOutlineProbe {
    private static final long CLASS_ID = 91001L;

    private DifyOutlineProbe() {}

    private static TeachingClassRepository fictionalCourse() {
        TeachingClass course = new TeachingClass();
        course.setId(CLASS_ID);
        course.setClassName("云朵岛模拟班");
        course.setSemester("虚构学期");
        course.setCourseInfoJson("""
                {"courseName":"Python 入门微课：云朵岛气温统计"}
                """);
        var classes = mock(TeachingClassRepository.class);
        when(classes.findById(CLASS_ID)).thenReturn(Optional.of(course));
        return classes;
    }

    static String graph(AiRouter router) throws Exception {
        var video = new CourseVideo();
        video.setChapterTitle("Python 气温统计");
        video.setTitle("用列表统计气温");
        video.setDescription("本微课只涉及三个知识点：列表创建、for 循环遍历、累加求和。"
                + "先创建气温列表 [18, 20, 22]，再遍历列表，最后用累加器求和。");
        var videos = mock(CourseVideoRepository.class);
        when(videos.findByClassIdAndDeletedFalseOrderBySortOrderAsc(CLASS_ID)).thenReturn(List.of(video));

        var service = new AiKnowledgeGraphService(new AiChatService(router), fictionalCourse(), videos,
                mock(CourseResourceRepository.class), mock(LearningTaskRepository.class));
        var draft = service.generateDraft(CLASS_ID);
        if (draft.nodes().size() < 2 || draft.edges().isEmpty()) {
            throw new IllegalStateException("Expected related graph nodes");
        }
        return "nodes=" + draft.nodes().size() + " edges=" + draft.edges().size();
    }

    static String catalog(AiRouter router) throws Exception {
        String outline = """
                第1章 Python 气温统计
                1.1 创建气温列表
                1.2 使用 for 循环遍历列表并累加求和
                """;
        var file = new MockMultipartFile("file", "outline.txt", "text/plain",
                outline.getBytes(StandardCharsets.UTF_8));
        var service = new AiCourseCatalogService(new AiChatService(router), fictionalCourse());
        var draft = service.generateDraft(CLASS_ID, file);
        long sections = draft.nodes().stream().filter(node -> "节".equals(node.nodeType())).count();
        if (draft.nodes().size() != 3 || sections != 2) {
            throw new IllegalStateException("Expected one chapter and two sections");
        }
        return "nodes=" + draft.nodes().size() + " sections=" + sections;
    }
}
