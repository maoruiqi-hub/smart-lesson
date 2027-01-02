<script setup lang="ts">
import KnowledgeTags from '../KnowledgeTags.vue'
import { computed, ref } from 'vue'
import { ArrowUp, ArrowDown } from '@element-plus/icons-vue'
import { chapterTitle, useCourseKnowledge } from '../../stores/knowledgeHub'
import { difficultyName, typeName } from './questionData'
import { paperStats, type PaperRow } from './paperEditor'
import { stemText } from '../shared/statement'
import QuestionPreview from './QuestionPreview.vue'

const props = defineProps<{ auto?: boolean; locked?: number[]; busy?: boolean }>()
const rows = defineModel<PaperRow[]>({ required:true })
const emit = defineEmits<{ lock:[id:number]; replace:[id:number] }>()
const { knowledgeNames } = useCourseKnowledge()
const detail = ref<PaperRow>()
const uniformType = ref<string>()
const uniformScore = ref(5)
const totals = computed(() => paperStats(rows.value))
const fixed = (row: PaperRow) => !!props.auto && !!props.locked?.includes(row.id)
function move(index:number, step:number) {
  const next = [...rows.value]
  const from = next[index], to = next[index+step]
  if (!from || !to || fixed(from) || fixed(to)) return
  next[index] = to
  next[index+step] = from
  rows.value = next
}
function uniform() {
  if (!uniformType.value || !uniformScore.value) return
  rows.value = rows.value.map(q => uniformType.value === q.questionType ? { ...q, questionScore: uniformScore.value } : q)
}
</script>

<template>
  <section class="analysis-block basket" :class="{ small:!auto }">
    <header class="sc-head">
      <h2>{{ auto ? '组卷结果' : '试题篮' }}</h2>
      <span>共 {{ rows.length }} 题　<strong>{{ totals.total }} 分</strong></span>
    </header>
    <template v-if="!auto">
      <div class="knowledge-stats">
        <span>{{ totals.nodes }} 个知识点</span>
        <span>简单 {{ totals.difficulty[0] }}　中等 {{ totals.difficulty[1] }}　困难 {{ totals.difficulty[2] }}</span>
      </div>
      <div v-if="rows.length" class="type-stats">
        <span v-for="t in totals.types" :key="t.type">{{ t.label }} {{ t.count }} 题</span>
      </div>
      <div v-if="rows.length" class="uniform">
        <el-select v-model="uniformType" placeholder="选择题型" aria-label="统一分值题型">
          <el-option v-for="t in totals.types" :key="t.type" :label="t.label" :value="t.type" />
        </el-select>
        <el-input-number v-model="uniformScore" :min=".01" :precision="2" :controls="false" aria-label="统一分值" />
        <el-button :disabled="!uniformType || !uniformScore" @click="uniform">统一分值</el-button>
      </div>
    </template>
    <div v-if="!rows.length" class="empty">{{ auto ? '请重新组卷' : '尚未选题' }}</div>
    <div class="basket-rows">
      <div v-for="(row,i) in rows" :key="row.id" class="basket-row" :data-question-id="row.id">
        <span class="order">{{ i+1 }}</span>
        <div class="body">
          <button class="stem" :title="stemText(row.stem)" @click="detail = row">{{ stemText(row.stem) }}</button>
          <div class="meta">{{ typeName(row.questionType) }}　{{ difficultyName(row.difficulty) }}
            <span v-if="auto">　{{ chapterTitle(row.catalogNodeId) }}</span>
          </div>
          <KnowledgeTags v-if="auto && row.knowledgeNodeIds?.length" :items="knowledgeNames(row.knowledgeNodeIds)" />
          <span v-if="row.deleted || row.status === 'DISABLED' || row.validKnowledgeNodeIds?.length === 0" class="warn">已不可用，请换题</span>
        </div>
        <div class="points">
          <el-input-number v-model="row.questionScore" :min=".01" :precision="2" :controls="false"
            :disabled="busy" :aria-label="'第'+(i+1)+'题分值'" /> 分
        </div>
        <div class="operations">
          <el-button link :icon="ArrowUp" title="上移" aria-label="上移" :disabled="busy || !i || fixed(row) || fixed(rows[i-1]!)" @click="move(i,-1)" />
          <el-button link :icon="ArrowDown" title="下移" aria-label="下移" :disabled="busy || i === rows.length-1 || fixed(row) || fixed(rows[i+1]!)" @click="move(i,1)" />
          <template v-if="auto">
            <el-button link :disabled="busy" :type="fixed(row) ? 'warning' : 'primary'" @click="emit('lock',row.id)">{{ fixed(row) ? '解锁' : '锁定' }}</el-button>
            <el-button link type="primary" :disabled="busy || fixed(row)" @click="emit('replace',row.id)">换题</el-button>
          </template>
          <el-button link type="danger" :disabled="busy || fixed(row)" @click="rows.splice(i,1)">移除</el-button>
        </div>
      </div>
    </div>
    <QuestionPreview v-if="detail" append-to-body :question="detail" :ordinal="rows.indexOf(detail)+1" @close="detail = undefined">
      <template #knowledge>{{ (detail.knowledgeNodeNames?.length ? detail.knowledgeNodeNames : knowledgeNames(detail.knowledgeNodeIds ?? [])).join("、") }}</template>
    </QuestionPreview>
  </section>
</template>

<style scoped>
.basket { display:flex; flex-direction:column; position:sticky; top:12px; max-height:calc(100dvh - 170px); box-sizing:border-box; min-height:230px; font-size:14px; }
.basket .sc-head { margin-bottom:14px; }
.basket strong { color:#076d61; font-size:18px; }
.knowledge-stats,.type-stats,.uniform,.points,.operations { display:flex; align-items:center; gap:8px; }
.knowledge-stats,.type-stats { font-size:13px; flex-wrap:wrap; color:#526b72; }
.knowledge-stats { justify-content:space-between; background:#f4f9f8; padding:10px; border-radius:5px; }
.type-stats { margin-top:12px; }
.uniform { margin-top:12px; }
.uniform .el-select { flex:1; min-width:0; }
.uniform .el-input-number { width:77px; }
.empty { margin:30px 0; font-size:14px; color:#627880; text-align:center; }
.basket-rows { margin-top:12px; overflow-y:auto; min-height:0; display:grid; grid-template-columns:minmax(0,1fr); align-content:start; gap:12px; }
.basket-row { display:grid; grid-template-columns:25px minmax(0,1fr) auto auto; align-items:center; gap:10px; padding:12px; border:1px solid #dfe7f0; border-radius:8px; }
.order { font-weight:600; color:#6c8186; align-self:start; line-height:1.6; }
.body { min-width:0; }
.stem { color:#213e43; font:inherit; font-weight:500; background:none; border:none; padding:0; text-align:left; cursor:pointer;
  display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; overflow-wrap:anywhere; line-height:1.55; }
.stem:hover { color:#007366; }
.meta { margin-top:5px; color:#637985; font-size:12px; line-height:1.5; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.warn { font-size:12px; color:#b64320; }
.points { color:#64787b; }
.points .el-input-number { width:68px; }
.points :deep(.el-input__wrapper),.uniform :deep(.el-input__wrapper) { padding:0 6px; }
.operations { justify-content:flex-end; gap:7px; }
.operations .el-button { margin:0; }
.small .basket-row { grid-template-columns:21px minmax(0,1fr) auto; gap:6px; padding-block:12px; }
.small .operations { grid-column:2/4; }
@media (max-width:1260px) {
  .basket-row { grid-template-columns:21px minmax(0,1fr) auto; }
  .operations { grid-column:2/4; }
}
@media (max-height:790px) { .basket { max-height:calc(100dvh - 140px); } }
</style>
