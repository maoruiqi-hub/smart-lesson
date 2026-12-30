<template>
  <aside v-if="visible" class="cw-banner" role="alert" data-testid="courseweave-banner">
    <p class="cw-banner-text">{{ message }}</p>
    <div class="cw-banner-actions">
      <button type="button" class="cw-retry" :disabled="busy" @click="retry">
        {{ busy ? '正在重试…' : '重试' }}
      </button>
      <a v-if="workspaceLink" class="cw-workspace" :href="workspaceLink">文枢工作区</a>
    </div>
  </aside>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { courseweaveLink } from '../config'
import { retryIntegrationSession } from '../guard'
import { getIntegrationSession, integrationState } from '../session'

const route = useRoute()
const router = useRouter()
const visible = computed(() =>
  integrationState.status === 'unavailable' && route.name !== 'IntegrationUnavailable'
)
const busy = computed(() => integrationState.status === 'checking')
const message = computed(() => integrationState.message || '文枢服务暂时不可用，请稍后重试。')
const classId = computed(() => integrationState.session?.classId || getIntegrationSession()?.classId)
const workspaceLink = computed(() => courseweaveLink('workspace', classId.value))
const retry = () => retryIntegrationSession(router)
</script>

<style scoped>
.cw-banner {
  position: fixed;
  left: 50%;
  bottom: 18px;
  z-index: 60;
  transform: translateX(-50%);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 10px 16px;
  width: min(680px, calc(100vw - 24px));
  padding: 10px 16px;
  border: 1px solid #d9a253;
  border-radius: 10px;
  color: #fff0ce;
  background: linear-gradient(120deg, #1d1510f5, #2b1d12f5);
  box-shadow: 0 12px 34px rgba(0, 0, 0, .55);
  font-size: 14px;
  line-height: 1.55;
}
.cw-banner-text { margin: 0; flex: 1 1 260px; min-width: 0; overflow-wrap: anywhere; }
.cw-banner-actions { display: flex; align-items: center; gap: 10px; flex: none; }
.cw-retry,
.cw-workspace {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 34px;
  padding: 0 14px;
  border-radius: 6px;
  font: inherit;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}
.cw-retry {
  border: 1px solid #f2c783;
  color: #2b1a0c;
  background: linear-gradient(#f2d59e, #daac67);
}
.cw-retry:disabled { opacity: .6; cursor: not-allowed; }
.cw-workspace { border: 1px solid #d9a25399; color: #ffe0a2; background: #1a120d99; }
.cw-workspace:hover { border-color: #fff0ce; color: #fff; }
@media (max-width: 520px) {
  .cw-banner { bottom: 8px; padding: 8px 10px; font-size: 13px; }
  .cw-banner-actions { width: 100%; justify-content: flex-end; }
}
</style>
