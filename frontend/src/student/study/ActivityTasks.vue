<template>
  <el-dialog
    class="tower-assignments"
    title="活动挑战"
    width="min(500px, 92vw)"
    :model-value="visible"
    append-to-body
    @close="$emit('close')"
    @open="load"
  >
    <div class="activity-list">
      <p v-if="loading">正在读取老师布置的任务…</p>
      <p v-else-if="message" role="alert">{{ message }} <button @click="load">重试</button></p>
      <p v-else-if="!items.length">老师还没有给你分配任务。</p>
      <router-link
        v-for="task in items"
        :key="task.taskNo"
        :to="{
          name: 'TaskDetail',
          params: { taskNo: task.taskNo },
          query: { courseId: course, from: 'map' },
        }"
      >
        <span>{{ task.taskName || task.taskType }}</span
        ><small>{{ labels[task.state] }}</small
        ><Icon name="arrow" />
      </router-link>
    </div>
  </el-dialog>
</template>
<script setup>
import { ref } from 'vue'
import { taskList, labels } from './api'
import Icon from './TrailIcon.vue'
const props = defineProps({ course: String, visible: Boolean })
defineEmits(['close'])
const items = ref([]),
  message = ref(''),
  loading = ref(false)
async function load() {
  items.value = []
  message.value = ''
  loading.value = true
  try {
    items.value = await taskList(props.course)
  } catch (e) {
    message.value = e.message
  } finally {
    loading.value = false
  }
}
</script>
<style scoped>
:global(.el-dialog.tower-assignments) {
  --el-dialog-bg-color: #281611;
  --el-text-color-primary: #ffdfa1;
  --el-color-info: #ffdfa1;
  --el-color-primary: #fff3d4;
  color: #fff1d7;
  background: linear-gradient(130deg, #412116, #160f0e);
  border: 1px solid #af7c41;
  border-radius: 12px;
  box-shadow: 0 16px 56px #0009;
}
.activity-list {
  color: #ffe8c1;
  max-height: 60vh;
  overflow: auto;
}
.activity-list button {
  cursor: pointer;
  color: #ffdaa3;
  padding: 4px 9px;
  border-radius: 5px;
  border: 1px solid #a2703f;
  background: #6e3417;
}
.activity-list {
  display: grid;
  gap: 10px;
}
.activity-list a {
  display: flex;
  align-items: center;
  gap: 12px;
  border-radius: 6px;
  padding: 14px;
  color: #fff1d7;
  background: #fff7e010;
  border: 1px solid #a16e3c70;
  font-weight: bold;
  text-decoration: none;
}
.activity-list a:hover {
  background: #84431e;
}
.activity-list small {
  margin-left: auto;
  white-space: nowrap;
  color: #ffc884;
}
</style>
