<script setup lang="ts">
import { authState } from '../../stores/authStorage'
import { teaching, selectScope } from '../../stores/teaching'

function showAll() {
  if (authState.user) selectScope(authState.user.id, '', null)
}
</script>

<template>
  <p v-if="teaching.classId || teaching.semester" class="scope-note">
    图谱统计涵盖全部授权教学班。当前列表仅显示所选学期或班级。
    <el-button type="primary" link @click="showAll">切换到全部学期与班级</el-button>
  </p>
</template>

<style scoped>
.scope-note { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin: 0 0 16px; font-size: 14px; color: #465e62; }
</style>
