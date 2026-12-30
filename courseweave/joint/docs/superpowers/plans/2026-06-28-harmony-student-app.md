# Harmony Student App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a complete, polished HarmonyOS student app flow covering auth, dashboard, courses, tasks, resources, reports, Q&A, profile, and settings.

**Architecture:** Keep the current ArkTS page-based structure and add focused shared UI/data helpers under `entry/src/main/ets`. Existing backend services remain the source for auth, courses, videos, and tasks; demo-only report, Q&A, and resource interactions stay local and easy to replace later.

**Tech Stack:** HarmonyOS ArkTS, ArkUI declarative components, existing `HttpUtil`, `AuthService`, `CourseService`, `TaskService`, and router page registration in `main_pages.json`.

---

## File Structure

- Create `frontend_honmors_second/entry/src/main/ets/common/StudentMockData.ets` for local report, Q&A, quick actions, and fallback demo data.
- Create `frontend_honmors_second/entry/src/main/ets/components/StudentUi.ets` for reusable page chrome, state tags, section cards, empty states, and action buttons.
- Modify `frontend_honmors_second/entry/src/main/ets/common/Constants.ets` to add student app tokens and small helper colors.
- Modify `frontend_honmors_second/entry/src/main/ets/pages/LoginPage.ets` and `RegisterPage.ets` for polished auth pages and clearer validation.
- Replace `frontend_honmors_second/entry/src/main/ets/pages/MainTabPage.ets` with the complete four-tab student shell.
- Modify `frontend_honmors_second/entry/src/main/ets/pages/CourseDetail.ets` and `VideoPlayerView.ets` for consistent detail and video learning UI.
- Create `frontend_honmors_second/entry/src/main/ets/pages/TaskDetailPage.ets`, `ResourcesPage.ets`, `ReportPage.ets`, `QaPage.ets`, and `SettingsPage.ets`.
- Modify `frontend_honmors_second/entry/src/main/resources/base/profile/main_pages.json` to register every new page and remove no existing page.

## Tasks

### Task 1: Shared Theme, UI Builders, And Demo Data

**Files:**
- Modify: `frontend_honmors_second/entry/src/main/ets/common/Constants.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/common/StudentMockData.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/components/StudentUi.ets`

- [ ] **Step 1: Extend constants**

Add neutral, tint, and status colors to `Constants` while preserving existing names:

```ts
static readonly PRIMARY_TINT: string = '#EEF4FF';
static readonly PRIMARY_SOFT: string = '#DDE8FF';
static readonly WARNING_TINT: string = '#FFF4E8';
static readonly SUCCESS_TINT: string = '#EAFBF4';
static readonly DANGER_TINT: string = '#FFF0F0';
static readonly CARD_BORDER: string = '#E6EBF2';
static readonly BG_MUTED: string = '#F8FAFD';
static readonly TEXT_MUTED: string = '#64748B';
```

- [ ] **Step 2: Add mock data helper**

Create `StudentMockData.ets` with exported interfaces and arrays for quick actions, report metrics, weak points, Q&A messages, and resource filters. Include a `getGreeting()` helper returning `上午好`, `下午好`, or `晚上好` based on the current hour.

- [ ] **Step 3: Add shared UI builders**

Create `StudentUi.ets` exporting a `StudentUi` class with static helpers:

```ts
export class StudentUi {
  static statusBg(status: string): string
  static statusColor(status: string): string
  static resourceColor(type: string): string
  static resourceLabel(type: string): string
  static courseName(courseInfo: Record<string, Object>, fallback: string): string
}
```

These helpers must not import page state. They only map values to labels and colors.

- [ ] **Step 4: Verify no imports break**

Run: `Get-ChildItem frontend_honmors_second/entry/src/main/ets -Recurse -Filter *.ets | Select-String -Pattern "StudentUi|StudentMockData"`

Expected: the new helpers are visible only where added in later tasks.

### Task 2: Auth Pages Polish

**Files:**
- Modify: `frontend_honmors_second/entry/src/main/ets/pages/LoginPage.ets`
- Modify: `frontend_honmors_second/entry/src/main/ets/pages/RegisterPage.ets`

- [ ] **Step 1: Rewrite login layout**

Keep `handleLogin()` behavior. Replace the visual layout with a scrollable page: compact brand hero, form card, username/password fields, error banner, primary login button, and register link. Use `Constants.PRIMARY_COLOR`, `Constants.PRIMARY_TINT`, and no emoji.

- [ ] **Step 2: Improve login validation text**

Before calling the API, trim username and check password:

```ts
if (!this.username.trim()) {
  this.errorMsg = '请输入学号或账号';
  return;
}
if (!this.password.trim()) {
  this.errorMsg = '请输入密码';
  return;
}
```

- [ ] **Step 3: Rewrite register layout**

Keep `handleSendCode()` and `handleRegister()` behavior. Use a consistent top bar, progress hint, grouped form sections, and a fixed primary register button inside scroll content. The send-code button must show `发送中...` while `isSendingCode` is true and `${countdown}s` while counting down.

- [ ] **Step 4: Verify auth routing**

Search for routes:

Run: `Select-String -Path frontend_honmors_second/entry/src/main/ets/pages/*.ets -Pattern "RegisterPage|MainTabPage|LoginPage"`

Expected: login can route to register and successful auth routes to `pages/MainTabPage`.

### Task 3: Complete Main Student Shell

**Files:**
- Modify: `frontend_honmors_second/entry/src/main/ets/pages/MainTabPage.ets`

- [ ] **Step 1: Replace bottom navigation**

Use four tabs: `home`, `courses`, `tasks`, `mine`. Each tab uses a short text symbol from `['⌂', '▤', '✓', '○']` or simple text marks, not emoji. Active tab uses a pill tint behind the symbol and `Constants.PRIMARY_COLOR`.

- [ ] **Step 2: Build home content**

Home must include greeting, learner card, three metrics, today tasks, continue learning, reminders, and quick actions. Quick actions route to:

```ts
pages/ResourcesPage
pages/ReportPage
pages/QaPage
```

- [ ] **Step 3: Build courses content**

Courses tab must show course cards with name, semester, class, videos/resources/tasks counts, progress, and a join-by-invite form. The join form uses `CourseService.joinByInviteCode()` and reloads courses on success.

- [ ] **Step 4: Build tasks content**

Tasks tab must include filters `全部`, `待完成`, `已完成`, `已逾期`. Clicking a task routes to:

```ts
router.pushUrl({ url: 'pages/TaskDetailPage', params: { taskId: task.id } });
```

- [ ] **Step 5: Build mine content**

Mine tab must show profile, school/student number, learning summary, and menu rows for report, Q&A, settings, and logout. Logout clears auth and replaces URL with `pages/LoginPage`.

- [ ] **Step 6: Verify page state**

Run a static search:

Run: `Select-String -Path frontend_honmors_second/entry/src/main/ets/pages/MainTabPage.ets -Pattern "ResourcesPage|ReportPage|QaPage|TaskDetailPage|SettingsPage|joinByInviteCode"`

Expected: all route names and join method are present.

### Task 4: Course Detail And Video Learning Polish

**Files:**
- Modify: `frontend_honmors_second/entry/src/main/ets/pages/CourseDetail.ets`
- Modify: `frontend_honmors_second/entry/src/main/ets/pages/VideoPlayerView.ets`

- [ ] **Step 1: Polish course hero and sections**

Course detail must show a hero summary, segmented section headings, video list, task list, and resource list. Task rows route to `TaskDetailPage`; resource rows show a lightweight feedback message by updating local `toastMsg`.

- [ ] **Step 2: Keep video routing**

Video rows route to:

```ts
router.pushUrl({
  url: 'pages/VideoPlayerView',
  params: { videoId: video.id, classId: this.classId }
});
```

- [ ] **Step 3: Polish video player page**

Video player must include a dark playback stage, play/pause toggle, progress bar, video info, learning notes card, and progress stats. `simulateProgress()` remains local but must not create runaway intervals when toggled repeatedly.

- [ ] **Step 4: Verify detail routes**

Run: `Select-String -Path frontend_honmors_second/entry/src/main/ets/pages/CourseDetail.ets,frontend_honmors_second/entry/src/main/ets/pages/VideoPlayerView.ets -Pattern "TaskDetailPage|VideoPlayerView|simulateProgress"`

Expected: task route, video route, and progress simulation exist once in the right pages.

### Task 5: New Student Pages

**Files:**
- Create: `frontend_honmors_second/entry/src/main/ets/pages/TaskDetailPage.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/pages/ResourcesPage.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/pages/ReportPage.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/pages/QaPage.ets`
- Create: `frontend_honmors_second/entry/src/main/ets/pages/SettingsPage.ets`

- [ ] **Step 1: Add task detail page**

Read `taskId` from router params. Load `TaskService.getTaskDetail(taskId)`. Provide text submission with validation. On submit call:

```ts
await TaskService.submitTask(this.taskId, {
  studentId: this.user?.id || 0,
  submitText: this.submitText.trim(),
  submitFileUrl: '',
  submitFileName: ''
});
```

Then set `submitted = true` and show `提交成功，老师批改后会显示反馈`.

- [ ] **Step 2: Add resources page**

Load courses through `CourseService.getMyCourses()`. For each course, show demo resources when no outline is available; if a course is clicked, route to `CourseDetail` with `classId`. Filter chips include `全部`, `课件`, `文档`, `代码`, `链接`.

- [ ] **Step 3: Add report page**

Use `StudentMockData` for report metrics, course progress summaries, weak-point suggestions, and weekly learning bars. Include a clear note that recommendations are generated from recent learning behavior.

- [ ] **Step 4: Add Q&A page**

Use local Q&A messages from `StudentMockData`. A text input appends the student question and then appends a simulated assistant answer. Empty input shows `请输入你的问题`.

- [ ] **Step 5: Add settings page**

Load cached user. Allow editing real name and email in local fields. Save calls `AuthService.updateProfile()` and updates `successMsg`; password section calls `AuthService.changePassword()` after checking fields.

- [ ] **Step 6: Verify new page names**

Run: `Get-ChildItem frontend_honmors_second/entry/src/main/ets/pages -Filter *.ets | Select-Object -ExpandProperty Name`

Expected: `TaskDetailPage.ets`, `ResourcesPage.ets`, `ReportPage.ets`, `QaPage.ets`, and `SettingsPage.ets` are listed.

### Task 6: Route Registration And Static Verification

**Files:**
- Modify: `frontend_honmors_second/entry/src/main/resources/base/profile/main_pages.json`

- [ ] **Step 1: Register routes**

Ensure `src` contains:

```json
[
  "pages/LoginPage",
  "pages/RegisterPage",
  "pages/MainTabPage",
  "pages/Index",
  "pages/CourseDetail",
  "pages/VideoPlayerView",
  "pages/TaskDetailPage",
  "pages/ResourcesPage",
  "pages/ReportPage",
  "pages/QaPage",
  "pages/SettingsPage"
]
```

- [ ] **Step 2: Scan for missing route files**

Run: `Get-Content frontend_honmors_second/entry/src/main/resources/base/profile/main_pages.json`

Expected: every newly added page is registered exactly once.

- [ ] **Step 3: Run text-level sanity checks**

Run: `Select-String -Path frontend_honmors_second/entry/src/main/ets/pages/*.ets -Pattern "TODO|暂未|emoji|🐾|🏠|📚|📝|👤"`

Expected: no old emoji nav symbols and no unfinished TODO markers remain in student-facing pages.

- [ ] **Step 4: Check Git diff**

Run: `git diff -- frontend_honmors_second/entry/src/main/ets frontend_honmors_second/entry/src/main/resources/base/profile/main_pages.json`

Expected: diff only contains planned student app files and route registration.

## Self-Review

- Spec coverage: all pages listed in the approved design are covered by Tasks 2 through 6.
- Placeholder scan: the plan contains no TBD items. The word “demo” means deliberate local data for missing interfaces.
- Type consistency: route names match Harmony page files; service method names match existing `AuthService`, `CourseService`, and `TaskService`.
