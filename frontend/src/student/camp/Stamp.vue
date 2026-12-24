<template>
  <i
    class="ic stamp"
    aria-hidden="true"
    :style="{ '--u': ((id % 4) * 100) / 3 + '%', '--v': (Math.floor(id / 4) * 100) / 3 + '%' }"
  />
</template>
<script setup>
defineProps({ id: Number })
</script>
