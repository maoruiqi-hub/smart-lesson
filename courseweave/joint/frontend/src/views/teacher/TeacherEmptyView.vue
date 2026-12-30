<template>
  <div class="teacher-empty-page" aria-label="空白内容区"></div>
</template>

<style scoped>
.teacher-empty-page {
  width: 100%;
  height: 100%;
  background: #f5f7f8;
}
/* KPI and todo content cleanup. */
.kpi-card {
  align-items: center;
}

.kpi-content {
  display: flex;
  min-height: 58px;
  flex-direction: column;
  justify-content: center;
  gap: 9px;
}

.kpi-label {
  line-height: 1.2;
}

.kpi-value {
  display: flex;
  align-items: baseline;
  gap: 4px;
  line-height: 1;
}

.kpi-value strong {
  margin-right: 0;
}

.todo-item strong {
  color: #111827;
}
</style>