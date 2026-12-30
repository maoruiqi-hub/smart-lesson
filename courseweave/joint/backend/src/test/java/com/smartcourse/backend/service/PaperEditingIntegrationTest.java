package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.PaperSelection.*;
import com.smartcourse.backend.service.PaperEditingService.*;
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
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class PaperEditingIntegrationTest {
    @Autowired PaperEditingService editor;
    @Autowired PaperGenerationService generator;
    @Autowired KnowledgeBindingService bindings;
    @Autowired KnowledgeGraphService graph;
    @Autowired PythonCourseService course;
    @Autowired CourseChapterRepository catalog;
    @Autowired QuestionRepository bank;
    @Autowired ExamPaperRepository papers;
    @Autowired ExamPaperQuestionRepository items;
    @Autowired PaperKnowledgeService knowledge;
    @Autowired EntityManager em;
    Long chapter;
    Long node;

    void login(Long id) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                id,null,List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
    }

    @BeforeEach
    void setup() {
        login(91L);
        chapter = catalog.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).get(0).getId();
        var form = new KnowledgeGraphService.Form();
        form.catalogNodeId = chapter;
        form.nodeName = "试卷事务测试节点";
        node = graph.save(null,form).getId();
    }

    @AfterEach
    void logout() { SecurityContextHolder.clearContext(); }

    private Question question(String stem, String code, Long creator) {
        var q = new Question();
        q.setCourseId(course.courseId());
        q.setCatalogNodeId(chapter);
        q.setCreatedBy(creator);
        q.setBankCode(code);
        q.setStem(stem);
        q.setAnswerJson("\"对\"");
        q.setScore(BigDecimal.TEN);
        q.setDifficulty("EASY");
        q.setQuestionType("JUDGE");
        q.setStatus("PUBLISHED");
        bank.save(q);
        bindings.saveQuestion(q,List.of(node),true);
        return q;
    }

    private Form manual(String status,Integer revision, List<Entry> rows) {
        return new Form("单元测验",45,"提交前检查答案","MANUAL",status,revision,null,null,rows,null);
    }

    private Entry row(Long id, int score) { return new Entry(id,BigDecimal.valueOf(score),null,null); }

    private void refresh() { em.flush(); em.clear(); }

    @Test
    void draftEditsKeepIdsAndFreezeOriginalContentsAtConfirmation() {
        Long a = question("A",null,91L).getId(), b = question("B",null,91L).getId();
        var draft = editor.save(null, manual("DRAFT",null,List.of(row(a,1),row(b,3))));
        var id = draft.getId();
        refresh();
        var before = items.findByPaperIdOrderBySortOrderAsc(id);
        var ready = editor.save(id,manual("READY",1,List.of(row(b,5),row(a,7))));
        assertThat(ready.getId()).isEqualTo(id);
        assertThat(ready.getRevision()).isEqualTo(2);
        assertThat(ready.getTotalScore()).isEqualByComparingTo("12");
        assertThat(bank.findById(a).orElseThrow().getScore()).isEqualByComparingTo("10");
        refresh();
        Question changed = bank.findById(b).orElseThrow();
        changed.setStem("新版本");
        changed.setAnswerJson("\"错\"");
        refresh();
        var after = items.findByPaperIdOrderBySortOrderAsc(id);
        assertThat(after).extracting(ExamPaperQuestion::getId).containsExactly(before.get(1).getId(),before.get(0).getId());
        Question frozen = knowledge.freeze(after.get(0),changed);
        assertThat(frozen.getId()).isEqualTo(b);
        assertThat(frozen.getStem()).isEqualTo("B");
        assertThat(frozen.getAnswerJson()).isEqualTo("\"对\"");
        assertThat(frozen.getKnowledgeNodeIds()).containsExactly(node);
        assertThat(frozen.getKnowledgeNodeNames()).containsExactly("试卷事务测试节点");
        assertThat(editor.copy(id).getStatus()).isEqualTo("DRAFT");
        assertThatThrownBy(() -> editor.save(id,manual("DRAFT",2,List.of(row(a,1))))).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsForeignOrDuplicateRowsBeforeSavingAndPreventsStaleEdits() {
        Long a=question("A",null,91L).getId(), foreign=question("B",null,92L).getId();
        long count = papers.count();
        assertThatThrownBy(() -> editor.save(null,manual("READY",null,List.of(row(a,1),row(foreign,1)))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> editor.save(null,manual("READY",null,List.of(row(a,1),row(a,2)))))
                .hasMessageContaining("重复");
        assertThat(papers.count()).isEqualTo(count);
        var draft = editor.save(null,manual("DRAFT",null,List.of(row(a,4))));
        refresh();
        assertThatThrownBy(() -> editor.save(draft.getId(),manual("DRAFT",0,List.of(row(a,5)))))
                .hasMessageContaining("刷新");
        assertThat(items.findByPaperIdOrderBySortOrderAsc(draft.getId()).get(0).getQuestionScore())
                .isEqualByComparingTo("4");
        login(92L);
        assertThatThrownBy(() -> editor.copy(draft.getId())).isInstanceOf(BusinessException.class);
    }

    private Rules rules(String source, List<Long> excluded) {
        return new Rules("GENERATE", BigDecimal.TEN,Map.of("JUDGE",new Quota(1,BigDecimal.TEN)),
                Map.of("EASY",BigDecimal.valueOf(100)), List.of(chapter), List.of(node), List.of(node),
                source,excluded,null,null,null,null,144L,null,null);
    }

    @Test
    void saveRejectsStaleQuestionAndInactiveItemsBeforeAnyWrite() {
        var active = question("原题",null,91L);
        var inactive = question("已停用",null,91L);
        inactive.setStatus("DISABLED");
        refresh();
        long before = papers.count();
        var stale = new Entry(active.getId(),BigDecimal.ONE,null,"2001-01-01T00:00:00");
        assertThatThrownBy(() -> editor.save(null,manual("READY",null,List.of(stale))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("更新");
        assertThatThrownBy(() -> editor.save(null,manual("DRAFT",null,
                List.of(row(active.getId(),1),row(inactive.getId(),2)))))
                .isInstanceOf(BusinessException.class);
        assertThat(papers.count()).isEqualTo(before);
    }

    @Test
    void generationUsesBoundedQueriesAndReturnsOnlyTheSelectedRows() throws Exception {
        var stats = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean enabled = stats.isStatisticsEnabled();
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pool = PaperSelectionBenchmark.synthetic(5000);
        Long cid = course.courseId();
        int inserted = 0;
        try {
            for (int size : List.of(300,1000,5000)) {
                while (inserted < size) {
                    var candidate = pool.get(inserted++);
                    var q = new Question();
                    q.setCourseId(cid);
                    q.setCreatedBy(91L);
                    q.setCatalogNodeId(chapter);
                    q.setDifficulty(candidate.difficulty());
                    q.setStatus("PUBLISHED");
                    q.setQuestionType(candidate.type());
                    q.setStem("仅供隔离测试 " + inserted);
                    q.setScore(BigDecimal.ONE);
                    q.setAnalysis("测试解析");
                    if (candidate.type().equals("SINGLE") || candidate.type().equals("MULTIPLE"))
                        q.setOptionsJson("[\"1\",\"2\",\"3\",\"4\"]");
                    q.setAnswerJson(QuestionRules.json(switch (candidate.type()) {
                        case "MULTIPLE" -> "AB";
                        case "SINGLE" -> "A";
                        case "JUDGE" -> "对";
                        default -> "1";
                    }));
                    em.persist(q);
                    bindings.append(q.getId(),List.of(node));
                }
                refresh();
                stats.setStatisticsEnabled(true);
                for (long seed = -1; seed < 3; seed++) {
                    Rules rule = new Rules("GENERATE",BigDecimal.valueOf(100),PaperSelectionBenchmark.STRUCTURE,
                            PaperSelectionBenchmark.RATIOS,List.of(chapter),List.of(node),List.of(node),"PRIVATE",
                            null,null,null,true,true,seed,null,null);
                    em.clear();
                    long queries = stats.getPrepareStatementCount();
                    long start = System.nanoTime();
                    Result preview = generator.generate(rule);
                    int bytes = json.writeValueAsBytes(com.smartcourse.backend.common.ApiResponse.success(preview)).length;
                    long elapsed = System.nanoTime() - start;
                    queries = stats.getPrepareStatementCount() - queries;
                    assertThat(queries).isBetween(1L,20L);
                    assertThat(preview.available().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(size);
                    assertThat(preview.feasible()).isTrue();
                    assertThat(preview.questions()).hasSize(20);
                    assertThat(bytes).isLessThan(8192);
                    if (seed >= 0) System.out.printf(Locale.ROOT,
                            "paperH2 size=%d seed=%d ms=%.3f statements=%d bytes=%d%n",size,seed,elapsed/1e6,queries,bytes);
                }
                stats.setStatisticsEnabled(enabled);
            }
        } finally {
            stats.setStatisticsEnabled(enabled);
        }
    }

    @Test
    void generatorUsesOnlyAuthorizedPoolAndPersistsExactlyThePreviewedIds() {
        Long shared = question("A","TEST-GENERATOR-1",null).getId();
        Long mine = question("B",null,91L).getId();
        question("C",null,92L);
        refresh();
        var rule = rules("PUBLIC",null);
        long before = papers.count();
        var preview = generator.generate(rule);
        assertThat(preview.questions()).extracting(Row::id).containsExactly(shared);
        assertThat(generator.generate(rules("PRIVATE",null)).questions()).extracting(Row::id).containsExactly(mine);
        assertThat(papers.count()).isEqualTo(before);
        var ready = editor.save(null,new Form("规则试卷",50,null,"AUTO","READY",null,
                BigDecimal.TEN,null,List.of(row(shared,10)),rule));
        refresh();
        var saved = papers.findById(ready.getId()).orElseThrow();
        assertThat(saved.getRuleJson()).contains("lockedQuestionIds","requiredNodeIds");
        assertThat(saved.getSummaryJson()).contains("difficultyCounts");
        assertThat(items.findByPaperIdOrderBySortOrderAsc(saved.getId())).extracting(ExamPaperQuestion::getQuestionId)
                .containsExactly(shared);
        assertThat(generator.generate(rules("PUBLIC",List.of(saved.getId()))).reason()).isEqualTo("INSUFFICIENT");
        assertThatThrownBy(() -> editor.save(null,new Form("规则试卷",50,null,"AUTO","READY",null,
                BigDecimal.TEN,null,List.of(row(mine,10)),rule))).isInstanceOf(BusinessException.class);
    }
}
