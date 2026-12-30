<script setup lang="ts">
import { computed, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { teaching } from '../../stores/teaching'

type Point = { id: number; nodeName: string; catalogNodeId?: number | null; questionCount?: number; status?: string }
const props = defineProps<{ title: string; nodes: Point[] }>()
const open = ref(false)
const query = ref('')
const chapter = ref<number>()
const groups = computed(() => {
  const grouped = new Map<number, Point[]>()
  for (const node of props.nodes) {
    const key = node.catalogNodeId ?? 0
    if (!grouped.has(key)) grouped.set(key, [])
    grouped.get(key)!.push(node)
  }
  const catalog = teaching.course?.catalogNodes ?? []
  const ordered = []
  for (const { id, title } of catalog) {
    const nodes = grouped.get(id)
    if (nodes) {
      ordered.push({ id, title, nodes })
      grouped.delete(id)
    }
  }
  for (const [id, nodes] of grouped) {
    ordered.push({ id, title: id ? '原章节 #' + id : '未关联章节', nodes })
  }
  return ordered
})
const filtered = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  return groups.value.filter(group => chapter.value == null || group.id === chapter.value)
    .map(group => ({
      ...group,
      nodes: group.title.toLowerCase().includes(keyword) ? group.nodes :
        group.nodes.filter(node => node.nodeName.toLowerCase().includes(keyword)),
    })).filter(group => group.nodes.length)
})
function show() {
  query.value = ''
  chapter.value = undefined
  open.value = true
}
</script>

<template>
  <div class="knowledge-link">
    <span>{{ title }} {{ nodes.length }} 个知识点</span>
    <el-button text bg size="small" type="primary" @click="show">查看明细</el-button>
  </div>
  <el-dialog v-model="open" :title="title + '的知识点'" width="760px" append-to-body align-center destroy-on-close>
    <div class="filters">
      <el-select v-model="chapter" placeholder="全部章节" aria-label="筛选章节" clearable>
        <el-option v-for="group in groups" :key="group.id" :label="group.title" :value="group.id" />
      </el-select>
      <el-input v-model="query" :prefix-icon="Search" placeholder="搜索章节或知识点" clearable aria-label="搜索章节或知识点" />
    </div>
    <div class="chapters" :class="{ long: nodes.length > 12 }" :key="String(chapter) + ':' + query">
      <section v-for="group in filtered" :key="group.id">
        <h3>{{ group.title }} <small>{{ group.nodes.length }} 个</small></h3>
        <ul>
          <li v-for="node in group.nodes" :key="node.id">
            <span>{{ node.nodeName }}{{ node.status === 'DISABLED' ? '（停用）' : '' }}</span>
            <small v-if="node.questionCount != null">{{ node.questionCount }} 题</small>
          </li>
        </ul>
      </section>
      <p v-if="!filtered.length" role="status">没有匹配的知识点</p>
    </div>
  </el-dialog>
</template>

<style scoped>
.knowledge-link { display:flex; align-items:center; justify-content:space-between; gap:8px; margin-top:10px; font-size:13px; color:#425b64 }
.filters { display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-bottom:12px }
.chapters { max-height:min(55dvh, 490px); overflow:auto; overscroll-behavior:contain; scrollbar-width:thin; padding-right:6px }
.chapters.long { height:min(55dvh, 490px) }
section + section { margin-top:18px }
h3 { margin:0 0 8px; font-size:14px; line-height:1.6; color:#20363e }
small { font-size:12px; color:#577079; white-space:nowrap; font-weight:400; margin-left:6px }
ul { list-style:none; display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%,195px),1fr)); gap:6px; margin:0; padding:0 }
li { display:flex; align-items:center; justify-content:space-between; padding:8px 10px; border-radius:8px; background:#f5f7f9; color:#314950; overflow-wrap:anywhere; line-height:1.5 }
@media(max-width:540px) { .filters { grid-template-columns:minmax(0,1fr) } }
</style>
