<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getData, http, unwrap } from '../api/http.js'

const route = useRoute()
const router = useRouter()
const article = ref(null)
const error = ref('')

// AI 建议面板：loading / error / suggestion 三态，输出始终标注为"建议"
const summary = ref('')
const summarizing = ref(false)
const summaryError = ref('')
// Level 3：白名单提示词控制（长度/风格）——只重塑 system prompt，不让用户注入自由文本
const summaryLength = ref('normal')
const summaryStyle = ref('plain')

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

async function askSummary() {
  summary.value = ''
  summaryError.value = ''
  summarizing.value = true
  try {
    const { data: body } = await http.post('/ai/articles/summarize', {
      articleId: Number(route.params.id),  // 只送 id，不送正文
      length: summaryLength.value,
      style: summaryStyle.value
    })
    summary.value = unwrap(body).summary
  } catch (e) {
    summaryError.value = e.response?.data?.message || e.message  // 后端说什么就显示什么
  } finally {
    summarizing.value = false
  }
}
</script>

<template>
  <p v-if="error" class="err">{{ error }}</p>
  <div v-else-if="article">
    <h2>{{ article.title }}</h2>
    <p>{{ article.content }}</p>

    <section class="ai-panel">
      <div class="ai-head">
        <h3>AI 摘要</h3>
        <div class="ai-controls">
          <label>长度
            <select v-model="summaryLength" :disabled="summarizing">
              <option value="short">极简</option>
              <option value="normal">几句</option>
              <option value="detailed">详细</option>
            </select>
          </label>
          <label>风格
            <select v-model="summaryStyle" :disabled="summarizing">
              <option value="plain">平实</option>
              <option value="friendly">亲切</option>
              <option value="academic">严谨</option>
            </select>
          </label>
          <button :disabled="summarizing" @click="askSummary">
            {{ summarizing ? 'AI 思考中...' : '生成 AI 摘要' }}
          </button>
        </div>
      </div>
      <p v-if="summaryError" class="msg-error">{{ summaryError }}</p>
      <p v-else-if="summarizing" class="ai-loading">大脑正在读这篇文章...</p>
      <div v-else-if="summary" class="ai-suggestion">
        <span class="ai-tag">建议 —— 请对照原文核验后再采用</span>
        <p class="ai-text">{{ summary }}</p>
      </div>
    </section>

    <div class="actions">
      <button @click="goBack">返回列表</button>
      <button @click="router.push(`/edit/${article.id}`)">编辑</button>
    </div>
  </div>
</template>

<style scoped>
.err { color: #c0392b; }
button { margin-top: 16px; padding: 6px 14px; cursor: pointer; }
.actions { display: flex; gap: 10px; }
.ai-panel { margin-top: 20px; background: #f9fafb; border: 1px dashed #d1d5db;
            border-radius: 12px; padding: 14px 18px; }
.ai-head { display: flex; justify-content: space-between; align-items: center; }
.ai-head h3 { margin: 0; font-size: 15px; color: #374151; }
.ai-controls { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.ai-controls label { font-size: 13px; color: #4b5563; }
.ai-controls select { margin-left: 4px; padding: 4px 6px; border: 1px solid #d1d5db; border-radius: 6px; }
.ai-controls button { margin-top: 0; }
msg-error, .msg-error { color: #c0392b; font-size: 14px; margin: 10px 0 0; }
.ai-loading { color: #6b7280; font-size: 14px; margin: 10px 0 0; }
.ai-suggestion { margin-top: 10px; }
.ai-tag { display: inline-block; font-size: 12px; padding: 3px 10px; border-radius: 999px;
          background: #fef3c7; color: #92400e; }   /* 琥珀 = 草稿/建议，不是定稿 */
.ai-text { margin: 8px 0 0; line-height: 1.7; white-space: pre-wrap; color: #374151; }
</style>
