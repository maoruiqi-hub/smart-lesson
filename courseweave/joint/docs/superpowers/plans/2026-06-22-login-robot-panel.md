# Login Robot Panel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the login page's left decorative card with a robot brand panel and remove the right-side square "文" logo.

**Architecture:** Keep the change local to `frontend/src/views/auth/LoginView.vue`. The template remains a two-panel login layout; only decorative markup and scoped CSS change, while form state and submit behavior stay untouched.

**Tech Stack:** Vue 3 single-file component, scoped CSS, Vite build.

---

### Task 1: Update Login Visual Markup

**Files:**
- Modify: `frontend/src/views/auth/LoginView.vue`

- [ ] **Step 1: Verify current target markup**

Run: `Get-Content -LiteralPath 'frontend\src\views\auth\LoginView.vue'`

Expected: The file contains `.decorative-card` inside `.left-panel` and `.brand-logo` inside `.form-header`.

- [ ] **Step 2: Replace the left decorative card markup**

Replace the existing `.decorative-card` contents with semantic decorative structure:

```vue
<div class="robot-brand-card" aria-hidden="true">
  <div class="brand-strip">
    <span class="platform-icon"></span>
    <span>文枢智慧课程平台</span>
  </div>
  <div class="robot-stage">
    <div class="orbit orbit-outer"></div>
    <div class="orbit orbit-inner"></div>
    <div class="robot-glow"></div>
    <div class="robot">
      <span class="robot-ear robot-ear-left"></span>
      <span class="robot-ear robot-ear-right"></span>
      <div class="robot-face">
        <span></span>
        <span></span>
      </div>
    </div>
  </div>
  <div class="brand-caption">
    <h1>文枢</h1>
    <p>课程学习与教学管理入口</p>
  </div>
</div>
```

- [ ] **Step 3: Remove the right-side logo markup**

Delete this line from `.form-header`:

```vue
<div class="brand-logo">文</div>
```

- [ ] **Step 4: Replace scoped CSS for the left visual**

Remove styles for `.decorative-card`, `.orb`, `.card-glass-content`, `.chip-icon`, `.card-bottom`, and `.brand-logo`. Add scoped CSS for `.robot-brand-card`, `.brand-strip`, `.platform-icon`, `.robot-stage`, `.orbit`, `.robot-glow`, `.robot`, `.robot-ear`, `.robot-face`, and `.brand-caption`.

- [ ] **Step 5: Verify build**

Run: `npm run build` in `frontend`.

Expected: Vue typecheck and Vite build finish with exit code 0.
