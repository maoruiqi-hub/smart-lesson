package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BackendHardeningTest {

    @Test
    void classEvidenceBatchReadsRosterAndLedgerOnceAcrossManyHomeworks() {
        var access = mock(ClassAccess.class);
        var tasks = mock(LearningTaskRepository.class);
        var papers = mock(ExamPublicationRepository.class);
        var scope = mock(TeachingScope.class);
        var aiRows = mock(AiResultRepository.class);
        var book = mock(GradebookService.class);
        var ledger = new ReviewLedger(aiRows, tasks, access, scope, mock(KnowledgeBindingService.class), mock(ExamPublicationService.class));
        var grades = new GradingResults(ledger, book, mock(VideoCatalog.class), mock(CourseResourceRepository.class), mock(CourseChapterRepository.class));
        var controller = new ClassEvidence(access, tasks, papers, grades, scope);

        var now = LocalDateTime.of(2026, 12, 20, 10, 0);
        var hwTasks = new ArrayList<LearningTask>();
        var entries = new ArrayList<GradebookService.Entry>();
        for (long i = 1; i <= 5; i++) {
            var t = new LearningTask();
            t.setId(100 + i);
            t.setClassId(701L);
            t.setTaskType("HOMEWORK");
            t.setTaskTitle("作业 " + i);
            t.setStatus("PUBLISHED");
            t.setKnowledgeNodeIdsJson("[" + (i <= 2 ? 42 : 43) + "]");
            when(scope.visible(t)).thenReturn(true);
            hwTasks.add(t);
            entries.add(new GradebookService.Entry(
                100 + i, "作业 " + i, "HOMEWORK", "作业", false, false, "READY",
                BigDecimal.valueOf(85), BigDecimal.valueOf(100), BigDecimal.valueOf(85),
                1000 + i, null, now, now, null, null, "已批改"));
        }
        when(tasks.findByClassIdAndDeletedFalse(701L)).thenReturn(hwTasks);
        when(papers.findAllById(any())).thenReturn(List.of());

        var student = new GradebookService.Student(
            501L, "2024001", "张同学", null, null, null, 0, List.of(), entries, null);
        var bookView = new GradebookService.Book(
            701L, "测试班", "2026秋", 1, List.of(), List.of(), List.of(student), 1, 1, 20, null, List.of(), List.of());
        when(book.read(eq(701L), any(GradebookService.Filter.class), eq(true))).thenReturn(bookView);

        // Only task 101 has AI four-dim confirmed coverage; tasks 102..105 are manually confirmed without coverage.
        var confirmed = new AiResult();
        confirmed.setId(1L);
        confirmed.setClassId(701L);
        confirmed.setTargetType("REVIEW7_101");
        confirmed.setTargetId(1001L);
        confirmed.setStudentId(501L);
        confirmed.setResultType("ADVICE7_CONFIRMED");
        confirmed.setResultJson(ReviewLedger.encode(Map.of(
            "submittedAt", now.toString(),
            "weighted", 85,
            "review", Map.of("dimensions", Map.of("R", 80, "L", 85, "K", 90, "I", 85)),
            "approved", Map.of("knowledgePoints", List.of(Map.of("knowledgeNodeId", 42, "coverageStatus", "CORRECT")))
        )));
        when(aiRows.findByClassIdAndTargetTypeInOrderByIdDesc(eq(701L), anyCollection())).thenReturn(List.of(confirmed));

        var ev = controller.evidence(701L).getData();
        assertThat(ev.homework()).hasSize(1);
        assertThat(ev.homework().get(0).nodes().get(42L)).containsEntry("CORRECT", BigDecimal.ONE);
        assertThat(ev.manualConfirmed()).isEqualTo(4);
        assertThat(ev.manualByNode()).containsEntry(42L, 1).containsEntry(43L, 3);

        // Verify strictly constant queries (no N+1 across 5 homework tasks).
        verify(book, times(1)).read(eq(701L), any(GradebookService.Filter.class), eq(true));
        verify(aiRows, times(1)).findByClassIdAndTargetTypeInOrderByIdDesc(eq(701L), anyCollection());
        verify(aiRows, never()).findByClassIdAndTargetTypeOrderByIdDesc(anyLong(), anyString());
    }

    @Test
    void classroomChecksBatchReadsResponsesWithoutNPlusOne() {
        var records = mock(TeachingRecordRepository.class);
        var access = mock(ClassAccess.class);
        var course = mock(PythonCourseService.class);
        var members = mock(ClassStudentRepository.class);
        var users = mock(UserRepository.class);
        var ws = new TeachingWorkspace(records, access, course, mock(KnowledgeBindingService.class),
            mock(KnowledgeEdgeRepository.class), mock(TeachingClassRepository.class));
        var checks = new ClassroomChecks(users, ws, members, mock(TeachingScope.class));

        var tc = new TeachingClass();
        tc.setId(701L);
        tc.setTeacherId(91L);
        when(access.manage(701L)).thenReturn(tc);
        when(access.read(701L)).thenReturn(tc);
        when(access.studentId()).thenReturn(201L);
        when(course.courseId()).thenReturn(48L);

        var cs = new ClassStudent();
        cs.setClassId(701L);
        cs.setStudentId(201L);
        cs.setStatus("ACTIVE");
        when(members.findByClassIdAndDeletedFalse(701L)).thenReturn(List.of(cs));
        var user = new User();
        user.setId(201L);
        user.setRealName("李同学");
        when(users.findAllById(List.of(201L))).thenReturn(List.of(user));

        var checkRows = new ArrayList<TeachingRecord>();
        var responseRows = new ArrayList<TeachingRecord>();
        for (int i = 1; i <= 5; i++) {
            String stamp = "stamp" + i;
            var draft = new ClassroomChecks.Draft(701L, "lesson-" + i, 1L, null, "SUM", List.of(1, -2, 4), List.of(2, -1, 5));
            var q1 = ClassroomChecks.exercise("SUM", draft.first());
            var q2 = ClassroomChecks.exercise("SUM", draft.retest());
            var preview = new ClassroomChecks.Preview(stamp, draft, "课次" + i, 10L, "循环累加", "", q1, q2, true);
            var act = new ClassroomChecks.Activity(preview, "2026-12-20T09:0" + i, null, null, null, null);
            var cRow = new TeachingRecord();
            cRow.teacher = 91L;
            cRow.course = 48L;
            cRow.kind = "CHECK";
            cRow.recordKey = stamp;
            cRow.payload = TeachingWorkspace.encode(act);
            checkRows.add(cRow);

            var mark = new ClassroomChecks.Mark(3, true, "SURE", "2026-12-20T09:1" + i, false, null, "各步正确", List.of(1, -1, 3));
            var att = new ClassroomChecks.Attempt(mark, null, null);
            var rRow = new TeachingRecord();
            rRow.teacher = 91L;
            rRow.course = 48L;
            rRow.kind = "RESPONSE";
            rRow.recordKey = stamp + "-201";
            rRow.payload = TeachingWorkspace.encode(att);
            responseRows.add(rRow);
        }
        when(records.findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(91L, 48L, "CHECK")).thenReturn(checkRows);
        when(records.findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(91L, 48L, "RESPONSE")).thenReturn(responseRows);
        when(records.findByTeacherAndCourseAndKindAndRecordKeyInAndDeletedFalse(eq(91L), eq(48L), eq("RESPONSE"), anyCollection()))
            .thenReturn(responseRows);

        var reports = checks.reports(701L).getData();
        assertThat(reports).hasSize(5);
        assertThat(reports).allSatisfy(r -> assertThat(r.first().correct()).isEqualTo(1L));
        verify(records, times(1)).findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(91L, 48L, "RESPONSE");
        verify(records, never()).findByTeacherAndCourseAndKindAndRecordKeyStartingWithAndDeletedFalse(anyLong(), anyLong(), anyString(), anyString());

        var cards = checks.available(701L).getData();
        assertThat(cards).hasSize(5);
        assertThat(cards).allSatisfy(c -> assertThat(c.firstCorrect()).isTrue());
        verify(records, times(1)).findByTeacherAndCourseAndKindAndRecordKeyInAndDeletedFalse(eq(91L), eq(48L), eq("RESPONSE"), anyCollection());
        verify(records, never()).findByTeacherAndCourseAndKindAndRecordKey(anyLong(), anyLong(), eq("RESPONSE"), anyString());
    }

    @Test
    void slideTextNormalizesWpsKeynoteTargetsAndBlocksTraversalAndDtd() throws Exception {
        assertThat(SlideText.normalizeSlideTarget("slides/slide1.xml")).isEqualTo("ppt/slides/slide1.xml");
        assertThat(SlideText.normalizeSlideTarget("./slides/slide12.xml")).isEqualTo("ppt/slides/slide12.xml");
        assertThat(SlideText.normalizeSlideTarget("/ppt/slides/slide2.xml")).isEqualTo("ppt/slides/slide2.xml");
        assertThat(SlideText.normalizeSlideTarget("../slides/slide3.xml")).isEqualTo("ppt/slides/slide3.xml");
        assertThat(SlideText.normalizeSlideTarget("../ppt/slides/slide4.xml")).isEqualTo("ppt/slides/slide4.xml");

        // Reject path traversal, non-slide targets, backslashes, and URI schemes.
        assertThat(SlideText.normalizeSlideTarget("../../etc/passwd")).isNull();
        assertThat(SlideText.normalizeSlideTarget("../slides/../../secret.xml")).isNull();
        assertThat(SlideText.normalizeSlideTarget("/ppt/slides/../notesSlides/notesSlide1.xml")).isNull();
        assertThat(SlideText.normalizeSlideTarget("slides\\slide1.xml")).isNull();
        assertThat(SlideText.normalizeSlideTarget("http://evil.example/ppt/slides/slide1.xml")).isNull();
        assertThat(SlideText.normalizeSlideTarget("slides/slide1.xml/../evil.xml")).isNull();

        byte[] pptx = zip(Map.of(
            "ppt/presentation.xml",
            "<p:presentation xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<p:sldIdLst><p:sldId id=\"256\" r:id=\"rId1\"/><p:sldId id=\"257\" r:id=\"rId2\"/><p:sldId id=\"258\" r:id=\"rId3\"/></p:sldIdLst></p:presentation>",
            "ppt/_rels/presentation.xml.rels",
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Target=\"/ppt/slides/slide1.xml\"/>"
                + "<Relationship Id=\"rId2\" Target=\"../slides/slide2.xml\"/>"
                + "<Relationship Id=\"rId3\" Target=\"./slides/slide3.xml\"/>"
                + "<Relationship Id=\"rIdBad\" Target=\"../../etc/passwd\"/>"
                + "</Relationships>",
            "ppt/slides/slide1.xml", slideXml("WPS 绝对路径"),
            "ppt/slides/slide2.xml", slideXml("Keynote 相对路径"),
            "ppt/slides/slide3.xml", slideXml("标准路径")
        ));
        var pages = SlideText.read(pptx);
        assertThat(pages).hasSize(3);
        assertThat(pages.get(0)).contains("WPS 绝对路径");
        assertThat(pages.get(1)).contains("Keynote 相对路径");
        assertThat(pages.get(2)).contains("标准路径");

        byte[] xxePptx = zip(Map.of(
            "ppt/presentation.xml",
            "<p:presentation xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<p:sldIdLst><p:sldId id=\"256\" r:id=\"rId1\"/></p:sldIdLst></p:presentation>",
            "ppt/_rels/presentation.xml.rels",
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Target=\"slides/slide1.xml\"/></Relationships>",
            "ppt/slides/slide1.xml",
            "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><p:sld xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:p><a:t>&xxe;</a:t></a:p></p:sld>"
        ));
        assertThatThrownBy(() -> SlideText.read(xxePptx)).isInstanceOf(Exception.class);
    }

    private static String slideXml(String text) {
        return "<p:sld xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" "
            + "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:p><a:t>" + text + "</a:t></a:p></p:sld>";
    }

    private static byte[] zip(Map<String, String> entries) throws Exception {
        var out = new ByteArrayOutputStream();
        try (var zos = new ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
