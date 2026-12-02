<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getData } from '../api/http.js'

const route = useRoute()
const router = useRouter()
const article = ref(null)
const error = ref('')

onMounted(async () => {
  try {
    article.value = await getData(`/articles/${route.params.id}`)
  } catch (e) {
    error.value = e.message
  }
})

function goBack() {
  router.push('/')
}
</script>

<template>
  <p v-if="error" class="err">{{ error }}</p>
  <div v-else-if="article">
    <h2>{{ article.title }}</h2>
    <p>{{ article.content }}</p>
    <button @click="goBack">返回列表</button>
    <button @click="router.push(`/edit/${article.id}`)">编辑</button>
  </div>
</template>

<style scoped>
.err { color: #c0392b; }
button { margin-top: 16px; padding: 6px 14px; cursor: pointer; }
</style>