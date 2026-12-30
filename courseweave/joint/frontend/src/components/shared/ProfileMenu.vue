<script setup lang="ts">
import { ref } from 'vue'
import type { DropdownInstance } from 'element-plus'
import { CaretBottom, Setting, SwitchButton } from '@element-plus/icons-vue'

defineProps<{
  displayName: string
  avatarSrc: string
  identity: string
  info: { label: string; value: string }[]
  settingsLabel: string
  unread?: number
}>()
const emit = defineEmits<{ command: [command: string] }>()
const dropdown = ref<DropdownInstance>()
const trigger = ref<HTMLButtonElement>()

// Element Plus focuses the action list on open. Keep the identity visible on short screens.
function showIdentity(event: FocusEvent) {
  if ((event.target as HTMLElement).getAttribute('role') === 'menu') {
    (event.currentTarget as HTMLElement).scrollTop = 0
  }
}

function dismiss() {
  dropdown.value?.handleClose()
  trigger.value?.focus({ preventScroll: true })
}

function select(command: string) {
  trigger.value?.focus({ preventScroll: true })
  emit('command', command)
}
</script>

<template>
  <el-dropdown ref="dropdown" trigger="click" popper-class="profile-dropdown-popper" @command="select">
    <button ref="trigger" class="user-profile" type="button" @keydown.esc="dismiss"
      :aria-label="unread ? '打开个人菜单，有未读消息' : '打开个人菜单'">
      <span class="avatar-wrap">
        <el-avatar class="profile-avatar" :size="36" :src="avatarSrc" aria-hidden="true">{{ displayName.slice(0, 1) }}</el-avatar>
        <span v-if="unread" class="unread-dot" aria-hidden="true" />
      </span>
      <span class="user-info"><span class="user-name">{{ displayName }}</span></span>
      <el-icon class="dropdown-icon"><CaretBottom /></el-icon>
    </button>
    <template #dropdown>
      <div class="profile-menu-card" @focusin="showIdentity" @keydown.esc="dismiss">
        <div class="profile-menu-head">
          <el-avatar class="profile-avatar" :size="44" :src="avatarSrc" aria-hidden="true">{{ displayName.slice(0, 1) }}</el-avatar>
          <div class="profile-identity">
            <strong>{{ displayName }}</strong>
            <span>{{ identity }}</span>
          </div>
        </div>
        <div class="profile-menu-info">
          <div v-for="row in info" :key="row.label" class="info-row">
            <span>{{ row.label }}</span>
            <strong :title="row.value">{{ row.value }}</strong>
          </div>
        </div>
        <el-dropdown-menu>
          <el-dropdown-item command="settings">
            <el-icon><Setting /></el-icon>{{ settingsLabel }}
          </el-dropdown-item>
          <slot />
          <el-dropdown-item divided command="logout">
            <el-icon><SwitchButton /></el-icon>退出登录
          </el-dropdown-item>
        </el-dropdown-menu>
      </div>
    </template>
  </el-dropdown>
</template>

<style scoped>
.user-profile {
  display: flex; align-items: center; gap: 10px; padding: 4px 8px 4px 4px; border-radius: 20px;
  background: transparent; border: none; outline: none; cursor: pointer; transition: background-color 0.2s ease;
}
.user-profile:hover { background-color: var(--bg-page, #f5f7f8); }
.profile-avatar {
  --el-avatar-bg-color: #e1f3ee;
  --el-avatar-text-color: var(--el-color-primary-dark-2);
  --el-avatar-text-size: 16px;
  flex-shrink: 0;
  font-weight: 600;
  line-height: 1;
}

.user-info { display: flex; flex-direction: column; text-align: left; }
.user-name { color: var(--text-main, #20363e); font-size: 14px; font-weight: 600; line-height: 1.2; }

.dropdown-icon { color: var(--text-secondary, #66768b); transition: transform 0.2s ease; margin-left: 2px; }
.user-profile[aria-expanded="true"] .dropdown-icon { transform: rotate(180deg); }

:global(.profile-dropdown-popper) { width: min(260px, calc(100vw - 16px)); border-radius: 16px !important; box-shadow: 0 10px 30px rgba(0, 0, 0, 0.08) !important; padding: 4px !important; }
.profile-menu-head { display: flex; align-items: center; gap: 12px; padding: 12px 16px; }
.profile-menu-head .profile-avatar { --el-avatar-text-size: 20px; }
.profile-identity { display: grid; min-width: 0; gap: 2px; overflow-wrap: anywhere; }
.profile-identity strong { color: var(--text-main, #20363e); font-size: 15px; line-height: 1.4; }
.profile-identity span { color: var(--text-secondary, #66768b); font-size: 12px; }
.profile-menu-info { display: flex; flex-direction: column; gap: 8px; margin: 0 8px 8px; padding: 12px; border-radius: 12px; background: #f8fafc; }
.info-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; font-size: 12px; }
.info-row strong { max-width: 140px; overflow: hidden; font-size: 12px; font-weight: 700; text-overflow: ellipsis; white-space: nowrap; }

.user-profile:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: -2px }
.user-name { max-width: 16ch; text-overflow: ellipsis; overflow: hidden; white-space: nowrap }
.avatar-wrap { position: relative; display: flex }
.unread-dot {
  position: absolute; top: 0; right: 0; width: 10px; height: 10px; border-radius: 50%;
  border: 1.5px solid white; background: #e7474c;
}
.profile-menu-card { max-height: calc(100dvh - 92px); overflow-y: auto; overscroll-behavior: contain }
@media (prefers-reduced-motion: reduce) {
  .user-profile, .dropdown-icon { transition: none }
}
</style>
