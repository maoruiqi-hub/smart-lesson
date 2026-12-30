<template>
  <main class="cw-unavailable" data-testid="integration-unavailable">
    <section class="cw-card" role="alert">
      <p class="cw-kicker">星火营地 · 文枢联通</p>
      <h1>暂时无法进入营地</h1>
      <p class="cw-message">{{ message }}</p>
      <div class="cw-actions">
        <button type="button" class="cw-retry" :disabled="busy" @click="retry">
          {{ busy ? '正在重试…' : '重试' }}
        </button>
        <a v-if="workspaceLink" class="cw-workspace" :href="workspaceLink">前往文枢工作区</a>
      </div>
      <p class="cw-hint">原有的登塔进度与已提交作业保存在服务器，不会因本次连接失败丢失。</p>
    </section>
  </main>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { courseweaveLink } from '../integration/config'
import { retryIntegrationSession } from '../integration/guard'
import { getIntegrationSession, integrationState } from '../integration/session'

const router = useRouter()
const busy = computed(() => integrationState.status === 'checking')
const message = computed(() => integrationState.message || '文枢服务暂时不可用，请稍后重试。')
const classId = computed(() => integrationState.session?.classId || getIntegrationSession()?.classId)
const workspaceLink = computed(() => courseweaveLink('workspace', classId.value))
const retry = () => retryIntegrationSession(router)
</script>

<style scoped>
.cw-unavailable {
  min-height: 100dvh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 16px;
  color: #fff0ce;
  background: radial-gradient(ellipse at top, #2c2017 0, #120e0b 55%, #07090b 100%);
}
.cw-card {
  width: min(520px, 100%);
  padding: clamp(22px, 5vw, 38px);
  border: 1px solid #d9a253;
  border-radius: 12px;
  background: linear-gradient(120deg, #1b1510f2, #120e0bec);
  box-shadow: inset 0 0 0 4px #211912, inset 0 0 0 5px #86603688, 0 20px 60px #000a;
}
.cw-kicker { margin: 0 0 8px; color: #dfa54f; font-size: 12px; font-weight: 700; letter-spacing: .14em; }
h1 { margin: 0 0 14px; font-family: Georgia, 'STZhongsong', 'SimSun', serif; font-size: clamp(26px, 5vw, 34px); letter-spacing: .04em; }
.cw-message { margin: 0 0 20px; color: #f5dfb8; line-height: 1.75; overflow-wrap: anywhere; }
.cw-actions { display: flex; flex-wrap: wrap; gap: 12px; margin-bottom: 16px; }
.cw-retry,
.cw-workspace {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 42px;
  padding: 0 20px;
  border-radius: 8px;
  font: inherit;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}
.cw-retry { border: 1px solid #f2c783; color: #2b1a0c; background: linear-gradient(#f2d59e, #daac67); }
.cw-retry:disabled { opacity: .6; cursor: not-allowed; }
.cw-workspace { border: 1px solid #d9a25399; color: #ffe0a2; background: #1a120d99; }
.cw-workspace:hover { border-color: #fff0ce; color: #fff; }
.cw-hint { margin: 0; color: #bda883; font-size: 13px; line-height: 1.65; }
@media (max-width: 420px) {
  .cw-actions { flex-direction: column; align-items: stretch; }
}
</style>
