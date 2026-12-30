<script setup lang="ts">
defineProps<{ title: string }>()
</script>

<template>
  <main class="auth-page" :class="{ 'illustrated': $slots.illustration }">
    <div class="auth-sheet">
      <div class="auth-cover">
        <div class="auth-brand">
          <img :src="'/favicon.svg'" width="34" height="34" alt="" />
          文枢
        </div>
        <slot v-if="$slots.illustration" name="illustration" />
        <svg v-else class="pages" viewBox="0 0 400 420" fill="none" aria-hidden="true">
          <path d="M200 375Q120 310-25 316V103Q115 100 200 206Q272 90 425 100V316Q280 310 200 375Z" fill="#299485"/>
          <path d="M200 375Q103 276-15 273V66Q122 77 200 206Q286 66 415 66V273Q285 276 200 375Z" fill="#58b6a4"/>
          <path d="M200 375Q128 247 18 230V28Q133 62 200 206Q269 65 382 28V230Q275 247 200 375Z" fill="#92d5be"/>
          <path d="M200 375Q156 233 62 198V4Q161 49 200 206Z" fill="#d1efdb"/>
          <path d="M200 375Q250 239 338 198V4Q240 49 200 206Z" fill="#f1f6df"/>
          <path d="M200 375V206Q153 31 101 0V167Q177 228 200 375Z" fill="#f1f6df"/>
          <path d="M290 34Q277 45 265 59V178L279 156L290 162Z" fill="#e5a350"/>
        </svg>
      </div>
      <section class="auth-body" aria-labelledby="auth-title">
        <h1 id="auth-title">{{ title }}</h1>
        <slot />
      </section>
    </div>
  </main>
</template>

<style scoped>
.auth-page {
  min-height: 100svh;
  display: grid;
  align-items: center;
  justify-items: center;
  padding: clamp(18px, 4vh, 48px) 24px;
  background: #edf3f2;
  color: #18343a;
  font-size: 15px;
  --ink: #07675d;
}
.auth-sheet {
  width: min(100%, 936px);
  min-height: 558px;
  display: grid;
  grid-template-columns: 42% 58%;
  overflow: hidden;
  border-radius: 16px;
  background: white;
  box-shadow: 0 16px 48px rgb(22 65 60 / 10%);
}
.auth-cover {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 40px;
  color: white;
  background: #09574f;
  overflow: hidden;
}
.auth-brand { display: flex; align-items: center; gap: 12px; font-weight: 650; font-size: 24px; padding: 40px 42px 0; }
.pages { display: block; width: 100%; }
.illustrated .auth-cover {
  position: relative;
  isolation: isolate;
  background: radial-gradient(ellipse at 50% 56%, #13776a, transparent 66%),
              linear-gradient(155deg, #09574f, #064c47);
}
.illustrated .auth-brand { z-index: 1; color: white; }
.auth-body { width: min(376px, calc(100% - 64px)); margin: auto; padding: 42px 0; }
h1 { margin: 0 0 30px; font-size: 28px; font-weight: 650; line-height: 1.3; }
.auth-body :deep(form) { display: grid; gap: 16px; }
.auth-body :deep(.register-form) { gap: 12px; }
.auth-body :deep(.role-switch) {
  display: flex;
  padding: 3px;
  margin-bottom: 18px;
  background: #edf3f2;
  border-radius: 8px;
}
.auth-body :deep(.role-option) {
  flex: 1;
  height: 36px;
  border-radius: 6px;
  color: #43575c;
  background: transparent;
  border: none;
}
.auth-body :deep(.role-option.active) {
  color: var(--ink);
  font-weight: 600;
  background: white;
  box-shadow: 0 2px 5px rgb(22 65 60 / 9%);
}
.auth-body :deep(:is(.register-field,.forgot-field,.input-wrapper)) {
  display: flex;
  align-items: center;
  min-width: 0;
  height: 46px;
  padding: 0 13px;
  border: 1px solid #bdcdcb;
  border-radius: 7px;
  background: white;
}
.auth-body :deep(:is(.register-field,.forgot-field,.input-wrapper):focus-within) {
  border-color: var(--ink);
  outline: 2px solid #acdcd4;
  outline-offset: 1px;
}
.auth-body :deep(:is(input:not([type=checkbox]),select)) {
  min-width: 0;
  width: 100%;
  flex: 1;
  border: 0;
  font: inherit;
  outline: none;
  color: #18343a;
  background: none;
  caret-color: var(--ink);
}
.auth-body :deep(input::placeholder), .auth-body :deep(.placeholder select) { color: #627478; }
.auth-body :deep(.register-field label) { min-width: 80px; font-size: 14px; }
.auth-body :deep(.code-row) { display: flex; align-items: center; gap: 10px; }
.auth-body :deep(.code-row > div) { flex: 1; }
.auth-body :deep(button:disabled) { opacity: .65; cursor: not-allowed; }
.auth-body :deep(.code-btn) { height: 46px; border: 1px solid #b3ceca; background: #f7fbfa; border-radius: 7px; color: var(--ink); padding-inline: 12px; font-size: 14px; }
.auth-body :deep(.code-btn:hover:enabled) { background: #e6f3ef; }
.auth-body :deep(.visibility-btn) { display: grid; place-items: center; width: 32px; height: 34px; border: 0; background: none; color: #50696e; }
.auth-body :deep(.visibility-btn svg) { fill: none; stroke: currentColor; stroke-width: 1.7; stroke-linecap: round; stroke-linejoin: round; width: 20px; height: 20px; }
.auth-body :deep(.error-msg) { color: #ae302b; font-size: 14px; line-height: 1.5; }
.auth-body :deep(.submit-btn) {
  width: 100%;
  height: 46px;
  margin-top: 6px;
  border-radius: 7px;
  font-size: 16px;
  font-weight: 600;
  color: white;
  background: #08786b;
  transition: background-color .15s;
  border: none;
}
.auth-body :deep(.submit-btn:hover:enabled) { background: #066557; }
.auth-body :deep(a) { color: var(--ink); text-decoration: none; font-size: 14px; text-underline-offset: 4px; }
.auth-body :deep(a:hover) { text-decoration: underline; }
.auth-body :deep(.login-link) { display: block; text-align: center; margin-top: 10px; }
.auth-body :deep(.form-actions) { display: flex; align-items: center; justify-content: space-between; font-size: 14px; }
.auth-body :deep(.remember-box) { display: inline-flex; align-items: center; gap: 8px; cursor: pointer; color: #496067; }
.auth-body :deep(.remember-box input) { margin: 0; width: 16px; height: 16px; accent-color: var(--ink); }
@media(max-width: 740px) {
  .auth-page { padding: 0 20px; background: white; }
  .auth-sheet { display: block; max-width: 390px; box-shadow: none; border-radius: 0; min-height: 0; }
  .auth-body { width: 100%; padding-top: 30px; }
  .auth-cover { background: transparent; color: #164b46; }
  .auth-brand { padding: 30px 0 0; font-size: 21px; gap: 9px; }
  .pages { display: none; }
  .auth-body :deep(.register-field label) { min-width: 65px; }
  .auth-body :deep(.code-row) { gap: 6px; }
  .auth-body :deep(.code-btn) { padding: 0 8px; }
  .auth-body :deep(input), .auth-body :deep(select) { font-size: 16px; }
  h1 { font-size: 24px; margin-bottom: 22px; }
  .illustrated { padding: 16px; background: #edf3f2; grid-template-columns: minmax(0,1fr); }
  .illustrated .auth-sheet { border-radius: 16px; box-shadow: 0 12px 36px rgb(22 65 60 / 9%); }
  .illustrated .auth-cover { height: clamp(135px, 24svh, 190px); }
  .illustrated .auth-brand { padding: 20px 16px; font-size: 19px; gap: 7px; }
  .illustrated .auth-brand img { width: 28px; height: 28px; }
  .illustrated .auth-body { padding: 26px clamp(14px, 5vw, 24px) 30px; }
}
@media (min-width: 741px) and (max-height: 590px) {
  .illustrated { padding-block: 12px; }
  .illustrated .auth-sheet { min-height: 0; }
  .illustrated .auth-brand { padding: 18px 24px 0; font-size: 20px; }
  .illustrated .auth-body { padding-block: 22px; }
}
</style>
