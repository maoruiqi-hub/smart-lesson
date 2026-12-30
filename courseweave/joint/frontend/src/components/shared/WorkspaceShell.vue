<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import { useRoute } from 'vue-router'

defineProps<{
  home: string
  navLabel: string
  items: readonly { path: string; label: string; icon: Component; badge?: () => number }[]
  flush?: boolean
}>()

const route = useRoute()
const narrow = window.matchMedia?.('(max-width: 960px)')
const compact = ref(narrow?.matches ?? false)
const collapsed = ref(compact.value)
const overlay = computed(() => compact.value && !collapsed.value)
const toggle = ref<HTMLButtonElement>()
const nav = ref<HTMLElement>()

function fitSidebar() {
  compact.value = collapsed.value = narrow?.matches ?? false
}
function dismiss() {
  if (!overlay.value) return
  collapsed.value = true
  void nextTick(() => toggle.value?.focus())
}
function revealCurrent() {
  nav.value?.querySelector('.is-active')?.scrollIntoView?.({ block: 'nearest' })
}
function current(path: string) {
  return route.path === path || route.path.startsWith(path + '/')
}

onMounted(() => {
  narrow?.addEventListener?.('change', fitSidebar)
  revealCurrent()
})
onBeforeUnmount(() => narrow?.removeEventListener?.('change', fitSidebar))
watch(() => route.path, dismiss)
watch([() => route.path, collapsed], revealCurrent, { flush: 'post' })
</script>

<template>
  <div class="workspace-layout" @keydown.esc="dismiss">
    <button v-if="overlay" type="button" class="sidebar-backdrop" aria-label="关闭导航" @click="dismiss" />
    <aside class="app-sidebar" :class="{ collapsed }">
      <div class="sidebar-header">
        <RouterLink class="brand" :to="home" aria-label="返回首页" @click="dismiss">
          <img :src="'/favicon.svg'" alt="" width="28" height="28" />
          <span class="brand-text">文枢</span>
        </RouterLink>

        <button ref="toggle" class="collapse-toggle" type="button" :aria-label="collapsed ? '展开导航' : '收起导航'"
          :aria-expanded="!collapsed" @click="collapsed = !collapsed">
          <svg viewBox="0 0 24 24" :class="{ 'is-flipped': collapsed }" aria-hidden="true">
            <path d="M4 6h16M4 12h10M4 18h16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
          </svg>
        </button>
      </div>

      <nav ref="nav" class="sidebar-nav" :aria-label="navLabel">
        <RouterLink
          v-for="item in items"
          :key="item.path"
          class="nav-item"
          :to="route.path === item.path ? route.fullPath : item.path"
          :class="{ 'is-active': current(item.path) }"
          :aria-current="current(item.path) ? 'page' : undefined"
          @click="dismiss"
          :aria-label="item.label"
          :title="collapsed ? item.label : ''"
        >
          <span class="nav-item-content">
            <el-icon aria-hidden="true" :size="18" class="nav-icon"><component :is="item.icon" /></el-icon>
            <span class="nav-label">{{ item.label }}</span>
            <span v-if="item.badge && item.badge() > 0" class="nav-badge">{{ item.badge() }}</span>
          </span>
        </RouterLink>
      </nav>
      <slot v-if="!collapsed" name="footer" />
    </aside>
    <section class="workspace-shell" :inert="overlay">
      <header class="app-header">
        <slot name="context" />
        <div class="action-area"><slot name="account" /></div>
      </header>
      <slot name="overlay" />
      <main class="app-main" :class="{ 'is-flush': flush }" aria-label="主内容区">
        <slot />
      </main>
    </section>
  </div>
</template>

<style scoped src="../../views/workspace.css"></style>
<style scoped src="../../views/navigation.css"></style>
