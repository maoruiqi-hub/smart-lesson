<template>
  <StudyShell :course="task?.courseCode" title="委托详情" :error="error" @retry="load">
    <div v-if="task" class="page-form">
      <article class="st-panel st-stack">
        <div class="st-row spread">
          <h2>{{ task.taskName || task.taskType }}</h2>
          <span :class="['st-tag', task.state]">{{ labels[task.state] }}</span>
        </div>
        <p style="white-space: pre-wrap">{{ task.description }}</p>
        <p class="muted">
          {{ typeName(task.taskType) }}　{{ task.deadline ? '截止 ' + dateLabel(task.deadline) : '不限时' }}
        </p>
        <p class="st-alert" v-if="task.state === 'returned' && task.records[0]?.feedback">
          退回意见　{{ task.records[0].feedback }}
        </p>
        <p v-if="task.automatic">
          {{
            task.videoRatio
              ? '完整覆盖视频 ' + Math.round(task.videoRatio * 100) + '% 后自动完成，重复观看不重复计算。'
              : '打开指定文档后，点击完成阅读。'
          }}
        </p>
        <p v-else>
          满分 {{ task.score ?? '待定' }} 分　已提交 {{ task.attempts }} / {{ task.maxAttempts }} 次
        </p>
        <a
          v-if="task.resourceUrl"
          :href="'/practical-training/' + task.resourceUrl"
          target="_blank"
          rel="noopener"
          >下载任务附件</a
        >
        <p v-if="reason(task)" class="st-alert">{{ reason(task) }}</p>
        <div class="st-actions">
          <router-link v-if="task.canSubmit" :to="start" :class="done(task) ? 'secondary' : 'primary'">
            {{
              task.state === 'returned'
                ? '按反馈修改'
                : task.attempts
                ? '再次提交'
                : hasDraft
                ? '继续'
                : task.isQuiz
                ? '开始测验'
                : '提交作业'
            }}
          </router-link>
          <router-link v-else-if="task.material" class="primary" :to="materialLink(local, task.material)">{{
            done(task) ? '回看材料' : '打开学习材料'
          }}</router-link>
          <a v-if="task.records.length" :class="done(task) ? 'primary' : 'secondary'" href="#my-records"
            >查看记录</a
          >
          <router-link
            :to="{ name: 'TaskList', params: { courseCode: task.courseCode }, query: context(local) }"
            >返回任务列表</router-link
          >
        </div>
      </article>
      <article class="st-panel st-stack" v-if="task.records.length" id="my-records">
        <h2>我的提交记录</h2>
        <div v-for="record in task.records" :key="record.submissionId" class="st-line">
          <b>第 {{ record.attemptNumber }} 次 · {{ labels[record.status] || record.status }}</b
          >　<small>{{ dateLabel(record.submitTime) }}</small>
          <p v-if="record.score != null">得分 {{ record.score }} 分</p>
          <p v-if="record.feedback">{{ record.feedback }}</p>
        </div>
      </article>
    </div>
  </StudyShell>
</template>
<script setup>
import { ref, onMounted, computed } from 'vue'
import { useRoute } from 'vue-router'
import { dateLabel } from './presentation'
import StudyShell from './StudyShell.vue'
import { taskDetail, reason, typeName, labels, done, materialLink, context, draftKey } from './api'
const route = useRoute(),
  task = ref(),
  error = ref(''),
  taskNo = route.params.taskNo
const local = computed(() => ({ params: { courseCode: task.value.courseCode }, query: route.query }))
const hasDraft = computed(
  () => !!sessionStorage.getItem(draftKey(taskNo, task.value.isQuiz ? 'quiz' : 'work'))
)
const start = computed(() =>
  task.value.isQuiz
    ? { name: 'QuizTake', params: { taskNo }, query: context(local.value) }
    : {
        name: 'TaskSubmit',
        params: { courseCode: task.value.courseCode, taskNo },
        query: context(local.value),
      }
)
async function load() {
  error.value = ''
  try {
    task.value = await taskDetail(taskNo)
  } catch (e) {
    error.value = e.message
  }
}
onMounted(load)
</script>
