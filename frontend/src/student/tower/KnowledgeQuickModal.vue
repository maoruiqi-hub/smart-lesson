<template>
  <dialog ref="modal" class="quick" aria-labelledby="quick-title" @cancel.prevent="close" @click.self="close"
    @keydown.stop @keyup.stop>
    <article>
      <header><span>知识点速览</span><button autofocus @click="close">关闭 ×</button></header>
      <h2 id="quick-title">{{ point?.name || '课程知识点' }}</h2>
      <p v-if="loading" role="status">正在读取…</p>
      <p v-else-if="!point" role="alert">暂时无法读取该知识点。关闭后可继续当前挑战。</p>
      <template v-else>
        <strong>掌握度　{{ point.mastery == null ? '未评估' : point.mastery + '%' }}</strong>
        <p>{{ point.description || '暂无补充说明' }}</p>
        <h3>先修要点</h3>
        <p v-if="!prior.length">暂无先修要点</p>
        <p v-for="item in prior" :key="item.kpId"><b>{{ item.name }}</b>　{{ item.description }}</p>
        <h3>关联资料</h3>
        <p v-if="!materials.length">暂无关联资料</p>
        <p v-for="item in materials" :key="item.kind + item.id">
          {{ item.title }}　<small>{{ item.media }} {{ segmentText(item.segments.find(s=>s.kpId===kpId)) }}</small>
        </p>
      </template>
    </article>
  </dialog>
</template>
<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { snapshot } from '../study/api'
import { materialGroups, segmentText } from '../study/presentation'
const props = defineProps({ course:String, kpId:String })
const emit = defineEmits(['close'])
const modal = ref(null), loading = ref(true), point = ref(null), prior = ref([]), materials = ref([])
function close() {
  modal.value.close()
  emit('close')
}
onBeforeUnmount(() => modal.value?.close())
onMounted(async () => {
  modal.value.showModal()
  try {
    const data = await snapshot(props.course)
    point.value = data.nodes.find(n => n.kpId === props.kpId)
    const ids = new Set(data.edges.filter(e => e.type === 'prerequisite' && e.to === props.kpId).map(e => e.from))
    prior.value = data.nodes.filter(n => ids.has(n.kpId))
    materials.value = materialGroups(data.resources.filter(r => r.kpIds.includes(props.kpId)), [], props.kpId)
  } catch {
    point.value = null
  } finally { loading.value = false }
})
</script>
<style scoped>
.quick {margin:auto;padding:0;width:min(92vw,590px);max-height:82dvh;overflow:auto;background:linear-gradient(145deg,#38281b,#101317);color:#ffecc7;border:1px solid #dbac64;border-radius:16px;box-shadow:0 18px 80px #000a}
.quick::backdrop {background:#080712c4}
article {padding:clamp(18px,4vw,36px);overflow-wrap:anywhere}
header {display:flex;justify-content:space-between;align-items:center;color:#ecbf75}
.quick button {color:#fff2ce;padding:8px 14px;border:1px solid #cca263;border-radius:9px}
h2 {margin:16px 0 6px}
h3 {font-size:17px;border-top:1px solid #dab17255;padding-top:15px}
p {color:#eddabc;line-height:1.7;white-space:pre-line}
strong,small {color:#f1c97b}
</style>
