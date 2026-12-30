import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const file = resolve('src/views/student/StudentLayout.vue')
const source = readFileSync(file, 'utf8')

const expectations = [
  {
    name: 'notification uses hover dropdown',
    test: /<el-dropdown[\s\S]*trigger="hover"[\s\S]*notification-dropdown-popper/.test(source),
  },
  {
    name: 'notification dropdown has message panel',
    test: /<template #dropdown>[\s\S]*notification-menu-card[\s\S]*notification-list/.test(source),
  },
  {
    name: 'view all opens an in-page dialog instead of a route',
    test: /const allMessagesDialogVisible = ref\(false\)/.test(source)
      && /function goToAllMessages\(\) \{[\s\S]*allMessagesDialogVisible\.value = true[\s\S]*\}/.test(source)
      && !/router\.push\(['"]\/student\/messages['"]\)/.test(source),
  },
  {
    name: 'all messages dialog renders the complete notification list',
    test: /class="all-messages-dialog"/.test(source)
      && /class="all-messages-list"/.test(source)
      && /v-for="message in notifications"/.test(source),
  },
]

const failures = expectations.filter((expectation) => !expectation.test)

if (failures.length > 0) {
  console.error(`Student notification dropdown check failed:`)
  for (const failure of failures) {
    console.error(`- ${failure.name}`)
  }
  process.exit(1)
}

console.log('Student notification dropdown check passed.')
