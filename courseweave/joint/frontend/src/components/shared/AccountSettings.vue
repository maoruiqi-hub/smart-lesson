<script setup lang="ts">
import { ref } from 'vue'
import { Check, Connection, EditPen, Key, Message, User, Lock } from '@element-plus/icons-vue'

defineProps<{
  teacher?: boolean
  course?: string
  user?: { profile?: Record<string, unknown>; username?: string; realName?: string; avatarUrl?: string; email?: string } | null
  profile: { realName: string; school: string; email: string; department: string; title: string }
  classes: readonly { id: number; className: string; semester?: string; status?: string; inviteCode?: string }[]
  saving: boolean
  classesLoading?: boolean
  avatarUploading: boolean
}>()
const emit = defineEmits<{ save: []; avatar: [event: Event]; password: []; email: [] }>()
const avatarInputRef = ref<HTMLInputElement | null>(null)
</script>

<template>
  <section class="wenshu-settings-container">

    <header class="settings-hero">
      <h1 class="page-title">{{ teacher ? '个人中心' : '个人设置' }}</h1>
      <button class="save-btn" type="button" :disabled="saving" @click="emit('save')">
        <el-icon><Check /></el-icon> {{ saving ? '保存中...' : '保存更改' }}
      </button>
    </header>

    <div class="settings-content-scroll">

      <article class="modern-card profile-card">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-blue"><User /></el-icon>
            <h2>基本资料</h2>
          </div>
        </div>

        <div class="profile-body">
          <div class="avatar-section">
            <input
              ref="avatarInputRef"
              type="file"
              accept="image/*"
              style="display: none;"
              @change="emit('avatar', $event)"
            />
            <div class="avatar-wrapper">
              <el-avatar
                :size="100"
                :src="user?.avatarUrl || ''"
                class="user-avatar"
              >{{ (user?.realName || user?.username || (teacher ? '教师' : '学生')).slice(0, 1) }}</el-avatar>
              <button class="avatar-edit-btn" type="button" aria-label="更换头像" :disabled="avatarUploading" @click="avatarInputRef?.click()">
                <el-icon v-if="avatarUploading" class="is-loading"><EditPen /></el-icon>
                <el-icon v-else><EditPen /></el-icon>
              </button>
            </div>
            <span class="avatar-hint">支持 JPG、PNG 格式，最大 5MB</span>
          </div>

          <div class="form-section">
            <div class="form-group">
              <label class="form-label">真实姓名</label>
              <el-input v-model="profile.realName" class="modern-input" placeholder="请输入真实姓名" />
            </div>
            <div class="form-group">
              <label class="form-label">{{ teacher ? '工号' : '学号' }} (不可修改)</label>
              <el-input :model-value="String(teacher ? user?.profile?.teacherNo || user?.username || '' : user?.profile?.studentNo || '未绑定学号')" disabled class="modern-input" />
            </div>
            <div class="form-group">
              <label class="form-label">学校</label>
              <el-input v-model="profile.school" class="modern-input" placeholder="请输入学校" />
            </div>
            <div class="form-group">
              <label class="form-label">邮箱</label>
              <el-input v-model="profile.email" :disabled="teacher" class="modern-input" placeholder="请输入邮箱" />
            </div>
            <div class="form-group">
              <label class="form-label">院系</label>
              <el-input v-model="profile.department" class="modern-input" placeholder="请输入院系" />
            </div>
            <div class="form-group">
              <label class="form-label">{{ teacher ? '职称' : '年级' }}</label>
              <el-input v-model="profile.title" class="modern-input" :placeholder="teacher ? '请输入职称' : '请输入年级'" />
            </div>
          </div>
        </div>
      </article>

      <article class="modern-card class-card">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-green"><Connection /></el-icon>
            <h2>{{ teacher ? '我的教学班' : '我的班级' }}</h2>
          </div>
        </div>
        <div v-if="classesLoading" class="classes-loading">
          <el-icon class="is-loading"><Key /></el-icon> 加载中...
        </div>
        <div v-else-if="classes.length === 0" class="classes-empty">
          <p v-if="teacher">暂无教学班，可在班级管理中创建。</p>
          <p v-else>暂未加入任何班级</p>
          <p v-if="!teacher" class="classes-hint">可在首页输入邀请码加入班级</p>
        </div>
        <div v-else class="class-list">
          <div v-for="cls in classes" :key="cls.id" class="class-item">
            <div class="class-info">
              <h3>{{ cls.className }}</h3>
              <p>{{ cls.semester }} · {{ teacher ? course : (cls.status === 'OPEN' ? '进行中' : '已归档') }}</p>
            </div>
            <span v-if="teacher" class="class-code">邀请码　{{ cls.inviteCode }}</span>
            <span class="class-status" :class="cls.status === 'OPEN' ? 'status-open' : 'status-archived'">
              {{ cls.status === 'OPEN' ? '进行中' : '已归档' }}
            </span>
          </div>
        </div>
      </article>

      <article class="modern-card account-card">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-warn"><Lock /></el-icon>
            <h2>账号与安全</h2>
          </div>
        </div>

        <div class="account-list">
          <div class="account-item">
            <div class="item-left">
              <div class="item-icon-box orange-light">
                <el-icon><Key /></el-icon>
              </div>
              <div class="item-info">
                <h3>登录密码</h3>

              </div>
            </div>
            <button class="action-btn ghost" type="button" @click="emit('password')">修改密码</button>
          </div>

          <div class="account-item">
            <div class="item-left">
              <div class="item-icon-box blue-light">
                <el-icon><Message /></el-icon>
              </div>
              <div class="item-info">
                <h3>绑定邮箱</h3>
                <p>{{ user?.email || '未绑定邮箱' }}</p>
              </div>
            </div>
            <button class="action-btn ghost" type="button" @click="emit('email')">更换邮箱</button>
          </div>
        </div>
      </article>

    </div>

    <slot />
  </section>
</template>

<style scoped>
/* =========== 核心设计系统变量 =========== */
.wenshu-settings-container {
  --warning-color: #FF7D00;
  --text-main: #1D2129;
  --text-regular: #4E5969;
  --text-secondary: #617087;
  --border-light: #F2F3F5;
  --bg-white: #FFFFFF;
  --bg-page: transparent;
  --card-shadow: 0 4px 20px rgb(14 39 86 / 4%);

  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 20px;
  height: 100%;
  min-height: 0;
}

/* =========== 1. 顶部 Hero 区 =========== */
.settings-hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
  padding: 16px clamp(16px, 2vw, 32px);
  border-radius: 18px;
  background: var(--bg-white);
  border: 1px solid var(--border-light);
  box-shadow: var(--card-shadow);
}
.page-title { margin: 0; font-size: 22px; font-weight: 650; color: #20363e; }

.save-btn {
  background: var(--primary-color);
  color: white; border: none;
  padding: 10px 24px; border-radius: 10px; font-size: 14px; font-weight: 600;
  cursor: pointer; display: flex; align-items: center; gap: 6px;
  transition: background-color 0.18s;
}
.save-btn:hover { background: var(--primary-hover); transform: translateY(-2px); }

/* =========== 滚动内容区 =========== */
.settings-content-scroll {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding-right: 6px;
  padding-bottom: 20px;
}
.settings-content-scroll::-webkit-scrollbar { width: 5px; }
.settings-content-scroll::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 10px; }

/* 基础卡片规范 */
.modern-card {
  background: var(--bg-white);
  border-radius: 10px;
  padding: 28px 32px;
  border: 1px solid #e1ebe9;
}

.card-header { margin-bottom: 24px; border-bottom: 1px solid var(--border-light); padding-bottom: 16px; }
.card-title { display: flex; align-items: center; gap: 10px; }
.card-title h2 { margin: 0; font-size: 18px; font-weight: 700; color: var(--text-main); }
.icon-blue { color: var(--primary-color); font-size: 20px; }
.icon-warn { color: var(--warning-color); font-size: 20px; }

/* =========== 2. 基本资料 (聚合排版) =========== */
.profile-body {
  display: flex;
  gap: 48px;
  align-items: flex-start;
}

/* 左侧头像 */
.avatar-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  width: 140px;
  flex-shrink: 0;
}

.avatar-wrapper {
  position: relative;
  width: 100px; height: 100px;
  border-radius: 50%;
  padding: 4px;
  border: 2px dashed #E5E6EB;
}

.user-avatar { width: 100%; height: 100%; border-radius: 50%; }

.avatar-edit-btn {
  position: absolute; right: -4px; bottom: 0;
  width: 32px; height: 32px; border-radius: 50%;
  background: var(--primary-color); color: white;
  border: 3px solid var(--bg-white);
  display: flex; align-items: center; justify-content: center;
  cursor: pointer; transition: 0.3s;
}
.avatar-edit-btn:hover { transform: scale(1.1); background: var(--primary-hover); }

.avatar-hint { font-size: 12px; color: var(--text-secondary); text-align: center; }

/* 右侧表单 */
.form-section {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 24px 32px;
}

.form-group { display: flex; flex-direction: column; gap: 8px; }
.form-label { font-size: 13px; font-weight: 600; color: var(--text-regular); }

/* 深度覆盖 Element Plus Input 样式，使其更现代 */
.modern-input :deep(.el-input__wrapper) {
  background-color: #F7F8FA;
  border-radius: 12px;
  box-shadow: none;
  border: 1px solid transparent;
  height: 44px;
  padding: 0 16px;
  transition: all 0.3s;
}
.modern-input :deep(.el-input__wrapper:hover) { background-color: #F2F3F5; }
.modern-input :deep(.el-input__wrapper.is-focus) {
  background-color: var(--bg-white);
  border-color: var(--primary-color);
  box-shadow: 0 0 0 3px rgba(59, 108, 255, 0.1);
}
.modern-input :deep(.is-disabled .el-input__wrapper) {
  background-color: #F2F3F5;
  color: var(--text-secondary);
}
.modern-input :deep(.el-input__inner) {
  color: var(--text-main); font-weight: 500; font-size: 14px;
}

/* =========== 3. 账号与安全 =========== */
.account-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.account-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px 24px;
  background: #F7F8FA;
  border-radius: 16px;
  border: 1px solid transparent;
  transition: 0.3s;
}

.account-item:hover {
  background: var(--bg-white);
  border-color: var(--border-light);
  box-shadow: 0 4px 12px rgba(0,0,0,0.03);
}

.item-left { display: flex; align-items: center; gap: 16px; }

.item-icon-box {
  width: 46px; height: 46px; border-radius: 12px;
  display: flex; align-items: center; justify-content: center; font-size: 20px;
}
.orange-light { background: #FFF7E8; color: var(--warning-color); }
.blue-light { background: #F0F4FF; color: var(--primary-color); }

.item-info h3 { margin: 0 0 6px 0; font-size: 15px; font-weight: 700; color: var(--text-main); }
.item-info p { margin: 0; font-size: 13px; color: var(--text-secondary); }

.action-btn.ghost {
  background: var(--bg-white);
  color: var(--primary-color);
  border: 1px solid #DCE5FF;
  padding: 8px 20px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: 0.3s;
}
.action-btn.ghost:hover { background: #F0F4FF; border-color: var(--primary-color); }

/* =========== 班级列表 =========== */
.icon-green { color: #10b981; font-size: 20px; }

.classes-loading {
  display: flex; align-items: center; gap: 8px;
  padding: 20px 0; color: var(--text-secondary); font-size: 14px;
}

.classes-empty {
  text-align: center; padding: 24px 0;
}
.classes-empty p { margin: 0; color: var(--text-secondary); font-size: 14px; }
.classes-hint { margin-top: 4px !important; font-size: 13px !important; color: var(--text-secondary) !important; }

.class-list { display: flex; flex-direction: column; gap: 12px; }

.class-item {
  display: flex; align-items: center; justify-content: space-between;
  padding: 16px 20px; background: #F7F8FA; border-radius: 12px;
  border: 1px solid transparent; transition: 0.3s;
}
.class-item:hover {
  background: var(--bg-white); border-color: var(--border-light);
  box-shadow: 0 4px 12px rgba(0,0,0,0.03);
}

.class-info h3 { margin: 0 0 4px 0; font-size: 15px; font-weight: 600; color: var(--text-main); }
.class-info p { margin: 0; font-size: 13px; color: var(--text-secondary); }

.class-status {
  padding: 4px 12px; border-radius: 6px; font-size: 12px; font-weight: 600;
}
.status-open { color: #10b981; background: #ecfdf5; }
.status-archived { color: var(--text-secondary); background: #F2F3F5; }

/* =========== 响应式 =========== */
@media (max-width: 960px) {
  .profile-body { flex-direction: column; align-items: center; gap: 32px; }
  .form-section { width: 100%; }
}

@media (max-width: 640px) {
  .settings-hero { flex-direction: column; align-items: stretch; gap: 16px; }
  .form-section { grid-template-columns: 1fr; }
  .account-item { flex-direction: column; align-items: stretch; gap: 16px; }
  .action-btn.ghost { width: 100%; }
}
.class-code { margin-left:auto; color:var(--text-secondary); font-size:12px; padding:4px 10px; background:#f0f4ff; border-radius:6px }
.class-item { gap:12px; flex-wrap:wrap }
.class-info,.item-info { overflow-wrap:anywhere; min-width:0 }
@media (max-width:760px) { .page-title { font-size:19px } }
@media (max-width:640px) {
  .modern-card { padding:20px 16px }
  .class-info { width:100% }
  .class-code { margin-left:0 }
}
@media (prefers-reduced-motion:reduce) { .save-btn:hover { transform:none } }
</style>
