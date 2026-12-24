<template>
  <span class="stats">
    <span v-if="life != null"><b aria-hidden="true">♥</b> 生命值 {{ life }}</span>
    <span v-if="coins != null"><b aria-hidden="true">●</b> 金币 {{ coins }}</span>
  </span>
</template>
<script setup>
defineProps({life:Number,coins:Number})
</script>
<style scoped>
.stats {display:flex;gap:1em;white-space:nowrap;font-variant-numeric:tabular-nums;font-weight:600}
b {color:#d35e71}
span + span b {color:#e29c22}
</style>
