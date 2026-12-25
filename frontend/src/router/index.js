import { createRouter, createWebHistory } from 'vue-router'
import Layout from '../layout/Layout.vue'

const routes = [
  { path: '/login', component: () => import('../views/Login.vue') },
  {
    path: '/', component: Layout, redirect: '/dashboard',
    children: [
      { path: 'dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '工作台' } },
      { path: 'import', component: () => import('../views/DataImport.vue'), meta: { title: '数据导入' } },
      { path: 'ai-query', component: () => import('../views/AiQuery.vue'), meta: { title: 'AI 智能问数' } },
      { path: 'anomalies', component: () => import('../views/AnomalyList.vue'), meta: { title: '异常台账' } },
      { path: 'reports', component: () => import('../views/ReportCenter.vue'), meta: { title: '报表中心' } },
      { path: 'settings', component: () => import('../views/SystemSettings.vue'), meta: { title: '系统设置' } }
    ]
  }
]

const router = createRouter({ history: createWebHistory(), routes })
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('zr_token')
  if (to.path !== '/login' && !token) next('/login')
  else if (to.path === '/login' && token) next('/dashboard')
  else next()
})
export default router
