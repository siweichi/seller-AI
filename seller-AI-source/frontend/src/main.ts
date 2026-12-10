/**
 * 应用入口：当前只使用 Vue Router，不再全量注册 Element Plus。
 */
import { createApp } from 'vue'
import App from './App.vue'
import router from './router'

createApp(App).use(router).mount('#app')
