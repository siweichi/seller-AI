/**
 * 单页路由：当前平台只保留 Listing 文案助手。
 */
import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/listing' },
    { path: '/listing', name: 'listing', component: () => import('../views/ListingView.vue') }
  ]
})

export default router
