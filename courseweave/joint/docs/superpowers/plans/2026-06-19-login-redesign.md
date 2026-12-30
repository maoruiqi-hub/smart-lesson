# 登录页精简重新设计 — 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 将登录页从左右两栏带大量文案的布局，改造为居中卡片布局，删除所有多余文字

**Architecture:** 仅修改 `LoginView.vue` 一个文件。保持 Vue 3 `<script setup>` + 内联 scoped CSS 结构不变，script 逻辑不变，只重写 template 和 style。

**Tech Stack:** Vue 3 + TypeScript + Vite + 内联 CSS（OKLCH 色值）

---

### Task 1: 重写 LoginView.vue — 居中卡片布局

**Files:**
- Modify: `frontend/src/views/auth/LoginView.vue`（全部重写 template 和 style，保留 script）

- [ ] **Step 1: 替换 template 为居中卡片结构**

将 template 整体替换为：

```vue
<template>
  <main class="login-page">
    <div class="login-card">
      <section class="form-section" aria-labelledby="login-title">
        <h2 id="login-title">登录</h2>

        <form class="login-form" @submit.prevent="handleSubmit">
          <label class="field">
            <span>账号</span>
            <input
              v-model="account"
              type="text"
              name="account"
              autocomplete="username"
              placeholder="工号或学号"
            />
          </label>

          <label class="field">
            <span>密码</span>
            <input
              v-model="password"
              type="password"
              name="password"
              autocomplete="current-password"
              placeholder="密码"
            />
          </label>

          <div class="form-options">
            <label class="remember">
              <input v-model="remember" type="checkbox" />
              <span>记住登录状态</span>
            </label>
            <button class="link-button" type="button">忘记密码</button>
          </div>

          <p v-if="errorMessage" class="form-message" role="alert">{{ errorMessage }}</p>

          <button class="submit-button" type="submit" :disabled="isSubmitting">
            <span v-if="isSubmitting" class="loading-dot" aria-hidden="true"></span>
            {{ isSubmitting ? '正在登录' : '登录文枢' }}
          </button>
        </form>
      </section>

      <aside class="brand-section" aria-label="文枢品牌">
        <div class="brand-mark" aria-hidden="true">文</div>
        <p class="brand-name">文枢</p>
        <p class="brand-tagline">AI 智慧课程教学辅助平台</p>
      </aside>
    </div>
  </main>
</template>
```

- [ ] **Step 2: 替换 style 为居中卡片样式**

将整个 `<style scoped>` 替换为：

```vue
<style scoped>
.login-page {
  --bg: oklch(1 0 0);
  --surface: oklch(0.975 0.006 235);
  --panel: oklch(0.948 0.012 235);
  --ink: oklch(0.23 0.025 248);
  --muted: oklch(0.48 0.018 248);
  --border: oklch(0.88 0.008 248);
  --primary: oklch(0.64 0.145 235);
  --primary-strong: oklch(0.54 0.16 238);
  --primary-soft: oklch(0.93 0.045 235);
  --accent: oklch(0.58 0.13 178);
  --danger: oklch(0.58 0.18 28);

  min-height: 100svh;
  display: grid;
  place-items: center;
  background:
    radial-gradient(circle at 16% 12%, oklch(0.92 0.065 235 / 0.75), transparent 30%),
    linear-gradient(135deg, var(--bg) 0%, var(--surface) 58%, var(--panel) 100%);
  color: var(--ink);
  padding: 24px;
}

.login-card {
  width: min(100%, 880px);
  display: grid;
  grid-template-columns: 1fr 1fr;
  background: var(--bg);
  border-radius: 16px;
  box-shadow: 0 24px 48px oklch(0 0 0 / 0.06), 0 8px 16px oklch(0 0 0 / 0.04);
  overflow: hidden;
}

.form-section {
  padding: 48px 40px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.form-section h2 {
  margin: 0 0 32px;
  font-size: 24px;
  font-weight: 600;
  color: var(--ink);
}

.login-form {
  display: grid;
  gap: 0;
}

.field {
  display: grid;
  gap: 8px;
  margin-bottom: 18px;
}

.field span {
  color: var(--ink);
  font-size: 14px;
  font-weight: 600;
}

.field input {
  width: 100%;
  height: 48px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--bg);
  color: var(--ink);
  outline: none;
  box-sizing: border-box;
  transition:
    border-color 180ms ease,
    box-shadow 180ms ease,
    background 180ms ease;
}

.field input::placeholder {
  color: oklch(0.56 0.016 248);
}

.field input:hover {
  border-color: oklch(0.76 0.052 235);
}

.field input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 4px oklch(0.8 0.08 235 / 0.22);
}

.form-options {
  margin: 2px 0 22px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.remember {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--muted);
  font-size: 14px;
}

.remember input {
  width: 16px;
  height: 16px;
  accent-color: var(--primary);
}

.link-button {
  padding: 0;
  border: 0;
  color: var(--primary-strong);
  background: transparent;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.link-button:focus-visible,
.submit-button:focus-visible {
  outline: 3px solid oklch(0.8 0.08 235 / 0.5);
  outline-offset: 3px;
}

.form-message {
  margin: -4px 0 18px;
  padding: 11px 12px;
  border-radius: 10px;
  color: var(--danger);
  background: oklch(0.96 0.03 28);
  font-size: 13px;
  line-height: 1.5;
}

.submit-button {
  width: 100%;
  min-height: 50px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  border: 0;
  border-radius: 10px;
  color: white;
  background: var(--primary);
  font-weight: 700;
  cursor: pointer;
  transition:
    transform 160ms ease,
    background 160ms ease,
    box-shadow 160ms ease;
}

.submit-button:hover:not(:disabled) {
  background: var(--primary-strong);
  box-shadow: 0 8px 18px oklch(0.64 0.145 235 / 0.22);
  transform: translateY(-1px);
}

.submit-button:disabled {
  cursor: wait;
  opacity: 0.78;
}

.loading-dot {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  background: currentColor;
  animation: pulse 900ms ease-in-out infinite;
}

@keyframes pulse {
  0%, 100% {
    opacity: 0.35;
    transform: scale(0.88);
  }
  50% {
    opacity: 1;
    transform: scale(1.15);
  }
}

.brand-section {
  padding: 48px 40px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: oklch(0.975 0.006 235 / 0.4);
  border-left: 1px solid var(--border);
}

.brand-mark {
  width: 64px;
  height: 64px;
  display: grid;
  place-items: center;
  border-radius: 18px;
  color: white;
  background: linear-gradient(135deg, var(--primary), var(--primary-strong));
  font-size: 32px;
  font-weight: 700;
  box-shadow: 0 8px 18px oklch(0.64 0.145 235 / 0.22);
}

.brand-name {
  margin: 20px 0 8px;
  font-size: 32px;
  font-weight: 700;
  color: var(--ink);
}

.brand-tagline {
  margin: 0;
  font-size: 14px;
  color: var(--muted);
}

@media (max-width: 768px) {
  .login-card {
    grid-template-columns: 1fr;
    max-width: 480px;
  }

  .brand-section {
    order: -1;
    padding: 32px 24px;
    border-left: 0;
    border-bottom: 1px solid var(--border);
  }

  .brand-mark {
    width: 48px;
    height: 48px;
    font-size: 24px;
  }

  .brand-name {
    font-size: 24px;
    margin: 12px 0 4px;
  }

  .form-section {
    padding: 32px 24px;
  }
}

@media (max-width: 480px) {
  .login-page {
    padding: 0;
  }

  .login-card {
    border-radius: 0;
    min-height: 100svh;
  }
}

@media (prefers-reduced-motion: reduce) {
  *,
  *::before,
  *::after {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    scroll-behavior: auto !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
```

- [ ] **Step 3: 验证构建**

```bash
cd frontend
npm run build
```

预期：构建成功，无错误。

- [ ] **Step 4: 验证 dev server 可启动**

```bash
npm run dev
```

预期：dev server 正常启动，无错误。
