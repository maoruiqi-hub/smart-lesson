<script setup lang="ts">
import MathText from './MathText.vue'
import { computed } from 'vue'
import { statementParts } from './statement'
const props = defineProps<{ stem: string }>()
const parts = computed(() => statementParts(props.stem))
</script>

<template>
  <div class="question-stem">
    <template v-for="(part, index) in parts" :key="index">
      <pre v-if="part.kind === 'code'"><code>{{ part.text }}</code></pre>
      <img v-else-if="part.kind === 'image'" :src="part.text" alt="题目配图" />
      <MathText v-else :text="part.text" />
    </template>
  </div>
</template>

<style scoped>
.question-stem { min-width: 0; max-width: 100%; white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.72; }
.question-stem img { display: block; max-width: 100%; max-height: 460px; object-fit: contain; }
.question-stem pre { margin: 10px 0; box-sizing: border-box; max-width: 100%; overflow-x: auto; border: 1px solid #dce7e6;
  color: #193f44; background: #f5f9f9; border-radius: 6px; padding: 12px 16px; text-align: left; white-space: pre; tab-size: 4; }
.question-stem code { font: 500 14px/1.65 Consolas, 'Cascadia Mono', monospace; }
</style>
