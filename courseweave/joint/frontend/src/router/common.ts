import type { RouteRecordRaw } from 'vue-router'

const commonRoutes: RouteRecordRaw[] = [
  { path: '/', redirect: '/login' },
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/auth/LoginView.vue'),
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('../views/auth/RegisterView.vue'),
  },
  {
    path: '/forgot-password',
    name: 'forgot-password',
    component: () => import('../views/auth/ForgotPasswordView.vue'),
  },
]

export const fallbackRoute: RouteRecordRaw = { path: '/:pathMatch(.*)*', redirect: '/login' }

export default commonRoutes
