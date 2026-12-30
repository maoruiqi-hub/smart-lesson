package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeEdgeRequest;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.repository.CourseChapterRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.service.KnowledgeGraphService.Form;
import java.util.List;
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
class KnowledgeGraphIntegrationTest {
    @Autowired PythonCourseService course;
    @Autowired KnowledgeGraphService graph;
    @Autowired PythonKnowledgeInitializer initializer;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeNodeRepository nodes;
    private Long chapter;

    private void login(long id, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                id, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @BeforeEach
    void setup() {
        login(91, "TEACHER");
        chapter = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).get(0).getId();
    }

    @AfterEach
    void logout() { SecurityContextHolder.clearContext(); }

    private Form form(String name) {
        Form f = new Form();
        f.catalogNodeId = chapter;
        f.nodeName = name;
        return f;
    }

    private KnowledgeNode create(String name) { return graph.save(null, form(name)); }

    @Test
    void repeatSeedPreservesEditsAndDeletedRelationships() {
        assertThat(initializer.initialize()).isEqualTo(new PythonKnowledgeInitializer.Summary(120,242,1));
        var g = graph.editable();
        assertThat(g.byId.values().stream().map(KnowledgeNode::getCatalogNodeId).distinct()).hasSize(12);
        assertThat(g.byId.values()).extracting(KnowledgeNode::getNodeCode).doesNotHaveDuplicates();
        assertThat(g.byId.values()).allMatch(n -> !n.getDescription().isBlank());
        var id = g.byId.keySet().iterator().next();
        Form f = new Form();
        f.nodeName = "教师修订";
        graph.save(id,f);
        graph.deleteEdge(g.links.get(0).getId());
        assertThat(initializer.initialize()).isEqualTo(new PythonKnowledgeInitializer.Summary(0,0,1));
        assertThat(graph.editable().links).hasSize(241);
        assertThat(nodes.findById(id).orElseThrow().getNodeName()).isEqualTo(f.nodeName);
    }

    @Test
    void codeNameAndScopeAreChecked() {
        var one = create("环境");
        var dup = form("安装");
        dup.nodeCode = one.getNodeCode().toLowerCase();
        assertThatThrownBy(() -> graph.save(null,dup)).hasMessageContaining("编码");
        assertThatThrownBy(() -> create("环 境")).hasMessageContaining("同名");
        var invalid = form("测试");
        invalid.courseId = -1L;
        assertThatThrownBy(() -> graph.save(null,invalid)).hasMessageContaining("当前课程");
        invalid.courseId = null;
        invalid.catalogNodeId = -1L;
        assertThatThrownBy(() -> graph.save(null,invalid)).hasMessageContaining("章节");
    }

    @Test
    void hierarchyAndRelatedEdgesAreReversible() {
        var a = create("变量").getId();
        var b = create("赋值").getId();
        var edge = graph.createEdge(new CreateKnowledgeEdgeRequest(a,b,"CONTAINS",null));
        assertThat(graph.editable().node(b).getParentId()).isEqualTo(a);
        assertThat(graph.editable().node(b).getLevel()).isEqualTo(2);
        graph.deleteEdge(edge.getId());
        assertThat(graph.editable().node(b).getParentId()).isNull();
        assertThat(graph.editable().node(b).getLevel()).isOne();
        graph.createEdge(new CreateKnowledgeEdgeRequest(b,a,"RELATED",null));
        assertThatThrownBy(() -> graph.createEdge(new CreateKnowledgeEdgeRequest(a,b,"RELATED",null)))
                .hasMessageContaining("已存在");
    }

    @Test
    void longerPrerequisiteCyclesAndSelfEdgesFail() {
        var a = create("输入").getId();
        var b = create("处理").getId();
        var c = create("输出").getId();
        graph.createEdge(new CreateKnowledgeEdgeRequest(a,b,"PREREQUISITE",null));
        graph.createEdge(new CreateKnowledgeEdgeRequest(b,c,"PREREQUISITE",null));
        assertThatThrownBy(() -> graph.createEdge(new CreateKnowledgeEdgeRequest(c,a,"PREREQUISITE",null)))
                .hasMessageContaining("循环");
        assertThatThrownBy(() -> graph.createEdge(new CreateKnowledgeEdgeRequest(a,a,"RELATED",null)))
                .hasMessageContaining("自身");
    }

    @Test
    void disabledCannotReceiveNewEdgesAndUnreferencedDeletionIsSoft() {
        var a = create("变量").getId();
        var b = create("标识符").getId();
        Form f = new Form();
        f.status = "DISABLED";
        graph.save(a,f);
        assertThatThrownBy(() -> graph.createEdge(new CreateKnowledgeEdgeRequest(a,b,"RELATED",null)))
                .hasMessageContaining("停用");
        graph.deleteNode(b);
        assertThat(nodes.findById(b).orElseThrow().getDeleted()).isTrue();
        assertThat(graph.editable().byId).doesNotContainKey(b);
    }

    @Test
    void reviewedDraftUsesDatabaseIdsAndOneParentEdge() {
        var draft = new AiKnowledgeGraphDraft(List.of(
                new AiKnowledgeGraphDraft.Node("类型","A","分类","入门",1,null),
                new AiKnowledgeGraphDraft.Node("整数","B","整数运算","基础",2,"A")),
                List.of(new AiKnowledgeGraphDraft.Edge("A","B","CONTAINS",1)));
        var ids = graph.saveDraft(new KnowledgeGraphService.DraftInput(course.courseId(),chapter,draft));
        var result = graph.editable();
        assertThat(result.node(ids.get("B")).getParentId()).isEqualTo(ids.get("A"));
        assertThat(result.byId.values()).allMatch(n -> "DRAFT".equals(n.getStatus()));
        assertThat(result.links).hasSize(1);
    }

    @Test
    void studentsAndOtherTeachersCannotWriteSharedKnowledge() {
        login(92,"TEACHER");
        assertThatThrownBy(initializer::initialize).isInstanceOf(BusinessException.class);
        login(91,"STUDENT");
        assertThatThrownBy(() -> create("输入")).isInstanceOf(BusinessException.class);
    }
}
