<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { http, unwrap } from '../api/http.js'

const route = useRoute()
const router = useRouter()
const article = ref(null)
const loading = ref(false)
const error = ref('')

onMounted(async () => {
  const { data: body } = await http.get(`/articles/${route.params.id}`)
  article.value = unwrap(body)
})

async function save() {
  error.value = ''
  loading.value = true
  try {
    const { data: body } = await http.put(`/articles/${route.params.id}`, {
      title: article.value.title,
      content: article.value.content,
    })
    unwrap(body)
    router.push(`/detail/${article.value.id}`)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <h2>编辑文章</h2>
  <div v-if="article">
    <input v-model="article.title" style="width:100%;padding:8px" />
    <textarea v-model="article.content" rows="8" style="width:100%;padding:8px" />
    <p v-if="loading">保存中…</p>
    <p v-if="error" class="err">{{ error }}</p>
    <button @click="save" :disabled="loading">保存修改</button>
  </div>
</template>

<style scoped>
.err { color: #c0392b; }
button { margin-top: 12px; padding: 8px 18px; }
</style>