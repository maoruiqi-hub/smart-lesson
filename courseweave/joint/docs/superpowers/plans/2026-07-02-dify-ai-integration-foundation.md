# Dify AI Integration Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the project's direct model calls with a local Dify + Ollama integration for student chat, teacher knowledge-graph generation, and teacher course-catalog generation, while keeping the current frontend entry points unchanged.

**Architecture:** Keep the Vue and HarmonyOS pages calling the existing backend AI endpoints. Add a Dify bridge in the Spring Boot backend so `/api/ai/chat`, `/api/ai/knowledge-graph-draft`, and `/api/ai/course-catalog-draft` can delegate to published Dify apps or workflows backed by Ollama models and Dify knowledge bases. Scope this plan to the integration foundation only; SQL workflow analytics and MCP agent orchestration should be split into follow-up plans after the base path is stable.

**Tech Stack:** Docker Compose, Dify Community Edition, Ollama, Spring Boot, Java 17, Vue 3, TypeScript, Element Plus

---

## File Structure

### Create

- `infra/dify/docker-compose.yml`
- `infra/dify/.env.example`
- `docs/dify-local-setup.md`
- `backend/src/main/java/com/smartcourse/backend/service/DifyGatewayService.java`
- `backend/src/main/java/com/smartcourse/backend/config/AiProviderProperties.java`

### Modify

- `backend/src/main/resources/application.properties`
- `backend/config/application.properties.example`
- `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`
- `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`
- `backend/src/main/java/com/smartcourse/backend/service/AiCourseCatalogService.java`
- `backend/src/main/java/com/smartcourse/backend/controller/AiChatController.java`
- `docs/AI智慧课程产品需求.md`

### Existing Files To Read During Execution

- `backend/docker-compose.yml`
- `backend/src/main/java/com/smartcourse/backend/controller/AiController.java`
- `frontend/src/api/ai.ts`
- `frontend/src/views/student/StudentAiAssistantView.vue`
- `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`
- `frontend/src/views/teacher/TeacherCourseCatalogView.vue`

### Scope Notes

- Do not change the existing frontend route structure for student AI chat or teacher AI tools in this plan.
- Do not add SQL executor pages or MCP server code in this plan.
- Keep the current direct provider path available as a fallback until Dify verification passes.

---

### Task 1: Prepare Local Dify And Ollama Runtime

**Files:**
- Create: `infra/dify/docker-compose.yml`
- Create: `infra/dify/.env.example`
- Create: `docs/dify-local-setup.md`
- Modify: `docs/AI智慧课程产品需求.md`

- [ ] **Step 1: Add a repo-owned Dify bootstrap**

Create `infra/dify/docker-compose.yml` as a thin wrapper note that points developers to the official Dify Docker stack and reserves a stable local folder in this repo:

```yaml
services:
  dify-note:
    image: alpine:3.20
    command:
      - /bin/sh
      - -c
      - |
        echo "Use the official langgenius/dify docker stack here."
        echo "Copy the upstream docker files into this folder before first run."
        tail -f /dev/null
```

- [ ] **Step 2: Add local environment placeholders**

Create `infra/dify/.env.example` with the keys the team must fill before booting the stack:

```env
DIFY_PORT=80
DIFY_APP_URL=http://localhost
OLLAMA_BASE_URL=http://host.docker.internal:11434
SMART_COURSE_CHAT_APP_KEY=
SMART_COURSE_GRAPH_WORKFLOW_KEY=
SMART_COURSE_CATALOG_WORKFLOW_KEY=
```

- [ ] **Step 3: Document the one-machine setup flow**

Create `docs/dify-local-setup.md` with the exact order:

```md
1. Install Docker Desktop on Windows.
2. Clone `langgenius/dify`, enter its `docker/` directory, copy `.env.example` to `.env`, and start it with `docker compose up -d`.
3. Open `http://localhost/install` and finish the admin initialization.
4. Install Ollama on Windows, start the Ollama service, and pull the model you want to expose to Dify.
5. In Dify Workspace Settings -> Model Providers, add Ollama and point it to `http://host.docker.internal:11434`.
6. Publish one Chat app for student Q&A, one Workflow for knowledge graph JSON, and one Workflow for course catalog JSON.
7. Copy the generated Dify API keys into the backend environment variables.
```

- [ ] **Step 4: Update product docs with the narrowed delivery**

Append a short “Dify integration foundation” note to `docs/AI智慧课程产品需求.md`:

```md
## Dify 集成基础版

- 学生端 AI 助手改为通过 Dify Chat App 提供问答能力。
- 教师端知识图谱生成改为通过 Dify Workflow 输出结构化 JSON。
- 教师端课程大纲识别改为通过 Dify Workflow 输出章节点和节节点。
- 本阶段不包含 SQL 执行器页面和 MCP Agent 集成。
```

- [ ] **Step 5: Verify the setup doc is internally consistent**

Run a manual read-through and confirm the sequence does not ask the reader to use app keys before the Dify apps are created.

- [ ] **Step 6: Commit**

```bash
git add infra/dify/docker-compose.yml infra/dify/.env.example docs/dify-local-setup.md docs/AI智慧课程产品需求.md
git commit -m "docs: add dify integration foundation plan"
```

### Task 2: Add Backend Provider Configuration And Fallback Switch

**Files:**
- Create: `backend/src/main/java/com/smartcourse/backend/config/AiProviderProperties.java`
- Modify: `backend/src/main/resources/application.properties`
- Modify: `backend/config/application.properties.example`
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`

- [ ] **Step 1: Define backend AI provider properties**

Create `backend/src/main/java/com/smartcourse/backend/config/AiProviderProperties.java`:

```java
package com.smartcourse.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-course.ai")
public record AiProviderProperties(
        String provider,
        String difyBaseUrl,
        String chatAppKey,
        String graphWorkflowKey,
        String catalogWorkflowKey
) {
    public boolean useDify() {
        return "dify".equalsIgnoreCase(provider);
    }
}
```

- [ ] **Step 2: Add environment-based defaults**

Modify `backend/src/main/resources/application.properties`:

```properties
smart-course.ai.provider=${SMART_COURSE_AI_PROVIDER:openai-compatible}
smart-course.ai.dify-base-url=${SMART_COURSE_DIFY_BASE_URL:http://localhost/v1}
smart-course.ai.chat-app-key=${SMART_COURSE_DIFY_CHAT_APP_KEY:}
smart-course.ai.graph-workflow-key=${SMART_COURSE_DIFY_GRAPH_WORKFLOW_KEY:}
smart-course.ai.catalog-workflow-key=${SMART_COURSE_DIFY_CATALOG_WORKFLOW_KEY:}
```

- [ ] **Step 3: Document local example values**

Modify `backend/config/application.properties.example`:

```properties
smart-course.ai.provider=dify
smart-course.ai.dify-base-url=http://localhost/v1
smart-course.ai.chat-app-key=app-xxxxxxxx
smart-course.ai.graph-workflow-key=app-xxxxxxxx
smart-course.ai.catalog-workflow-key=app-xxxxxxxx
```

- [ ] **Step 4: Wire the config into Spring**

Update `AiChatService.java` constructor wiring so the service can branch on `AiProviderProperties.useDify()` and preserve the current direct-provider logic when the property is not `dify`.

- [ ] **Step 5: Verify the app still boots with the old provider**

Run the backend with `SMART_COURSE_AI_PROVIDER=openai-compatible` and confirm no startup failure is introduced by the new properties.

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/config/AiProviderProperties.java backend/src/main/resources/application.properties backend/config/application.properties.example backend/src/main/java/com/smartcourse/backend/service/AiChatService.java
git commit -m "feat: add ai provider switch for dify integration"
```

### Task 3: Add A Shared Dify Gateway Service

**Files:**
- Create: `backend/src/main/java/com/smartcourse/backend/service/DifyGatewayService.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`

- [ ] **Step 1: Add a dedicated Dify HTTP client service**

Create `backend/src/main/java/com/smartcourse/backend/service/DifyGatewayService.java` with methods for chat apps and workflows:

```java
public String sendChatMessage(String apiKey, String message, String contextJson) { ... }
public String runWorkflow(String apiKey, Map<String, Object> inputs) { ... }
```

Each method should:

- POST to the Dify REST API under `/chat-messages` or `/workflows/run`
- send `Authorization: Bearer <app-key>`
- use `response_mode` = `blocking` first
- throw `BusinessException` with a user-readable message when Dify returns non-200

- [ ] **Step 2: Normalize Dify inputs**

In the gateway service, send backend-prepared inputs under stable keys:

```json
{
  "query": "学生提问",
  "context": "课程与学情摘要"
}
```

for chat, and:

```json
{
  "course_name": "Python 编程基础",
  "class_name": "计科 2201",
  "semester": "2026 春",
  "outline_text": "......"
}
```

for workflows.

- [ ] **Step 3: Keep current direct completion support intact**

Do not delete the existing `HttpClient` implementation in `AiChatService.java`; instead, call `DifyGatewayService` only when `smart-course.ai.provider=dify`.

- [ ] **Step 4: Verify failure messages**

Force a missing app key and confirm the backend returns a clear message such as “Dify 应用未配置”.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/service/DifyGatewayService.java backend/src/main/java/com/smartcourse/backend/service/AiChatService.java
git commit -m "feat: add dify gateway service"
```

### Task 4: Route Student AI Chat Through Dify Chat App

**Files:**
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiChatService.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/controller/AiChatController.java`
- Read: `frontend/src/api/ai.ts`
- Read: `frontend/src/views/student/StudentAiAssistantView.vue`

- [ ] **Step 1: Preserve the current frontend contract**

Keep `/api/ai/chat` returning:

```json
{ "reply": "..." }
```

and keep `/api/ai/chat/stream` available, even if the first Dify version internally uses blocking mode and emits chunked text from a completed response.

- [ ] **Step 2: Implement the Dify branch in `AiChatService`**

When the provider is `dify`, convert the current `context` string into a workflow-safe string and call the chat app through `DifyGatewayService.sendChatMessage(...)`.

- [ ] **Step 3: Keep the frontend unchanged**

Do not modify `frontend/src/api/ai.ts` or `frontend/src/views/student/StudentAiAssistantView.vue` in the foundation pass unless response parsing proves incompatible.

- [ ] **Step 4: Verify student AI chat end to end**

Manual check:

```text
1. Log into the web student app.
2. Open the AI assistant page.
3. Ask “分析我的学习情况”.
4. Confirm the answer references either course context or report context from the existing frontend payload.
```

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/service/AiChatService.java backend/src/main/java/com/smartcourse/backend/controller/AiChatController.java
git commit -m "feat: route student ai chat through dify"
```

### Task 5: Route Teacher Knowledge Graph And Catalog Generation Through Dify Workflows

**Files:**
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/service/AiCourseCatalogService.java`
- Read: `backend/src/main/java/com/smartcourse/backend/controller/AiController.java`
- Read: `frontend/src/views/teacher/TeacherKnowledgeGraphView.vue`
- Read: `frontend/src/views/teacher/TeacherCourseCatalogView.vue`

- [ ] **Step 1: Keep the existing response contracts**

Do not change `AiKnowledgeGraphDraft` or `AiCourseCatalogDraft`.

- [ ] **Step 2: Replace raw model calls with workflow calls**

In `AiKnowledgeGraphService.java`, when the provider is `dify`, send structured workflow inputs instead of building one large user prompt:

```java
Map<String, Object> inputs = Map.of(
    "course_name", courseName,
    "class_name", className,
    "semester", semester
);
```

In `AiCourseCatalogService.java`, send:

```java
Map<String, Object> inputs = Map.of(
    "course_name", resolveCourseName(teachingClass),
    "class_name", nullToEmpty(teachingClass.getClassName()),
    "semester", nullToEmpty(teachingClass.getSemester()),
    "outline_text", outlineText
);
```

- [ ] **Step 3: Reuse existing parsing and validation**

Leave the current `parseDraft(...)` logic in place so Dify output is still validated before it reaches the frontend.

- [ ] **Step 4: Verify both teacher tools without frontend rewrites**

Manual check:

```text
1. Open the teacher knowledge graph page and trigger AI generation.
2. Confirm nodes and edges are still saved through the existing sequential frontend flow.
3. Open the teacher course catalog page and upload an outline file.
4. Confirm chapter and section nodes are generated in the current UI.
```

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java backend/src/main/java/com/smartcourse/backend/service/AiCourseCatalogService.java
git commit -m "feat: route teacher ai generation through dify workflows"
```

### Task 6: Verification And Handoff

**Files:**
- Modify as needed: `docs/dify-local-setup.md`

- [ ] **Step 1: Backend smoke verification**

Run focused backend checks for:

```bash
./mvnw -q -DskipTests package
```

or on Windows:

```bash
.\mvnw.cmd -q -DskipTests package
```

Expected: the backend builds with either `SMART_COURSE_AI_PROVIDER=openai-compatible` or `SMART_COURSE_AI_PROVIDER=dify`.

- [ ] **Step 2: Frontend smoke verification**

Run the existing frontend and confirm there are no contract changes required on:

- student AI assistant
- teacher knowledge graph
- teacher course catalog

- [ ] **Step 3: Document remaining phase-two work**

Add a short note to `docs/dify-local-setup.md` listing deferred items:

```md
- SQL 执行器工作流与教师数据分析页
- 基于课程资源自动入库的 Dify 知识库同步
- MCP Server 与 Agent 工具编排
```

- [ ] **Step 4: Commit**

```bash
git add docs/dify-local-setup.md
git commit -m "docs: capture dify verification and next phase"
```

## Follow-Up Plan Split

After this foundation is stable, create separate plans for:

1. Dify knowledge-base synchronization from course resources.
2. Dify SQL workflow integration for teacher analytics.
3. MCP-based agent tools and external-system orchestration.
