<template>
  <nav v-if="hasLinks" class="courseweave-entry" aria-label="文枢学习" data-testid="courseweave-entry">
    <a class="cw-entry-link" :href="tasksLink">正式作业与考试</a>
    <a class="cw-entry-link" :href="gradesLink">课程成绩</a>
    <a class="cw-entry-link" :href="workspaceLink">文枢工作区</a>
  </nav>
</template>

<script setup>
import { computed } from 'vue'
import { courseweaveLink, isIntegrationEnabled } from '../../integration/config'
import { getIntegrationSession, integrationState } from '../../integration/session'

const classId = computed(() => integrationState.session?.classId || getIntegrationSession()?.classId)
const tasksLink = computed(() => courseweaveLink('tasks', classId.value))
const gradesLink = computed(() => courseweaveLink('grades', classId.value))
const workspaceLink = computed(() => courseweaveLink('workspace', classId.value))
const hasLinks = computed(() =>
  isIntegrationEnabled() &&
  Number.isInteger(Number(classId.value)) &&
  Number(classId.value) > 0 &&
  Boolean(tasksLink.value && gradesLink.value && workspaceLink.value)
)
</script>

<style scoped>
.courseweave-entry {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  max-width: min(460px, calc(100vw - 20px));
  padding: 8px 10px;
  border: 1px solid #d5ab6999;
  border-radius: 10px;
  background: linear-gradient(120deg, #14282aec, #0d1821e8);
  box-shadow: 0 8px 24px #0007, inset 0 0 0 2px #101d22;
  pointer-events: auto;
}
.cw-entry-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 36px;
  padding: 0 12px;
  border: 1px solid #d9a25380;
  border-radius: 6px;
  color: #ffe0a2;
  background: #1a120d99;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  text-decoration: none;
  white-space: nowrap;
}
.cw-entry-link:hover,
.cw-entry-link:focus-visible {
  border-color: #fff0ce;
  color: #fff;
  background: #2a1d13;
}
@media (max-width: 600px) {
  .courseweave-entry { gap: 6px; padding: 6px; }
  .cw-entry-link { min-height: 32px; padding: 0 9px; font-size: 12px; }
}
</style>
