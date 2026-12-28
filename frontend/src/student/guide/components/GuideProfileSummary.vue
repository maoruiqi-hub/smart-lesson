<template>
  <section class="profile-summary" data-testid="profile-summary">
    <h3>近 7 天学习记录</h3>
    <StudyWeek :student-no="String(studentNo)" :course-code="String(courseCode)" />
  </section>
</template>
<script setup>
import StudyWeek from './StudyWeek.vue'
defineProps({ studentNo: [String, Number], courseCode: [String, Number] })
</script>
