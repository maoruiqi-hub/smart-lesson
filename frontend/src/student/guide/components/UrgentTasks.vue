<template>
  <section class="urgent-tasks" data-testid="urgent-tasks">
    <header>
      <div>
        <p class="kicker">DEADLINES · 临近到期</p>
        <h3>最近到期任务</h3>
      </div>
      <span v-if="tasks.length" class="count">{{ tasks.length }} 项</span>
    </header>
    <ul v-if="tasks.length" class="task-list">
      <li v-for="task in tasks" :key="task.taskNo">
        <div class="task-copy">
          <strong>{{ task.taskName || `任务 ${task.taskNo}` }}</strong>
          <span>{{ task.deadlineLabel }} · {{ stateLabel(task.state) }}</span>
        </div>
        <el-button size="small" type="warning" plain @click="openTask(task)">去完成</el-button>
      </li>
    </ul>
    <p v-else class="empty">暂无临近到期任务</p>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { sortUrgentTasks } from '../model'
import { resolveStepLocation } from '../destinations'

const props = defineProps({
  tasks: { type: Array, default: () => [] },
  context: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['navigate'])

const tasks = computed(() => sortUrgentTasks(props.tasks).slice(0, 3))
const stateLabel = state => ({
  pending: '待提交',
  returned: '已退回',
  overdue: '已逾期'
}[state] || '待处理')

const openTask = task => {
  const location = resolveStepLocation({ type: 'task', taskNo: task.taskNo, kpId: task.kpIds?.[0] || '' },
    { ...props.context, recId: props.context.recId || '' })
  if (location) emit('navigate', location, { type: 'task', taskNo: task.taskNo })
}
</script>

<style scoped>
.urgent-tasks { padding: 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; }
header { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h3 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 20px; }
.count { color: #e8b85b; font-size: 12px; }
.task-list { list-style: none; display: grid; gap: 0; margin: 12px 0 0; padding: 0; }
.task-list li { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 0; border: 0; border-bottom: 1px solid rgba(232, 184, 91, .12); border-radius: 0; background: transparent; transition: background .15s ease; }
.task-list li:last-child { border-bottom: 0; }
.task-list li:hover { background: rgba(232, 184, 91, .08); }
.task-list :deep(.el-button) { border-color: rgba(232, 184, 91, .38); color: #f5dfb8; background: rgba(20, 14, 13, .45); }
.task-list :deep(.el-button:hover) { border-color: rgba(232, 184, 91, .72); color: #ffda85; background: rgba(232, 184, 91, .14); }
.task-copy { display: grid; gap: 3px; min-width: 0; }
.task-copy strong { overflow: hidden; color: #fff1c9; text-overflow: ellipsis; white-space: nowrap; }
.task-copy span { color: #cdb58e; font-size: 12px; }
.empty { margin: 12px 0 0; color: #cdb58e; font-size: 13px; }
</style>
