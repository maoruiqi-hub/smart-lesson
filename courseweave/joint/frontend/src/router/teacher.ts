import type { RouteRecordRaw } from 'vue-router'

const teacherLayout = () => import('../views/teacher/TeacherLayout.vue')
const teacherWorkbench = () => import('../views/teacher/TeacherWorkbenchView.vue')
const teacherCourses = () => import('../views/teacher/TeacherCoursesView.vue')
const teacherCourseCatalog = () => import('../views/teacher/TeacherCourseCatalogView.vue')
const teacherResources = () => import('../views/teacher/TeacherResourcesView.vue')
const teacherStudents = () => import('../views/teacher/TeacherStudentsView.vue')
const teacherClasses = () => import('../views/teacher/TeacherClassesView.vue')
const teacherTasks = () => import('../views/teacher/TeacherTasksView.vue')
const teacherTaskSubmissions = () => import('../views/teacher/TeacherTaskSubmissionsView.vue')
const teacherExams = () => import('../views/teacher/TeacherExamsView.vue')
const teacherPaperCompose = () => import('../views/teacher/TeacherPaperComposeView.vue')
const teacherAutoPaperCompose = () => import('../views/teacher/TeacherAutoPaperComposeView.vue')
const teacherKnowledgeGraph = () => import('../views/teacher/TeacherKnowledgeGraphView.vue')
const teacherGrades = () => import('../views/teacher/TeacherGradesView.vue')
const teacherQa = () => import('../views/teacher/TeacherQaView.vue')
const teacherQaMeeting = () => import('../views/teacher/TeacherQaMeetingView.vue')
const teacherProfile = () => import('../views/teacher/TeacherProfileView.vue')
const teacherMessages = () => import('../views/teacher/TeacherMessagesView.vue')

const teacherRoutes: RouteRecordRaw[] = [
  {
    path: '/teacher/home',
    redirect: '/teacher/workbench',
  },
  {
    path: '/teacher',
    component: teacherLayout,
    redirect: '/teacher/workbench',
    children: [
      {
        path: 'api-keys',
        name:'teacher-api-keys',
        component:()=>import('../views/teacher/TeacherApiKeys.vue'),
      },
      {
        path: 'assistant',
        beforeEnter:to=>to.query.action==='connect'?'/teacher/api-keys':true,
        name:'teacher-preparation',
        component:()=>import('../views/teacher/Preparation.vue'),
        meta:{section:'assistant'},
      },
      {
        path: 'workbench',
        name: 'teacher-workbench',
        component: teacherWorkbench,
        meta: { section: 'workbench' },
      },
      {
        path: 'courses',
        name: 'teacher-courses',
        component: teacherCourses,
        meta: { section: 'courses' },
      },
      {
        path: 'courses/:courseId/classes',
        name: 'teacher-course-classes',
        redirect: { name: 'teacher-classes' },
      },
      {
        path: 'courses/:courseId/catalog',
        name: 'teacher-course-catalog',
        component: teacherCourseCatalog,
        meta: { section: 'courses' },
      },
      {
        path: 'classes',
        name: 'teacher-classes',
        component: teacherClasses,
        meta: { section: 'classes' },
      },
      {
        path: 'students',
        name: 'teacher-students',
        component: teacherStudents,
        meta: { section: 'students' },
      },
      {
        path: 'resources',
        name: 'teacher-resources',
        component: teacherResources,
        meta: { section: 'resources' },
      },
      {
        path: 'tasks',
        name: 'teacher-tasks',
        component: teacherTasks,
        meta: { section: 'tasks' },
      },
      {
        path: 'tasks/:taskId/submissions',
        name: 'teacher-task-submissions',
        component: teacherTaskSubmissions,
        meta: { section: 'tasks' },
      },
      {
        path: 'exams',
        name: 'teacher-exams',
        component: teacherExams,
        meta: { section: 'exams' },
      },
      {
        path: 'exams/compose',
        name: 'teacher-paper-compose',
        component: teacherPaperCompose,
        meta: { section: 'exams' },
      },
      {
        path: 'exams/compose/auto',
        name: 'teacher-auto-paper-compose',
        component: teacherAutoPaperCompose,
        meta: { section: 'exams' },
      },
      {
        path: 'knowledge-graph',
        name: 'teacher-knowledge-graph',
        component: teacherKnowledgeGraph,
        meta: { section: 'knowledge-graph' },
      },
      {
        path: 'video-study',
        name: 'teacher-video-study',
        component: () => import('../views/teacher/VideoStudyView.vue'),
        meta: { section: 'video-study' },
      },
      {
        path: 'grades',
        name: 'teacher-grades',
        component: teacherGrades,
        meta: { section: 'grades' },
      },
      {
        path: 'qa',
        name: 'teacher-qa',
        component: teacherQa,
        meta: { section: 'qa' },
      },
      {
        path: 'qa/meetings/:id',
        name: 'teacher-qa-meeting',
        component: teacherQaMeeting,
        meta: { section: 'qa' },
      },
      {
        path: 'ai-assistant',
        redirect: '/teacher/qa',
      },
      {
        path: 'profile',
        name: 'teacher-profile',
        component: teacherProfile,
        meta: { section: 'profile' },
      },
      {
        path: 'messages',
        name: 'teacher-messages',
        component: teacherMessages,
        meta: { section: 'messages' },
      },
    ],
  },
]

export default teacherRoutes
