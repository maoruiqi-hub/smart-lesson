<template>
  <main class="course-hall">
    <header>
      <router-link v-if="current" :to="destination('home', { courseId: current })">‹　返回营地</router-link>
      <span v-else>星火营地</span>
      <button :disabled="leaving" @click="signOut">退出登录</button>
    </header>
    <div class="hall-content">
      <h1>我的课程</h1>
      <p v-if="route.query.unavailable" role="alert">这条链接中的课程无法打开，请重新选择。</p>
      <div class="bookcase">
        <aside>
          <form class="search" @submit.prevent="search">
            <input v-model="keyword" type="search" placeholder="输入课程名" aria-label="搜索课程" @search="search" />
            <button>搜索</button>
          </form>
          <p v-if="loading" role="status">正在读取课程…</p>
          <template v-else-if="!courses.length">
            <p>{{ error || (searched ? '没有找到这门课，请换个关键词。' : '暂未加入课程，请联系老师确认选课情况。') }}</p>
            <button class="underlined" @click="reset">{{ searched ? '查看所有课程' : '刷新课程' }}</button>
          </template>
          <div v-else class="titles" aria-label="选择课程">
            <button v-for="course in courses" :key="course.courseCode" :aria-pressed="selected === course" @click="selected = course">
              <span>{{ course.courseName }}</span>
              <small v-if="String(course.courseCode) === current">当前课程</small>
              <small v-else-if="course.teacher">{{ course.teacher }}</small>
            </button>
          </div>
        </aside>
        <article v-if="selected && !loading">
          <div class="cover">
            <img v-if="cover && !imageFailed" :src="cover" alt="" @error="imageFailed = true" />
            <h2>{{ selected.courseName }}</h2>
          </div>
          <section>
            <div class="course-meta"><span v-if="selected.teacher">授课老师　{{ selected.teacher }}</span><span v-if="selected.lessonCount != null">{{ selected.lessonCount }} 课时</span><span v-if="selected.credits != null">{{ selected.credits }} 学分</span></div>
            <p v-if="selected.description">{{ selected.description }}</p>
            <div class="ledger" aria-live="polite">
              <template v-if="summary">
                <span>{{ summary.progress }}</span><span>{{ summary.todo }}</span>
              </template>
              <span v-else>{{ reading ? '正在读取学习进度…' : '暂时读不到进度，仍可进入课程。' }}</span>
            </div>
            <footer>
              <button @click="open(true)">课程内容</button>
              <button class="gold" @click="open(false)">{{ deepLink ? '继续访问' : current === code ? '返回营地' : '进入营地' }}　›</button>
            </footer>
          </section>
        </article>
      </div>
    </div>
  </main>
</template>
<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { searchCourse } from '../../api'
import { snapshot, unwrap, done } from '../study/api'
import { cacheCourseNames } from '../../utils/authContext'
import { destination, explicitCourse, resolveLink } from '../tower/navigation'
import { logout } from '../tower/api'

const route = useRoute(), router = useRouter()
const current = localStorage.getItem('courseId')
const courses = ref([]), selected = ref(null), keyword = ref(''), searched = ref('')
const summary = ref(null), reading = ref(false), error = ref(''), loading = ref(false)
const imageFailed = ref(false), leaving = ref(false)
const code = computed(() => String(selected.value?.courseCode || ''))
const cover = computed(() => {
  const path = selected.value?.coverUrl
  return !path || /^(https?:\/\/|\/practical-training\/)/i.test(path) ? path : '/practical-training/' + path.replace(/^\/+/, '')
})
const link = resolveLink(router, route.query.redirect, 'student')
const deepLink = computed(() => link && link.name !== 'CourseList' && (!explicitCourse(link) || explicitCourse(link) === code.value))
let ticket = 0
async function search() {
  const id = ++ticket
  const text = keyword.value.trim()
  loading.value = true
  error.value = ''
  try {
    const list = await unwrap(searchCourse(text))
    if (ticket !== id) return
    courses.value = Array.isArray(list) ? list : []
    if (!text) cacheCourseNames(courses.value)
    selected.value = courses.value.find(c => String(c.courseCode) === (explicitCourse(link) || current)) || courses.value[0] || null
  } catch {
    if (ticket !== id) return
    selected.value = null
    courses.value = []
    error.value = '暂时读不到课程，请检查连接后刷新。'
  } finally {
    if (id === ticket) {
      loading.value = false
      searched.value = text
    }
  }
}
function reset() { keyword.value = ''; search() }
watch(selected, async (course, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  imageFailed.value = false
  summary.value = null
  if (!course) return
  reading.value = true
  try {
    const data = await snapshot(String(course.courseCode))
    if (!active) return
    const pending = data.tasks.filter(t => !done(t)).length
    summary.value = {
      progress: data.unavailable.includes('graph') ? '知识图谱暂不可用' : data.nodes.length
        ? `已掌握 ${data.nodes.filter(n => n.state === 'mastered').length} / ${data.nodes.length} 个知识点` : '尚未发布知识点',
      todo: data.unavailable.includes('tasks') ? '任务暂不可用' : !data.tasks.length ? '暂无任务' : pending ? `还有 ${pending} 项任务` : '任务已全部完成',
    }
  } catch { /* 进度加载失败不阻止选课。 */ }
  finally { if (active) reading.value = false }
})
function open(overview) {
  if (overview) return router.push({ name:'CourseDetail', params:{ code: code.value } })
  if (deepLink.value && !explicitCourse(link)) {
    return router.push({ path: link.path, query: { ...link.query, courseId: code.value }, hash: link.hash })
  }
  return router.push(deepLink.value ? link.fullPath : destination('home', { courseId: code.value }))
}
async function signOut() {
  try {
    await ElMessageBox.confirm('登塔进度和已提交的作业会保留，当前标签页的未交草稿和未同步记录会清除。', '退出登录',
      {confirmButtonText:'确认退出', cancelButtonText:'留在这里', customClass:'study-confirm'})
  } catch { return }
  leaving.value = true
  try { await logout(router) } catch (error) { ElMessage.error(error?.message || '退出失败，请重试。') }
  finally { leaving.value = false }
}
onMounted(search)
</script>
<style scoped>
.course-hall {min-height:100vh;color:#f8edcf;background:linear-gradient(105deg,#090f12ed,#0b1115ba),url('../../assets/game/backgrounds/generated/bg-shop-mystic-bookstore.jpg') center/cover fixed;font:16px/1.65 'Microsoft YaHei UI',sans-serif}
.course-hall * {box-sizing:border-box}
header {display:flex;justify-content:space-between;padding:16px 5%;background:#0e1212c7;border-bottom:1px solid #ddbb7b44}
header a,button, header span {color:#efd09b;background:none;border:0;text-decoration:none;font:inherit}
button {cursor:pointer;padding:0}
button:hover, header a:hover {color:white}
.hall-content {width:min(1060px,90%);margin:auto;padding:clamp(28px,7vh,90px) 0}
h1,h2 {font-family:'STZhongsong','Songti SC','SimSun',serif;letter-spacing:.04em;overflow-wrap:anywhere;line-height:1.3}
h1 {margin:0 0 28px;font-size:clamp(32px,4vw,49px)}
.bookcase {display:grid;grid-template-columns: minmax(225px, 33%) 1fr;align-items:start;gap:5%}
.search {display:flex;gap:16px;align-items:center;border-bottom:1px solid #e7c48d60;padding:10px 4px;margin-bottom:18px}
input {background:transparent;min-width:0;flex:1;border:none;font:inherit;color:#fff5db}
input::placeholder {color:#c2bcae}
.titles {display:grid;gap:8px;max-height:57vh;overflow-y:auto}
.titles button {text-align:left;display:grid;gap:3px;padding:16px 20px;overflow-wrap:anywhere;border-left:3px solid transparent;background:#161d1db5}
.titles button[aria-pressed=true] {border-color:#efc886;background:linear-gradient(90deg,#624b30d9,#43392b72);color:#fff4d9}
small,.course-meta,p {color:#cdc6b6}
.underlined {text-decoration:underline;text-underline-offset:6px}
article {min-width:0;border:1px solid #edc2804d;background:#171e1eeb;border-radius:6px;overflow:hidden;box-shadow:0 16px 42px #0005}
.cover {position:relative;min-height:clamp(156px,26vh,270px);display:flex;align-items:end;padding:24px 30px;background:url('../../assets/game/backgrounds/generated/bg-run-entry-python-tower.jpg') center 47%/cover}
.cover img,.cover:after {position:absolute;inset:0;width:100%;height:100%;object-fit:cover}
.cover:after {content:'';background:linear-gradient(transparent 5%,#10161540 40%,#131a1af7)}
h2 {font-size:clamp(25px,3vw,37px);margin:0;position:relative;z-index:1;text-shadow:0 2px 6px #000}
section {padding:18px 30px 26px}
.course-meta,.ledger,footer {display:flex;gap:14px 24px;align-items:center;flex-wrap:wrap}
.course-meta {font-size:14px}
p {margin:10px 0 20px;white-space:pre-wrap;overflow-wrap:anywhere}
.ledger {border-block:1px solid #edc28038;color:#e9cc9e;padding:14px 0;margin:16px 0 22px;justify-content:space-between}
footer {justify-content:flex-end}
.gold {border-radius:4px;color:#30200f;background:linear-gradient(#f2d59e,#daac67);min-width:44%;padding:9px 16px;font-weight:600}
.gold:hover {filter:brightness(1.08);color:#30200f}
@media (max-width:720px) {
  .bookcase {grid-template-columns:1fr;gap:22px}
  .hall-content {padding-top:25px}
  h1 {margin-bottom:10px}
  .titles {max-height:150px}
  .titles button {display:flex;justify-content:space-between;align-items:center;padding:11px 13px;gap:10px}
  small {flex-shrink:0}
  section,.cover {padding:16px 19px}
  .ledger {font-size:14px;gap:5px}
  footer {justify-content:space-between;gap:12px}
}
</style>
