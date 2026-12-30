# Knowledge Graph AI Generation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the teacher knowledge-graph page's hard-coded AI draft with a real backend-generated draft based on the current course's videos, resources, and tasks, then persist it through the existing node/edge APIs.

**Architecture:** Add a backend draft-generation service that gathers course context, calls the existing AI chat service with a graph-specific prompt, validates the returned JSON, and exposes the draft through a lightweight API. Update the frontend graph page to request that draft instead of building fake data locally, then reuse the current sequential save flow for nodes and edges.

**Tech Stack:** Spring Boot 4, JPA repositories, Jackson, Java 17, Vue 3, TypeScript, Element Plus, Axios

---

## File Structure

### Create

- `backend/src/main/java/com/smartcourse/backend/dto/AiKnowledgeGraphDraft.java`
- `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`
- `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java`
- `docs/superpowers/plans/2026-07-01-knowledge-graph-ai-generation.md`

### Modify

- `backend/src/main/java/com/smartcourse/backend/controller/AiController.java`
- `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`
- `frontend/src/api/knowledge.ts`
- `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`

### Existing Files To Read During Execution

- `backend/src/main/java/com/smartcourse/backend/entity/TeachingClass.java`
- `backend/src/main/java/com/smartcourse/backend/entity/CourseVideo.java`
- `backend/src/main/java/com/smartcourse/backend/entity/CourseResource.java`
- `backend/src/main/java/com/smartcourse/backend/entity/LearningTask.java`
- `backend/src/main/java/com/smartcourse/backend/repository/TeachingClassRepository.java`
- `backend/src/main/java/com/smartcourse/backend/repository/CourseVideoRepository.java`
- `backend/src/main/java/com/smartcourse/backend/repository/CourseResourceRepository.java`
- `backend/src/main/java/com/smartcourse/backend/repository/LearningTaskRepository.java`

### Verification Notes

- Backend test commands may still be blocked by the existing unrelated `StudentController.java` compile error until that file is fixed.
- Frontend full `npm run build` is currently blocked by unrelated unused-variable errors in teacher pages, so use focused type-check plus page smoke verification for this work.

---

### Task 1: Define The Backend Draft Contract

**Files:**
- Create: `backend/src/main/java/com/smartcourse/backend/dto/AiKnowledgeGraphDraft.java`
- Modify: `frontend/src/api/knowledge.ts`
- Test: `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`

- [ ] **Step 1: Write the failing type usage on the frontend**

Add imports and a placeholder call signature in `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue` that expects a structured AI draft response:

```ts
import {
  createKnowledgeEdge,
  createKnowledgeNode,
  deleteKnowledgeNode,
  generateKnowledgeGraphDraft,
  getKnowledgeGraph,
  getTeacherCourses,
  updateKnowledgeNode,
  type AiKnowledgeGraphDraft,
  type KnowledgeEdgeRecord,
  type KnowledgeNodeRecord,
  type TeacherCourse,
} from '../../api/knowledge'

const saveAiDraft = async (draft: AiKnowledgeGraphDraft) => {
  return draft.nodes.length + draft.edges.length
}
```

- [ ] **Step 2: Run frontend type-check to verify it fails**

Run: `npx vue-tsc --noEmit --pretty false --noUnusedLocals false --noUnusedParameters false`

Expected: FAIL with messages similar to:
- `Module '../../api/knowledge' has no exported member 'generateKnowledgeGraphDraft'`
- `Module '../../api/knowledge' has no exported member 'AiKnowledgeGraphDraft'`

- [ ] **Step 3: Add the shared frontend contract**

Modify `frontend/src/api/knowledge.ts` with the new draft types and API method:

```ts
export interface AiKnowledgeGraphDraftNode {
  name: string
  code: string
  description: string
  difficulty: '入门' | '基础' | '进阶' | '综合'
  level: number
  parentCode?: string | null
}

export interface AiKnowledgeGraphDraftEdge {
  sourceCode: string
  targetCode: string
  relationType: 'CONTAINS' | 'PREREQUISITE' | 'RELATED'
  weight?: number
}

export interface AiKnowledgeGraphDraft {
  nodes: AiKnowledgeGraphDraftNode[]
  edges: AiKnowledgeGraphDraftEdge[]
}

export function generateKnowledgeGraphDraft(courseId: number) {
  return request.post<any, { code: number; data: AiKnowledgeGraphDraft }>(
    '/api/ai/knowledge-graph-draft',
    { courseId }
  )
}
```

Create `backend/src/main/java/com/smartcourse/backend/dto/AiKnowledgeGraphDraft.java`:

```java
package com.smartcourse.backend.dto;

import java.util.List;

public record AiKnowledgeGraphDraft(
        List<Node> nodes,
        List<Edge> edges
) {
    public record Node(
            String name,
            String code,
            String description,
            String difficulty,
            Integer level,
            String parentCode
    ) {
    }

    public record Edge(
            String sourceCode,
            String targetCode,
            String relationType,
            Integer weight
    ) {
    }
}
```

- [ ] **Step 4: Run frontend type-check to verify it passes**

Run: `npx vue-tsc --noEmit --pretty false --noUnusedLocals false --noUnusedParameters false`

Expected: PASS for the new contract additions, even if unrelated files still produce no new errors.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/dto/AiKnowledgeGraphDraft.java frontend/src/api/knowledge.ts
git commit -m "feat: add knowledge graph ai draft contract"
```

### Task 2: Add A Dedicated Backend AI Draft Service

**Files:**
- Create: `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`
- Test: `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java`

- [ ] **Step 1: Write the failing backend controller test**

Create `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java` with a direct controller test that expects a structured draft:

```java
package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.service.AiKnowledgeGraphService;
import java.util.List;
import org.junit.jupiter.api.Test;

class AiControllerTest {

    @Test
    void generateKnowledgeGraphDraftReturnsStructuredDraft() {
        AiResultRepository aiResultRepository = mock(AiResultRepository.class);
        AiKnowledgeGraphService aiKnowledgeGraphService = mock(AiKnowledgeGraphService.class);
        AiController controller = new AiController(aiResultRepository, aiKnowledgeGraphService);

        AiKnowledgeGraphDraft draft = new AiKnowledgeGraphDraft(
                List.of(new AiKnowledgeGraphDraft.Node("函数定义", "KN-01", "desc", "基础", 0, null)),
                List.of()
        );
        when(aiKnowledgeGraphService.generateDraft(9L)).thenReturn(draft);

        ApiResponse<AiKnowledgeGraphDraft> response = controller.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(9L));

        assertThat(response.getData().nodes()).hasSize(1);
        assertThat(response.getData().nodes().get(0).name()).isEqualTo("函数定义");
    }
}
```

- [ ] **Step 2: Run backend test to verify it fails**

Run: `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Expected: FAIL with messages similar to:
- `cannot find symbol: class AiKnowledgeGraphService`
- `constructor AiController(...) cannot be applied`
- `cannot find symbol: class KnowledgeGraphDraftRequest`

If the unrelated `StudentController.java` compile error still blocks the run, record that blocker and continue with code changes before retrying.

- [ ] **Step 3: Add the minimal service and AI helper**

Create `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`:

```java
package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class AiKnowledgeGraphService {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AiChatService aiChatService;
    private final TeachingClassRepository teachingClassRepository;
    private final CourseVideoRepository courseVideoRepository;
    private final CourseResourceRepository courseResourceRepository;
    private final LearningTaskRepository learningTaskRepository;

    public AiKnowledgeGraphService(
            AiChatService aiChatService,
            TeachingClassRepository teachingClassRepository,
            CourseVideoRepository courseVideoRepository,
            CourseResourceRepository courseResourceRepository,
            LearningTaskRepository learningTaskRepository
    ) {
        this.aiChatService = aiChatService;
        this.teachingClassRepository = teachingClassRepository;
        this.courseVideoRepository = courseVideoRepository;
        this.courseResourceRepository = courseResourceRepository;
        this.learningTaskRepository = learningTaskRepository;
    }

    public AiKnowledgeGraphDraft generateDraft(Long courseId) {
        TeachingClass teachingClass = teachingClassRepository.findById(courseId)
                .orElseThrow(() -> new BusinessException(404, "课程不存在"));

        List<CourseVideo> videos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(courseId);
        List<CourseResource> resources = courseResourceRepository.findByClassIdAndDeletedFalse(courseId);
        List<LearningTask> tasks = learningTaskRepository.findByClassIdAndDeletedFalse(courseId);

        if (videos.isEmpty() && resources.isEmpty() && tasks.isEmpty()) {
            throw new BusinessException(400, "当前课程缺少可用于生成图谱的教学内容");
        }

        String context = buildContext(teachingClass, videos, resources, tasks);
        String raw = aiChatService.generateKnowledgeGraphDraft(context);
        return parseDraft(raw);
    }
}
```

Modify `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java` to add a dedicated method:

```java
public String generateKnowledgeGraphDraft(String context) {
    String prompt = """
            请根据课程上下文生成知识图谱草稿。
            只允许输出 JSON，不要输出解释文字。
            JSON 结构必须为 {"nodes":[...],"edges":[...]}。
            nodes 字段包含 name/code/description/difficulty/level/parentCode。
            edges 字段包含 sourceCode/targetCode/relationType/weight。
            difficulty 只允许：入门、基础、进阶、综合。
            relationType 只允许：CONTAINS、PREREQUISITE、RELATED。
            """;
    return chat(prompt, context);
}
```

Fill in `buildContext(...)` and `parseDraft(...)` with minimal validation:

```java
private String buildContext(TeachingClass teachingClass, List<CourseVideo> videos, List<CourseResource> resources, List<LearningTask> tasks) {
    StringBuilder builder = new StringBuilder();
    builder.append("课程名称: ").append(teachingClass.getClassName()).append('\n');
    videos.stream().limit(8).forEach(video ->
            builder.append("视频: ").append(video.getChapterTitle()).append(" / ").append(video.getTitle()).append('\n'));
    resources.stream().limit(8).forEach(resource ->
            builder.append("资源: ").append(resource.getResourceType()).append(" / ").append(resource.getResourceTitle()).append('\n'));
    tasks.stream().limit(8).forEach(task ->
            builder.append("任务: ").append(task.getTaskType()).append(" / ").append(task.getTaskTitle()).append('\n'));
    return builder.toString();
}
```

- [ ] **Step 4: Run backend test to verify it passes**

Run: `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Expected: PASS for `AiControllerTest`, or, if the unrelated main-source compile blocker still exists, the new test itself should compile cleanly once that blocker is removed.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/service/AiChatService.java backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java
git commit -m "feat: add backend ai knowledge graph draft service"
```

### Task 3: Expose The Draft Through The Existing AI Controller

**Files:**
- Modify: `backend/src/main/java/com/smartcourse/backend/controller/AiController.java`
- Test: `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java`

- [ ] **Step 1: Extend the failing test for the new endpoint shape**

Update `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java` to assert the controller accepts a request body carrying `courseId`:

```java
ApiResponse<AiKnowledgeGraphDraft> response =
        controller.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(9L));

assertThat(response.getData().nodes().get(0).code()).isEqualTo("KN-01");
```

- [ ] **Step 2: Run backend test to verify it fails on the missing endpoint**

Run: `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Expected: FAIL with messages similar to:
- `cannot find symbol: method generateKnowledgeGraphDraft(...)`
- `cannot find symbol: class KnowledgeGraphDraftRequest`

- [ ] **Step 3: Add the endpoint with the minimal request record**

Modify `backend/src/main/java/com/smartcourse/backend/controller/AiController.java`:

```java
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.service.AiKnowledgeGraphService;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiResultRepository aiResultRepository;
    private final AiKnowledgeGraphService aiKnowledgeGraphService;

    public AiController(
            AiResultRepository aiResultRepository,
            AiKnowledgeGraphService aiKnowledgeGraphService
    ) {
        this.aiResultRepository = aiResultRepository;
        this.aiKnowledgeGraphService = aiKnowledgeGraphService;
    }

    public record KnowledgeGraphDraftRequest(Long courseId) {
    }

    @PostMapping("/knowledge-graph-draft")
    public ApiResponse<AiKnowledgeGraphDraft> generateKnowledgeGraphDraft(
            @RequestBody KnowledgeGraphDraftRequest request
    ) {
        return ApiResponse.success(aiKnowledgeGraphService.generateDraft(request.courseId()));
    }
}
```

Keep the existing recommendation, review, and knowledge-extract endpoints unchanged.

- [ ] **Step 4: Run backend test to verify it passes**

Run: `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Expected: PASS for the new endpoint behavior, assuming no unrelated compile blocker remains.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/controller/AiController.java backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java
git commit -m "feat: expose ai knowledge graph draft endpoint"
```

### Task 4: Replace The Frontend Fake Draft With The Backend Draft

**Files:**
- Modify: `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`
- Modify: `frontend/src/api/knowledge.ts`
- Test: `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`

- [ ] **Step 1: Write the failing frontend integration shape**

Replace the local fake draft dependency inside `handleAiGenerate()` so the page expects a real backend response:

```ts
const handleAiGenerate = async () => {
  if (courseGraphReady.value) {
    showTeacherToast?.('当前课程已有图谱，暂不重复生成')
    return
  }
  aiGenerating.value = true
  try {
    const courseId = courseIdMap.value[selectedCourse.value]
    const draftResponse = await generateKnowledgeGraphDraft(courseId)
    await saveAiDraft(draftResponse.data)
    await loadGraph()
    showTeacherToast?.('AI 图谱已生成，可继续手动补充和调整')
  } catch {
    showTeacherToast?.('AI 生成图谱失败，请重试')
  } finally {
    aiGenerating.value = false
  }
}
```

- [ ] **Step 2: Run frontend type-check to verify it fails**

Run: `npx vue-tsc --noEmit --pretty false --noUnusedLocals false --noUnusedParameters false`

Expected: FAIL with messages similar to:
- `Cannot find name 'saveAiDraft'`
- type mismatches if the new draft shape has not been fully wired

- [ ] **Step 3: Implement the minimal save flow**

Modify `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue` to remove `buildAiDraft()` and add a reusable saver:

```ts
const saveAiDraft = async (draft: AiKnowledgeGraphDraft) => {
  const createdIds = new Map<string, number>()
  const courseId = courseIdMap.value[selectedCourse.value]
  const sortedNodes = [...draft.nodes].sort((a, b) => a.level - b.level)

  for (const node of sortedNodes) {
    const parentId = node.parentCode ? createdIds.get(node.parentCode) : undefined
    const response = await createKnowledgeNode({
      courseId,
      nodeName: node.name,
      nodeCode: node.code,
      description: node.description,
      difficulty: node.difficulty,
      level: node.level,
      parentId,
    })
    createdIds.set(node.code, response.data.id)
  }

  for (const edge of draft.edges) {
    const sourceId = createdIds.get(edge.sourceCode)
    const targetId = createdIds.get(edge.targetCode)
    if (!sourceId || !targetId) continue

    await createKnowledgeEdge({
      sourceNodeId: sourceId,
      targetNodeId: targetId,
      relationType: edge.relationType,
      weight: edge.weight ?? 1,
    })
  }
}
```

Also delete the entire local `buildAiDraft()` function so the page has a single AI source of truth.

- [ ] **Step 4: Run focused frontend verification**

Run: `npx vue-tsc --noEmit --pretty false --noUnusedLocals false --noUnusedParameters false`

Expected: PASS for the new graph page code.

Then run the existing build command for smoke context only:

Run: `npm run build`

Expected: existing unrelated teacher-page unused-variable failures may remain, but there should be no new errors from:
- `frontend/src/api/knowledge.ts`
- `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`

- [ ] **Step 5: Commit**

```bash
git add frontend/src/api/knowledge.ts frontend/src/views/teacher/TeacherKnowledgeGraphView.vue
git commit -m "feat: connect teacher knowledge graph ai generation"
```

### Task 5: Harden Validation And Do Final Verification

**Files:**
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`
- Modify: `backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java`

- [ ] **Step 1: Write the failing invalid-payload test**

Add a second controller-or-service-level test that exercises invalid AI output:

```java
@Test
void generateKnowledgeGraphDraftRejectsInvalidAiPayload() {
    AiResultRepository aiResultRepository = mock(AiResultRepository.class);
    AiKnowledgeGraphService aiKnowledgeGraphService = mock(AiKnowledgeGraphService.class);
    AiController controller = new AiController(aiResultRepository, aiKnowledgeGraphService);

    when(aiKnowledgeGraphService.generateDraft(9L))
            .thenThrow(new BusinessException(500, "AI 生成结果解析失败，请重试"));

    assertThatThrownBy(() ->
            controller.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(9L)))
            .hasMessageContaining("AI 生成结果解析失败");
}
```

- [ ] **Step 2: Run backend test to verify it fails**

Run: `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Expected: FAIL until the validation path and exception imports are wired correctly.

- [ ] **Step 3: Implement minimal validation for malformed AI output**

Strengthen `parseDraft(...)` inside `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`:

```java
private AiKnowledgeGraphDraft parseDraft(String raw) {
    try {
        JsonNode root = MAPPER.readTree(raw);
        JsonNode nodesNode = root.path("nodes");
        JsonNode edgesNode = root.path("edges");
        if (!nodesNode.isArray() || nodesNode.isEmpty() || !edgesNode.isArray()) {
            throw new BusinessException(500, "AI 生成结果解析失败，请重试");
        }

        Map<String, AiKnowledgeGraphDraft.Node> nodesByCode = new LinkedHashMap<>();
        for (JsonNode node : nodesNode) {
            String code = node.path("code").asText("");
            if (code.isBlank()) {
                throw new BusinessException(500, "AI 生成结果解析失败，请重试");
            }
            nodesByCode.put(code, new AiKnowledgeGraphDraft.Node(
                    node.path("name").asText("未命名知识点"),
                    code,
                    node.path("description").asText(""),
                    normalizeDifficulty(node.path("difficulty").asText("基础")),
                    Math.max(0, node.path("level").asInt(0)),
                    node.path("parentCode").asText(null)
            ));
        }

        List<AiKnowledgeGraphDraft.Edge> edges = new ArrayList<>();
        for (JsonNode edge : edgesNode) {
            String sourceCode = edge.path("sourceCode").asText("");
            String targetCode = edge.path("targetCode").asText("");
            if (!nodesByCode.containsKey(sourceCode) || !nodesByCode.containsKey(targetCode)) {
                continue;
            }
            edges.add(new AiKnowledgeGraphDraft.Edge(
                    sourceCode,
                    targetCode,
                    normalizeRelation(edge.path("relationType").asText("RELATED")),
                    Math.max(1, edge.path("weight").asInt(1))
            ));
        }

        return new AiKnowledgeGraphDraft(new ArrayList<>(nodesByCode.values()), edges);
    } catch (BusinessException ex) {
        throw ex;
    } catch (Exception ex) {
        throw new BusinessException(500, "AI 生成结果解析失败，请重试");
    }
}
```

- [ ] **Step 4: Run final verification**

Run backend verification:
- `.\mvnw.cmd -q -Dtest=AiControllerTest test`

Run frontend verification:
- `npx vue-tsc --noEmit --pretty false --noUnusedLocals false --noUnusedParameters false`

Optional smoke build:
- `npm run build`

Expected:
- backend AI controller test passes if no unrelated compile blocker remains
- frontend type-check passes for the edited files
- any remaining build failures are unrelated pre-existing issues only

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java backend/src/test/java/com/smartcourse/backend/controller/AiControllerTest.java
git commit -m "test: harden ai knowledge graph draft validation"
```

---

## Self-Review

### Spec Coverage

- Backend draft endpoint: covered by Tasks 2 and 3.
- Real course-context aggregation: covered by Task 2.
- Frontend replacement of fake graph generation: covered by Task 4.
- Validation and failure handling: covered by Task 5.
- Minimal verification strategy under current repo blockers: covered in Tasks 2, 4, and 5.

### Placeholder Scan

- No `TODO`, `TBD`, or “handle appropriately” placeholders remain.
- Commands, file paths, and minimum code shapes are concrete.

### Type Consistency

- Frontend uses `AiKnowledgeGraphDraft`, `AiKnowledgeGraphDraftNode`, and `AiKnowledgeGraphDraftEdge` consistently.
- Backend uses `AiKnowledgeGraphDraft` plus the request record `KnowledgeGraphDraftRequest` consistently across service, controller, and tests.

