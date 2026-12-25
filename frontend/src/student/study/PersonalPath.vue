<template>
  <section v-if="data?.nodes.length" class="field-banner personal-path" aria-label="个人学习建议">
    <div v-if="pick" class="path-layout">
      <section>
        <div class="path-label">
          ✦　{{ pick.count ? '错题回顾' : '建议从这里开始' }}　·　{{
            pick.point.mastery == null ? '未评估' : '掌握度 ' + pick.point.mastery + '%'
          }}
        </div>
        <h2>{{ pick.point.name }}</h2>
        <p>{{ pick.reason }}</p>
        <p v-if="pick.mistake?.stem" class="excerpt" :title="pick.mistake.stem">
          上次错题　{{ pick.mistake.stem }}
        </p>
        <div class="st-actions">
          <router-link
            v-if="pick.clip"
            class="primary"
            :to="materialLink(route, pick.clip.video, pick.point.kpId)"
          >
            <Icon name="play" /> {{ pick.count ? '回看错题切片' : '观看讲解' }}
            {{ segmentText(pick.clip.segment) }}
          </router-link>
          <router-link
            v-if="pick.point.canDrill"
            class="secondary"
            :to="pointLink(route, pick.point.kpId, true)"
            >练三题</router-link
          >
          <router-link v-else class="secondary" :to="pointLink(route, pick.point.kpId)"
            >查看知识点</router-link
          >
          <router-link class="path-graph" :to="graphLink(route, pick.point.kpId)">知识图谱 ›</router-link>
        </div>
        <p v-if="pick.clip" class="clip-name">视频 · {{ pick.clip.video.title }}</p>
        <p v-if="pick.count && !pick.clip">这个知识点还没有可用的视频切片。</p>
      </section>
      <div class="path-choices">
        <h3>{{ library ? '按知识点查看' : '我的学习路线' }} · 自选</h3>
        <button
          v-for="item in list"
          :key="item.point.kpId"
          :aria-pressed="item === pick"
          @click="chosen = item.point.kpId"
        >
          <span>{{ item.point.name }}</span>
          <small>{{ item.count ? '错 ' + item.count + ' 次' : states[item.point.state] }}</small>
        </button>
      </div>
    </div>
    <template v-else-if="data.nodes.every((n) => n.state === 'mastered')">
      <h2>已掌握本课全部知识点</h2>
      <p>暂无新的学习建议。你可以自由回看课程材料和历史错题。</p>
    </template>
    <p v-else>已掌握或近七天专项满分的内容暂不重复推荐。仍可自由浏览全部资料。</p>
    <p v-if="history.partial">部分错题未能读取，建议仅依据现有记录。</p>
  </section>
</template>
<script setup>
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { graphLink, pointLink, materialLink, states } from './api'
import { segmentText } from './presentation'
import { recommendations } from './personal'
import Icon from './TrailIcon.vue'
const props = defineProps({ data: Object, history: Object, library: Boolean, focus: String })
const route = useRoute(),
  chosen = ref('')
const list = computed(() => {
  const ranked = recommendations(props.data, props.history.rows).filter(
    (x) => !props.focus || x.point.kpId === props.focus
  )
  if (!props.library) return ranked.slice(0, 3)
  const targeted = ranked.filter((x) => x.count || x.clip)
  return targeted.length
    ? targeted.sort((a, b) => Number(!!(b.count && b.clip)) - Number(!!(a.count && a.clip)))
    : ranked.slice(0, 3)
})
const pick = computed(() => list.value.find((x) => x.point.kpId === chosen.value) || list.value[0])
</script>
<style scoped>
.path-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(260px, 32%);
  gap: 24px;
  align-items: center;
}
.study .path-layout .clip-name {
  margin-top: 7px;
  color: #edd2aa;
  font-size: 13px;
}
.path-label {
  color: #ffd588;
  font-weight: bold;
  letter-spacing: 0.075em;
  margin-bottom: 3px;
}
.path-layout .st-actions {
  margin-top: 15px;
}
.study .path-layout .path-graph {
  color: #ffe2a4;
}
.excerpt {
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.path-choices {
  background: #170e0bc9;
  border: 1px solid #c7955266;
  border-radius: 12px;
  padding: 13px 16px;
  max-height: 205px;
  overflow: auto;
}
.study .path-choices h3 {
  font-size: 14px;
  color: #ffd78f;
  margin-bottom: 5px;
}
.study .path-choices button {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  color: #ffeaca;
  width: 100%;
  padding: 6px 10px;
  border-radius: 5px;
}
.study .path-choices button:hover,
.study .path-choices [aria-pressed='true'] {
  background: #8f4c25;
  color: #fff9e9;
}
.study .path-choices small {
  color: inherit;
  white-space: nowrap;
}
@media (max-width: 760px) {
  .path-layout {
    grid-template-columns: 1fr;
    gap: 13px;
  }
}
</style>
