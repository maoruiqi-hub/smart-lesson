<template>
  <div class="lesson-note" :class="{ dark }">
    <p>{{ parts.note || '本节暂无讲义，可从下方的知识关系开始学习。' }}</p>
    <template v-if="parts.code">
      <h4>代码示例</h4>
      <pre><code>{{ parts.code }}</code></pre>
    </template>
    <div v-if="parts.tip" class="caution"><b>易错点</b>{{ parts.tip }}</div>
    <div v-if="parts.challenge" class="caution challenge"><b>试一试</b>{{ parts.challenge }}</div>
  </div>
</template>
<script setup>
import { computed } from 'vue'
const props = defineProps({ point: Object, dark: Boolean })
const parts = computed(() => {
  const text = (props.point.description || '').replace(/\r\n/g, '\n')
  const [lesson, ...checks] = text.split('\n自测：')
  const [body, ...tips] = lesson.split('\n易错点：')
  const [note, ...examples] = body.split('\n示例：\n')
  return { note, code: examples.join('\n示例：\n'), tip: tips.join('\n易错点：'), challenge: checks.join('\n自测：') }
})
</script>
<style scoped>
.study .lesson-note p {margin:0;font:15px/1.85 'Microsoft YaHei',sans-serif;white-space:pre-line;color:inherit;overflow-wrap:anywhere}
.study .lesson-note h4 {font-size:13px;letter-spacing:.09em;margin:16px 0 7px;color:#694322}
.study .dark h4 {color:#e7ba77}
.lesson-note pre {margin:0;border:1px solid #99754357;border-radius:6px;padding:13px 14px;color:#f5dfba;background:#15110e;white-space:pre-wrap;overflow-wrap:anywhere;font:14px/1.65 Consolas,monospace}
.lesson-note .caution {margin:14px 0;padding:0 0 0 11px;border-left:2px solid #cb9853;line-height:1.75;font-size:14px;overflow-wrap:anywhere}
.lesson-note .caution b {color:#8d5214;margin-right:10px}
.lesson-note.dark .caution b {color:#fac97f}
.lesson-note .challenge {border-color:#649c8a}
.lesson-note.dark .challenge b {color:#9adaae}
</style>
