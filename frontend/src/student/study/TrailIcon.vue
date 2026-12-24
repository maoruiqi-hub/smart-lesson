<template>
  <svg
    aria-hidden="true"
    class="trail-icon"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.75"
    stroke-linecap="round"
    stroke-linejoin="round"
  >
    <path :d="paths[name] || paths.book" />
  </svg>
</template>
<script setup>
defineProps({ name: String })
const paths = {
  compass: 'M12 1v3m0 16v3M1 12h3m16 0h3M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM16 8l-2.5 5.5L8 16l2.5-5.5Z',
  map: 'M2 6l7-3 6 3 7-3v15l-7 3-6-3-7 3ZM9 3v15m6-12v15',
  task: 'M8 5H5v16h14V5h-3m-7-3h6v5H9zM8 13l3 3 5-6',
  box: 'M3 7l9-4 9 4v10l-9 4-9-4zm0 0 9 4 9-4m-9 4v10M7 5l9 4v4',
  home: 'M2 12 12 3l10 9m-17-2v11h5v-6h4v6h5V10',
  book: 'M12 6Q8 3 2 5v14q6-2 10 1 4-3 10-1V5q-6-2-10 1v14',
  pen: 'M16 4l4 4M4 16 18 2l4 4L8 20l-5 1zM13 21h8',
  sword: 'M3 3l5 1 11 12-3 3L4 8Zm10 17 7-7m-2 5 4 4M14 8l3-4 4-1-1 5-4 3M4 13l7 7m-5-2-4 4',
  shield: 'M12 2c3 3 6 3 9 4 0 8-3 13-9 16C6 19 3 14 3 6c3-1 6-1 9-4Zm-4 10 3 3 5-6',
  tower: 'M4 21h16M6 21l1-11-2-2V3h3v3h3V3h2v3h3V3h3v5l-2 2 1 11M7 10h10m-7 11v-5a2 2 0 0 1 4 0v5',
  lock: 'M5 10h14v11H5zM8 10V7a4 4 0 0 1 8 0v3m-4 4v3',
  search: 'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0Zm-2 5 6 6',
  play: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM10 8l6 4-6 4Z',
  note: 'M5 3h10l4 4v14H5zm9 0v5h5M9 12h6m-6 4h6',
  flag: 'M5 22V4c5-5 9 4 15 0v10c-6 4-10-5-15 0',
  close: 'M5 5l14 14M5 19 19 5',
  plus: 'M5 12h14M12 5v14',
  minus: 'M5 12h14',
  arrow: 'M4 12h16m-6-6 6 6-6 6',
  back: 'M20 12H4m6 6-6-6 6-6',
  clock: 'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM12 7v5l3 2',
  spark: 'm10 3 2 7 7 2-7 2-2 7-2-7-6-2 6-2Zm9-1v6m-3-3h6',
  check: 'M4 12l5 5 11-11',
  list: 'M3 6h1m4 0h13M3 12h1m4 0h13M3 18h1m4 0h13',
}
</script>
<style scoped>
.trail-icon {
  display: inline-block;
  vertical-align: -0.17em;
  width: 1.24em;
  height: 1.24em;
  flex: none;
}
</style>
