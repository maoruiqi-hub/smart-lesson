<template>
  <div class="quest-panel glass">
    <div class="spread">
      <span class="eyebrow">{{ report.review ? '复习记录' : '战报' }} · {{ report.title }}</span
      ><small>{{ new Date(report.time).toLocaleString() }}</small>
    </div>
    <h1>{{ report.result }}</h1>
    <div class="tray">
      <div class="spread">
        <span>答对 {{ report.correct }} / {{ report.turns.length || report.total }} 题</span
        ><strong>金币 +{{ report.gold }}　生命变化 {{ report.hp > 0 ? '+' : '' }}{{ report.hp }}</strong>
      </div>
      <p v-if="report.turns.length && report.turns.length < report.total">
        本场共 {{ report.total }} 题，未答的题目不计入正确率。
      </p>
    </div>
    <details v-for="(turn, i) of report.turns" :key="i" :open="!turn.correct">
      <summary>
        {{ i + 1 }}　<span v-if="report.result.includes('专项')" :class="{ red: !turn.correct }">{{
          turn.correct ? '答对' : '答错'
        }}</span
        ><em v-else-if="turn.correct">{{
          turn.damage ? '命中 ' + turn.damage : '追击成功 · 生命 +' + turn.healed
        }}</em
        ><span v-else class="red">失误 −{{ turn.lost }} 体力</span>　{{ turn.question.stem }}
      </summary>
      <p v-for="(opt, j) in parseQuestionOptions(turn.question.options)" :key="j">
        {{ letter(j) }}　{{ opt }}
      </p>
      <p>
        作答 {{ String(turn.answer) }}　正确答案 {{ turn.solution }}　掌握度 {{ turn.masteryBefore }} →
        {{ turn.masteryAfter }}
      </p>
      <button class="link" @click="emit('learn', turn.question.kpId)">复习知识点 ›</button>
    </details>
    <slot />
  </div>
</template>
<script setup>
import { parseQuestionOptions } from '../../utils/answerMatcher'
import { letter } from './rooms'
defineProps({ report: Object })
const emit = defineEmits(['learn'])
</script>
