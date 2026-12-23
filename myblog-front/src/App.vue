<template>
  <header class="shell-nav">
    <router-link to="/">文章列表</router-link>
    <router-link to="/experience">岁月足迹</router-link>
    <router-link to="/ask">问我（RAG）</router-link>
    <router-link to="/create" class="create-btn">写新文章</router-link>
  </header>
  <main>
    <router-view />
  </main>
</template>

<style>
.shell-nav {
  display: flex;
  gap: 18px;
  padding: 14px;
  border-bottom: 1px solid #eee;
  align-items: center;
}
.shell-nav a {
  color: #333;
  text-decoration: none;
}
.shell-nav a.router-link-active {
  color: #2563eb;
  font-weight: 600;
}
main {
  max-width: 720px;
  margin: 24px auto;
  padding: 0 16px;
}
/* 写新文章按钮样式 */
.create-btn {
  padding: 6px 12px;
  border-radius: 6px;
  background: #ffffff;
  border: none;
}
.create-btn:hover {
  background-color: #eaeaea;
  color: #000000;
}
</style>