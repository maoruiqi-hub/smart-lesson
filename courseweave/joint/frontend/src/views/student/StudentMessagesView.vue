<script setup lang="ts">
import PrivateMessages from '../../components/shared/PrivateMessages.vue'
import { deleteConversation } from '../../api/messages'
import { getStudentContacts } from '../../api/student'
import { studentScope } from '../../stores/studentClass'

async function fetchContacts() {
  const { data } = await getStudentContacts(studentScope.classId)
  return (data || []).map(({ id, name, className }) => ({ id, name, detail: className }))
}
</script>

<template>
  <PrivateMessages title="学生私信" :fetch-contacts="fetchContacts" :remove-conversation="deleteConversation" />
</template>
