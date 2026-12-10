/// <reference types="vite/client" />

/**
 * 全局类型声明：让 vue-tsc / TypeScript 认识 .vue 单文件组件。
 *
 * 关键设计：
 * - TS 默认无法解析 `import App from './App.vue'` 这类后缀为 .vue 的模块，
 *   这里声明通配模块 '*.vue'，把每个单文件组件都视为默认导出的 DefineComponent，
 *   vue-tsc 才能据此对项目做完整的类型检查。
 * - 顶部三斜杠引用 vite/client，引入 Vite 提供的类型（import.meta.env、静态资源模块声明等）。
 */
declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}
