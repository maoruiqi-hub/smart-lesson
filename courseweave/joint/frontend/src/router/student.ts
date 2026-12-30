import type { RouteRecordRaw } from 'vue-router'

const studentRoutes: RouteRecordRaw[] = [
  {
    path: '/student',
    component: () => import('../views/student/StudentLayout.vue'),
    redirect: '/student/home',
    children: [
      {
        path: 'home',
        name: 'student-home',
        component: () => import('../views/student/StudentHomeView.vue'),
      },
      {
        path: 'courses',
        name: 'student-courses',
        component: () => import('../views/student/StudentCoursesView.vue'),
      },
      {
        path: 'courses/:id',
        name: 'student-course-detail',
        component: () => import('../views/student/StudentCourseDetailView.vue'),
      },
      {
        path: 'courses/:courseId/lessons/:lessonId',
        name: 'student-course-lesson',
        component: () => import('../views/student/StudentCourseDetailView.vue'),
      },
      {
        path: 'tasks',
        name: 'student-tasks',
        component: () => import('../views/student/StudentTasksView.vue'),
      },
      {
        path: 'tasks/:id',
        name: 'student-task-detail',
        component: () => import('../views/student/StudentTaskDetailView.vue'),
      },
      {
        path: 'tasks/:id/quiz',
        name: 'student-task-quiz',
        component: () => import('../views/student/StudentQuizView.vue'),
      },
      {
        path: 'resources',
        name: 'student-resources',
        component: () => import('../views/student/StudentResourcesView.vue'),
      },
      {
        path: 'grades',
        name: 'student-grades',
        component: () => import('../views/student/StudentGradesView.vue'),
      },
      {
        path: 'reports',
        name: 'student-reports',
        component: () => import('../views/student/StudentReportsView.vue'),
      },
      {
        path: 'qa',
        name: 'student-qa',
        component: () => import('../views/student/StudentQaView.vue'),
      },
      {
        path: 'qa/meetings/:id',
        name: 'student-qa-meeting',
        component: () => import('../views/student/StudentQaMeetingView.vue'),
      },
      {
        path: 'ai-assistant',
        name: 'student-ai-assistant',
        component: () => import('../views/student/StudentAiAssistantView.vue'),
      },
      {
        path: 'messages',
        name: 'student-messages',
        component: () => import('../views/student/StudentMessagesView.vue'),
      },
      {
        path: 'settings',
        name: 'student-settings',
        component: () => import('../views/student/StudentSettingsView.vue'),
      },
    ],
  },
]

export default studentRoutes

