<template>
  <header>
    <slot name="leading">
    <div class="row">
      <button class="user" @click="$emit('show', 'bag')">
        <span class="avatar" /><span
          ><b>{{ user.name || user.username }}</b
          ><small>角色 · 备战</small></span
        >
      </button>
      <button class="course" @click="router.push({ name: 'CourseList' })">
        <Stamp :id="3" />{{ courseName }} ﹀
      </button>
    </div>
    </slot>
    <div class="row stats">
      <span v-if="!game" class="start-info">尚未开局</span><span v-if="game" aria-label="本局生命"
        ><i class="heart"><Stamp :id="8" /></i>{{ game?.hp ?? '—' }} / 100</span
      ><span v-if="game" aria-label="本局金币"><Stamp :id="9" />{{ game?.gold ?? '—' }}</span>
      <slot />
      <button class="gold" aria-label="背包" @click="$emit('show', 'bag')"><Stamp :id="6" /></button>
      <button class="gold" aria-label="玩法手册" @click="$emit('show', 'help')">
        <i class="ic textIcon help">?</i>
      </button>
    </div>
  </header>
</template>
<script setup>
import { useRouter } from 'vue-router'
import { getCurrentUser } from '../../utils/authContext'
import Stamp from './Stamp.vue'
defineProps({ game: Object, courseName: String })
defineEmits(['show'])
const user = getCurrentUser(),
  router = useRouter()
</script>
