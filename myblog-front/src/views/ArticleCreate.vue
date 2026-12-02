<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { http, unwrap } from '../api/http.js'

const router = useRouter()
const title = ref('')
const content = ref('')
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  loading.value = true
  try {
    const { data: body } = await http.post('/articles', {
      title: title.value,
      content: content.value,
    })
    const data = unwrap(body)          // 先读 code，再弹成功
    router.push(`/detail/${data.id}`)  // 或 router.push('/') 后重新拉列表
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <h2>写新文章</h2>
  <form @submit.prevent="submit">
    <input v-model="title" placeholder="标题" style="width:100%;padding:8px" />
    <textarea v-model="content" rows="8" placeholder="正文" style="width:100%;padding:8px" />
    <p v-if="loading">提交中…</p>
    <p v-if="error" class="err">{{ error }}</p>
    <button :disabled="loading">发布</button>
  </form>
</template>

<style scoped>
.err { color: #c0392b; }
button { margin-top: 12px; padding: 8px 18px; }
</style>