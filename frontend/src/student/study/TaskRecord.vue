<template>
  <StudyShell :course="task?.courseCode" title="任务详情" :error="error" @retry="load">
    <div v-if="task" class="page-form">
      <p v-if="receipt" class="st-panel submitted-note" role="status">提交成功　·　第 {{receipt.attemptNumber}} 次　·　{{labels[receipt.status] || '已收到'}}<span v-if="receipt.score!=null">　得分 {{receipt.score}} 分</span><br><small>{{dateLabel(receipt.submitTime)}}　提交编号 {{receipt.submissionId}}</small></p>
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
              ? '看完视频的 ' + Math.round(task.videoRatio * 100) + '% 后自动完成，重复观看不重复计算。'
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
          <router-link v-else-if="task.material" class="primary" :to="materialLink(local, task.material, undefined, false, taskNo)">{{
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
          <small v-if="record.submissionId" class="record-no">　提交编号 {{record.submissionId}}</small>
          <p v-if="record.score != null">得分 {{ record.score }} 分</p>
          <p v-if="record.feedback">老师评语　{{ record.feedback }}</p>
          <details v-if="record.content || attachmentLink(record.filePath)" class="record-content">
            <summary>查看这次提交的内容</summary>
            <p v-if="record.content">{{ record.content }}</p>
            <a v-if="attachmentLink(record.filePath)" :href="attachmentLink(record.filePath)" target="_blank" rel="noopener">附件　{{ attachmentName(record.filePath) }}</a>
          </details>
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
import { attachmentLink, attachmentName, taskDetail, reason, typeName, labels, done, materialLink, context, draftKey, stored } from './api'
const route = useRoute(),
  task = ref(),
  error = ref(''),
  taskNo = route.params.taskNo
const local = computed(() => ({ params: { courseCode: task.value.courseCode }, query: route.query }))
const hasDraft = computed(
  () => !!stored(draftKey(taskNo, task.value.isQuiz ? 'quiz' : 'work',task.value.courseCode))
)
const receipt = computed(() => route.query.receipt && task.value?.records.find(r => String(r.submissionId) === route.query.receipt))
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
    const data = await taskDetail(taskNo)
    if (route.query.courseId && String(data.courseCode) !== route.query.courseId) throw new Error('这项任务不属于当前课程，请从课程任务重新进入。')
    task.value = data
  } catch (e) {
    error.value = e.message
  }
}
onMounted(load)
</script>
<style scoped>
.submitted-note { border-left:4px solid #2f8166; color:#155b4b; line-height:1.9; overflow-wrap:anywhere; }
.record-no,.record-content {overflow-wrap:anywhere;}
.record-content{margin-top:8px}
.record-content summary{cursor:pointer;color:#286154}
.record-content p{white-space:pre-wrap;line-height:1.65;margin:8px 0}
</style>
