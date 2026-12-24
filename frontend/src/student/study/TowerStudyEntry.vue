<template>
  <nav class="study-gate" aria-label="学习中心">
    <router-link class="gate-main" :to="mapLink">
      <span class="gate-icon"><Icon name="book" /></span>
      <span><strong>学习中心</strong><small>知识地图 · 专项练习</small></span>
      <Icon name="arrow" />
    </router-link>
    <div class="gate-shortcuts">
      <router-link :to="{ name: 'CourseResources', params: { code: course }, query }"
        ><Icon name="box" />资源中心</router-link
      >
      <router-link
        :to="{ name: 'TaskList', params: { courseCode: course }, query: { ...query, tab: 'mistakes' } }"
        ><Icon name="note" />错题本</router-link
      >
    </div>
  </nav>
</template>
<script setup>
import { computed } from 'vue'
import { getStudentId } from '../../utils/authContext'
import Icon from './TrailIcon.vue'

const props = defineProps({ course: { type: String, required: true }, run: Object, node: Object })
const query = computed(() => {
  const { course, node, run } = props
  const target = { courseId: course, from: 'map' }
  if (run?.runId && run.courseCode === course && node?.nodeId && node.runId === run.runId) {
    target.runId = run.runId
    target.nodeId = node.nodeId
  }
  return target
})
// Pass a display-only copy of the current route. Only the server decides access and rewards.
const mapLink = computed(() => {
  const { course, run, node } = props
  const result = { name: 'KnowledgeGraph', params: { code: course }, query: { ...query.value } }
  if (query.value.runId && Array.isArray(run.nodes)) {
    const current = run.nodes.find((n) => n.nodeId === node.nodeId)
    if (current?.kpId) result.query.kpId = current.kpId
    result.state = {
      studyRoute: {
        student: getStudentId(),
        courseCode: course,
        runId: run.runId,
        nodes: run.nodes.map((n) => ({
          nodeId: n.nodeId,
          kpId: n.kpId,
          roomType: n.roomType,
          status: n.status,
          requires: Array.isArray(n.requires)
            ? [...n.requires]
            : [n.unlockAfterNodeId || n.parentNodeId].filter(Boolean),
        })),
      },
    }
  }
  return result
})
</script>
<style scoped>
.study-gate {
  position: absolute;
  z-index: 5;
  top: 118px;
  left: clamp(16px, 2vw, 36px);
  width: clamp(216px, 20vw, 274px);
  overflow: hidden;
  color: #ffedc7;
  background: linear-gradient(125deg, #512c19f5, #1e1513f5 70%);
  border: 1px solid #b18349;
  border-radius: 10px;
  box-shadow: 0 12px 32px #0008, inset 0 0 0 3px #1e121060, inset 0 0 0 4px #ffd99521;
}
.study-gate a {
  display: flex;
  align-items: center;
  color: inherit;
  text-decoration: none;
  transition: background 0.2s;
}
.study-gate a:hover,
.study-gate a:focus-visible {
  background: #ffb54321;
  color: #ffdc8c;
  outline: 2px solid #edbc69;
  outline-offset: -3px;
}
.gate-main {
  padding: 17px 13px;
  gap: 10px;
}
.gate-main strong,
.gate-main small {
  display: block;
}
.gate-main strong {
  font-size: 20px;
  letter-spacing: 0.08em;
}
.gate-main small {
  font-size: 12px;
  color: #ebc994;
  margin-top: 5px;
}
.gate-main > .trail-icon {
  margin-left: auto;
  color: #f6c37b;
}
.gate-icon {
  display: grid;
  place-items: center;
  width: 43px;
  height: 43px;
  font-size: 21px;
  border-radius: 50%;
  color: #401f12;
  border: 2px solid #58371d;
  background: linear-gradient(#fff1bc, #db9e55);
  box-shadow: 0 0 0 1px #f4c777, 0 0 18px #fec34a4a;
}
.gate-shortcuts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  background: #09090c44;
  border-top: 1px solid #efc98645;
}
.gate-shortcuts a {
  font-size: 13px;
  gap: 6px;
  justify-content: center;
  padding: 13px 0;
}
.gate-shortcuts a + a {
  border-left: 1px solid #efc98645;
}
.gate-shortcuts .trail-icon {
  color: #e9ae5a;
}
@media (min-width: 961px) and (max-width: 1160px) {
  .gate-main {
    padding: 16px 10px;
    gap: 7px;
  }
  .gate-main small {
    font-size: 11px;
    white-space: nowrap;
  }
}
@media (max-width: 960px) {
  .study-gate {
    position: relative;
    order: 2;
    inset: auto;
    width: calc(100% - 32px);
    max-width: 560px;
    margin: 10px auto 0;
    display: flex;
    align-items: stretch;
  }
  .gate-main {
    flex: 1;
    padding: 12px;
    gap: 8px;
  }
  .gate-main strong {
    font-size: 17px;
  }
  .gate-main small {
    font-size: 11px;
  }
  .gate-icon {
    width: 35px;
    height: 35px;
    font-size: 16px;
  }
  .gate-shortcuts {
    border: 0;
    display: flex;
  }
  .gate-shortcuts a {
    flex-direction: column;
    font-size: 12px;
    gap: 4px;
    padding: 8px 10px;
    border-left: 1px solid #efc98645;
  }
}
@media (max-width: 360px) {
  .gate-main > .trail-icon {
    display: none;
  }
  .gate-shortcuts a {
    padding: 8px 5px;
  }
}
</style>
