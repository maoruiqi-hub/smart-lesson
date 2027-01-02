<script setup lang="ts">
defineProps<{ title: string; subtitle?: string }>()
</script>

<template>
  <main class="login-layout">
    <div class="center-wrapper">
      <div class="stack-bg layer-1"></div>
      <div class="stack-bg layer-2"></div>

      <div class="main-large-card">
        <div class="left-panel">
          <div class="robot-brand-card" aria-hidden="true">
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
        </div>

        <div class="vertical-divider"></div>

        <section class="right-panel" aria-labelledby="auth-title">
          <div class="form-container">
            <header class="form-header">
              <h1 id="auth-title">{{ title }}</h1>
              <p v-if="subtitle">{{ subtitle }}</p>
            </header>
            <slot />
          </div>
        </section>
      </div>
    </div>
  </main>
</template>

<style scoped>
.login-layout {
  overflow-x: clip;
  --primary: oklch(0.58 0.14 240);
  --primary-hover: oklch(0.52 0.14 240);
  --text-main: oklch(0.25 0.02 245);
  --text-muted: oklch(0.55 0.02 245);
  --border-color: oklch(0.92 0.01 245);
  --bg-color: oklch(0.97 0.01 240);

  min-height: 100svh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-color);
  background-image: radial-gradient(circle at 10% 20%, oklch(0.92 0.05 240 / 0.6) 0%, transparent 40%);
  font-family: system-ui, -apple-system, sans-serif;
  padding: 24px;
}

.center-wrapper {
  position: relative;
  width: 100%;
  max-width: 1080px;
  z-index: 1;
}

/* 背后动态图层 */
.stack-bg {
  position: absolute;
  inset: 0;
  border-radius: 28px;
  background: white;
  box-shadow: 0 20px 40px oklch(0 0 0 / 0.04);
  transition: transform 0.6s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.layer-1 {
  background: linear-gradient(135deg, oklch(0.95 0.05 190), oklch(0.95 0.04 240));
  z-index: -2;
  transform: rotate(-3deg) scale(0.98);
  animation: float1 8s ease-in-out infinite alternate;
}

.layer-2 {
  background: linear-gradient(135deg, oklch(0.94 0.05 240), white);
  z-index: -1;
  transform: rotate(2deg) scale(0.98);
  animation: float2 10s ease-in-out infinite alternate;
}

@keyframes float1 {
  0% { transform: translateY(0) rotate(-3deg) scale(0.98); }
  100% { transform: translateY(-8px) rotate(-1deg) scale(1); }
}

@keyframes float2 {
  0% { transform: translateY(0) rotate(2deg) scale(0.98); }
  100% { transform: translateY(-10px) rotate(4deg) scale(1.01); }
}

.center-wrapper:hover .layer-1 { transform: translateY(4px) rotate(-4deg) scale(0.96); }
.center-wrapper:hover .layer-2 { transform: translateY(4px) rotate(4deg) scale(0.96); }

/* 核心大卡片 */
.main-large-card {
  position: relative;
  z-index: 10;
  display: flex;
  background: rgba(255, 255, 255, 0.85);
  backdrop-filter: blur(24px);
  border-radius: 28px;
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow: 0 24px 50px oklch(0 0 0 / 0.06);
  overflow: hidden;
  min-height: 610px;
}

.vertical-divider {
  width: 1px;
  background: linear-gradient(to bottom, transparent, var(--border-color), transparent);
  margin: 40px 0;
}

/* 机器人插图 */
.left-panel {
  flex: 1.08;
  min-width: 0;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: oklch(0.24 0.07 266);
}

.robot-brand-card {
  position: relative;
  width: 100%;
  min-height: 610px;
  height: 100%;
  padding: 46px 46px 44px;
  overflow: hidden;
  color: white;
  background:
    radial-gradient(circle at 50% 58%, oklch(0.52 0.12 220 / 0.28), transparent 26%),
    linear-gradient(160deg, oklch(0.22 0.075 266), oklch(0.28 0.08 254));
  display: grid;
  grid-template-rows: minmax(280px, 1fr) auto;
}

.robot-stage {
  position: relative;
  align-self: center;
  justify-self: center;
  width: min(100%, 330px);
  aspect-ratio: 1;
  display: flex;
  align-items: center;
  justify-content: center;
}

.orbit {
  position: absolute;
  border-radius: 999px;
  pointer-events: none;
}

.orbit-outer {
  inset: 12px;
  border: 1px solid oklch(0.75 0.05 245 / 0.14);
}

.orbit-inner {
  inset: 58px;
  border: 1px dashed oklch(0.78 0.06 235 / 0.18);
}

.robot-glow {
  position: absolute;
  width: 176px;
  height: 92px;
  transform: translateY(58px);
  border-radius: 999px;
  background: radial-gradient(ellipse at center, oklch(0.72 0.13 218 / 0.22), transparent 68%);
  filter: blur(8px);
}

.robot-glow::before,
.robot-glow::after {
  content: "";
  position: absolute;
  left: 50%;
  top: 50%;
  width: 88px;
  height: 28px;
  border: 1px solid oklch(0.75 0.13 215 / 0.26);
  border-radius: 999px;
  transform: translate(-50%, -50%) scale(0.72);
  opacity: 0;
  animation: glow-wave 2.8s ease-out infinite;
}

.robot-glow::after {
  animation-delay: 1.35s;
}

.robot {
  position: relative;
  width: 128px;
  height: 98px;
  border-radius: 40px;
  background: oklch(0.97 0.01 250);
  box-shadow:
    0 18px 54px oklch(0.68 0.18 220 / 0.2),
    inset 0 -10px 18px oklch(0.86 0.035 245);
  animation: robot-float 4.5s ease-in-out infinite alternate;
}

.robot-face {
  position: absolute;
  inset: 25px 23px 23px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 22px;
  border-radius: 27px;
  background: linear-gradient(180deg, oklch(0.16 0.07 260), oklch(0.18 0.06 250));
}

.robot-face span {
  position: relative;
  width: 17px;
  height: 17px;
  border-radius: 999px;
  background:
    radial-gradient(circle at 62% 38%, white 0 3px, transparent 4px),
    oklch(0.82 0.16 205);
  box-shadow: 0 0 18px oklch(0.82 0.16 205 / 0.68);
  animation: eye-look 3.2s ease-in-out infinite;
}

.robot-face span:last-child {
  animation-delay: 0.08s;
}

.robot-ear {
  position: absolute;
  top: 40px;
  width: 18px;
  height: 36px;
  border-radius: 999px;
  background: oklch(0.78 0.06 245);
}

.robot-ear-left {
  left: -10px;
}

.robot-ear-right {
  right: -10px;
}

.brand-caption {
  position: relative;
  z-index: 2;
  text-align: center;
}

.brand-caption h1 {
  margin: 0;
  color: white;
  font-size: 36px;
  font-weight: 850;
  line-height: 1.1;
}

.brand-caption p {
  margin: 14px 0 0;
  color: oklch(0.86 0.04 250);
  font-size: 18px;
  font-weight: 650;
  line-height: 1.35;
}

@keyframes robot-float {
  0% { transform: translateY(0); }
  100% { transform: translateY(-8px); }
}

@keyframes eye-look {
  0%, 22%, 100% { transform: translateX(0); }
  36%, 52% { transform: translateX(4px); }
  68%, 84% { transform: translateX(-4px); }
}

@keyframes glow-wave {
  0% {
    opacity: 0;
    transform: translate(-50%, -50%) scale(0.72);
  }
  18% {
    opacity: 0.56;
  }
  100% {
    opacity: 0;
    transform: translate(-50%, -50%) scale(1.9);
  }
}

@media (prefers-reduced-motion: reduce) {
  .stack-bg,
  .robot,
  .robot-face span,
  .robot-glow::before,
  .robot-glow::after {
    animation: none;
  }
}

/* 账号表单 */
.right-panel {
  flex: 1;
  min-width: 0;
  padding: 40px 50px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  background: white;
}

.form-container {
  max-width: 380px;
  margin: 0 auto;
  width: 100%;
}

.form-header {
  text-align: center;
  margin-bottom: 22px;
}

.form-header h1 {
  margin: 0 0 6px;
  color: var(--text-main);
  font-size: 24px;
  font-weight: 700;
}

.form-header p {
  margin: 0;
  color: var(--text-muted);
  font-size: 13.5px;
}

.form-container :deep(.role-switch) {
  display: flex;
  gap: 4px;
  margin-bottom: 18px;
  padding: 4px;
  border-radius: 10px;
  background: var(--bg-color);
}

.form-container :deep(.role-option) {
  flex: 1;
  padding: 9px 4px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  font-size: 14px;
  color: var(--text-muted);
}

.form-container :deep(.role-option:hover),
.form-container :deep(.role-option.active) {
  color: var(--primary-hover);
}

.form-container :deep(.role-option.active) {
  font-weight: 600;
  background: white;
  box-shadow: 0 1px 4px oklch(0.35 0.08 240 / 0.12);
}

.form-container :deep(button:focus-visible) {
  outline: 2px solid var(--primary);
  outline-offset: 2px;
}

.form-container :deep(form) {
  display: flex;
  flex-direction: column;
  gap: 18px;
  color: var(--text-main);
}

.form-container :deep(.register-form) {
  gap: 12px;
}

.form-container :deep(:is(.input-wrapper, .register-field, .forgot-field)) {
  display: flex;
  align-items: center;
  min-width: 0;
  height: 48px;
  padding-inline: 16px;
  border: 1px solid var(--border-color);
  border-radius: 10px;
  background: oklch(0.99 0 0);
  color: var(--text-main);
  font-size: 14.5px;
  transition: border-color .2s, box-shadow .2s, background-color .2s;
}

.form-container :deep(:is(.input-wrapper, .register-field, .forgot-field):hover) {
  border-color: oklch(0.85 0 0);
}

.form-container :deep(:is(.input-wrapper, .register-field, .forgot-field):focus-within) {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px oklch(0.58 0.14 240 / 0.15);
  background: white;
}

.form-container :deep(:is(input:not([type="checkbox"]), select)) {
  flex: 1;
  width: 100%;
  min-width: 0;
  height: 100%;
  padding: 0;
  font: inherit;
  border: none;
  outline: none;
  background: transparent;
  color: var(--text-main);
  caret-color: var(--primary);
}

.form-container :deep(input::placeholder),
.form-container :deep(.placeholder select) {
  color: var(--text-muted);
}

.form-container :deep(.register-field label) {
  flex: 0 0 80px;
  font-size: 14px;
}

.form-container :deep(.code-row) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
}

.form-container :deep(.code-btn) {
  min-width: 106px;
  padding-inline: 12px;
  border: 1px solid oklch(0.85 0.06 240);
  background: var(--bg-color);
  color: var(--primary-hover);
  border-radius: 10px;
  font-size: 14px;
  font-weight: 500;
}

.form-container :deep(.code-btn:hover:enabled) {
  border-color: var(--primary);
  background: oklch(0.94 0.04 240);
}

.form-container :deep(.visibility-btn) {
  display: grid;
  place-items: center;
  flex: 0 0 36px;
  height: 36px;
  margin-right: -8px;
  background: transparent;
  border: none;
  border-radius: 6px;
  color: var(--text-muted);
}

.form-container :deep(.visibility-btn:hover) {
  color: var(--primary);
}

.form-container :deep(.visibility-btn svg) {
  width: 20px;
  height: 20px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.form-container :deep(.login-link) {
  align-self: center;
  padding: 4px 8px;
  color: var(--primary);
  font-size: 14px;
  text-decoration: none;
}

.form-container :deep(.login-link:hover) {
  text-decoration: underline;
  text-underline-offset: 4px;
}

.form-container :deep(.error-msg) {
  overflow-wrap: anywhere;
  padding: 10px;
  background: oklch(0.96 0.03 28);
  color: oklch(0.6 0.18 28);
  border-radius: 8px;
  font-size: 13px;
  text-align: center;
}

.form-container :deep(.submit-btn) {
  width: 100%;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  background: var(--primary);
  color: white;
  border: none;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
  margin-top: 8px;
}

.form-container :deep(.submit-btn:hover:not(:disabled)) {
  background: var(--primary-hover);
  box-shadow: 0 8px 16px oklch(0.58 0.14 240 / 0.25);
  transform: translateY(-1px);
}

.form-container :deep(button:disabled) {
  opacity: 0.7;
  cursor: not-allowed;
}

.form-container :deep(.fade-enter-active),
.form-container :deep(.fade-leave-active) { transition: opacity 0.3s ease; }
.form-container :deep(.fade-enter-from),
.form-container :deep(.fade-leave-to) { opacity: 0; }

@media (max-width: 768px) {
  .main-large-card {
    flex-direction: column;
  }
  .vertical-divider {
    display: none;
  }
  .left-panel {
    display: none;
  }
  .right-panel {
    padding: 40px 24px;
  }
  .layer-1 { transform: rotate(-2deg); }
  .layer-2 { transform: rotate(2deg); }
}
@media (max-width: 480px) {
  .login-layout { padding: 16px; }
  .main-large-card { min-height: min(610px, calc(100svh - 32px)); }
  .right-panel { padding: 32px 20px; }
  .form-container :deep(:is(.register-field, .forgot-field)) { padding-inline: 10px; }
  .form-container :deep(.register-field label) { flex-basis: 66px; }
  .form-container :deep(.code-row) { gap: 6px; }
  .form-container :deep(.code-btn) { min-width: 90px; padding-inline: 6px; }
  .form-container :deep(.visibility-btn) { margin-right: -4px; }
  .form-container :deep(:is(input:not([type="checkbox"]), select)) { font-size: 16px; }
}

@media (max-height: 620px) {
  .login-layout { padding-block: 14px; }
  .main-large-card, .robot-brand-card { min-height: 0; }
  .right-panel { padding-block: 24px; }
  .robot-brand-card { padding-block: 24px; }
  .form-header { margin-bottom: 14px; }
  .form-container :deep(form) { gap: 12px; }
}
</style>
