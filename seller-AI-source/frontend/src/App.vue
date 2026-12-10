<template>
  <div class="shell">
    <header class="topbar">
      <div class="brand">
        <span class="mark">CB</span>
        <span>CrossBorder AI</span>
      </div>
      <div class="crumb">工作台 / <b>Listing 文案助手</b></div>
      <div class="right">
        <span class="pill"><i></i>Agent 在线</span>
        <span class="avatar">Yue</span>
      </div>
    </header>
    <main class="main"><router-view /></main>
  </div>
</template>

<script setup lang="ts">
// 应用外壳只负责布局，业务都在 ListingView 中。
</script>

<style>
* { box-sizing: border-box; }
html, body, #app { height: 100%; margin: 0; }
body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Microsoft YaHei', sans-serif; background: #f6f7fb; color: #1b2233; }
.shell { min-height: 100%; }
.topbar { height: 58px; background: #fff; border-bottom: 1px solid #e6e8ef; display: flex; align-items: center; padding: 0 26px; gap: 24px; position: sticky; top: 0; z-index: 10; }
.brand { display: flex; align-items: center; gap: 9px; font-weight: 600; }
.mark { width: 28px; height: 28px; border-radius: 8px; background: #5b6cff; color: #fff; display: grid; place-items: center; font-size: 11px; }
.crumb { color: #6b7280; font-size: 13px; }
.crumb b { color: #1b2233; font-weight: 500; }
.right { margin-left: auto; display: flex; align-items: center; gap: 12px; }
.pill { font-size: 11px; border: 1px solid #e6e8ef; border-radius: 999px; padding: 5px 10px; color: #6b7280; display: flex; align-items: center; gap: 6px; }
.pill i { width: 6px; height: 6px; border-radius: 50%; background: #16a34a; }
.avatar { width: 30px; height: 30px; border-radius: 50%; background: #5b6cff; color: #fff; display: grid; place-items: center; font-size: 12px; }
.main { padding: 24px 28px 50px; }
</style>
