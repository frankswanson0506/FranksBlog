<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getData, http, unwrap } from '../api/http.js'

const route = useRoute()
const router = useRouter()
const article = ref(null)
const error = ref('')

// ---------- Week12 非流式路径（保留为对照组 / 回退）----------
const summary = ref('')
const summarizing = ref(false)
const summaryError = ref('')

// ---------- Week13 流式路径 ----------
const summaryLength = ref('normal')
const summaryStyle = ref('plain')
const streamText = ref('')            // 累积文本：靠 += 一点点长大
const streamState = ref('idle')       // idle → streaming → done / error / stopped
const streamNote = ref('')            // 错误/停止原因（诚实标注）
const elapsed = ref(0)
let es = null                         // EventSource 实例，停止时可 close
let startedAt = 0

const isStreaming = () => streamState.value === 'streaming'

onMounted(async () => {
  try {
    article.value = await getData(`/articles/${route.params.id}`)
  } catch (e) {
    error.value = e.message
  }
})

onUnmounted(() => { if (es) es.close() })

function goBack() {
  router.push('/')
}

async function askSummary() {
  summary.value = ''
  summaryError.value = ''
  summarizing.value = true
  try {
    const { data: body } = await http.post('/ai/articles/summarize', {
      articleId: Number(route.params.id),
      length: summaryLength.value,
      style: summaryStyle.value
    })
    summary.value = unwrap(body).summary
  } catch (e) {
    summaryError.value = e.response?.data?.message || e.message
  } finally {
    summarizing.value = false
  }
}

function askStream() {
  if (es) { es.close(); es = null }
  streamText.value = ''
  streamNote.value = ''
  elapsed.value = 0
  streamState.value = 'streaming'
  startedAt = Date.now()

  const id = Number(route.params.id)
  const url = `http://localhost:8080/ai/articles/summarize/stream?articleId=${id}&length=${summaryLength.value}&style=${summaryStyle.value}`
  es = new EventSource(url)

  es.onmessage = (e) => {
    let msg
    try { msg = JSON.parse(e.data) } catch { return }
    if (msg.done) {
      streamState.value = 'done'
      elapsed.value = ((Date.now() - startedAt) / 1000).toFixed(1)
      es.close(); es = null
      return
    }
    if (msg.error) {
      // 诚实失败：保留已收到的部分文本，只标注它未完成
      streamNote.value = `流失败（code ${msg.code || '?'}）：${msg.error} —— 以上仅为已收到的部分`
      streamState.value = 'error'
      elapsed.value = ((Date.now() - startedAt) / 1000).toFixed(1)
      es.close(); es = null
      return
    }
    if (msg.text) {
      // 本周的核心运算符：+= 追加，让面板一点点长大；赋值就是 dump
      streamText.value += msg.text
    }
  }

  es.onerror = () => {
    if (es && streamState.value === 'streaming') {
      streamNote.value = '连接中断 —— 以上为已收到的部分，文本未完成，请勿当作完整答案'
      streamState.value = 'error'
      elapsed.value = ((Date.now() - startedAt) / 1000).toFixed(1)
      es.close(); es = null
    }
  }
}

// Level 3 — Stop / cancel generation：用户有权打断，保留并标注已收到的部分
function stopStream() {
  if (es) { es.close(); es = null }
  streamNote.value = '你已停止生成 —— 以上为已收到的部分，文本未完成，请勿当作完整答案'
  streamState.value = 'stopped'
  elapsed.value = ((Date.now() - startedAt) / 1000).toFixed(1)
}

const stateLabel = () => ({
  idle: '待命', streaming: '接收中…', done: '已完成',
  error: '中断', stopped: '已停止'
}[streamState.value] || streamState.value)
</script>

<template>
  <p v-if="error" class="err">{{ error }}</p>
  <div v-else-if="article">
    <h2>{{ article.title }}</h2>
    <p>{{ article.content }}</p>

    <!-- ============ Week12 非流式路径 ============ -->
    <section class="ai-panel">
      <div class="ai-head">
        <h3>AI 摘要（一次性 · Week12）</h3>
        <div class="ai-controls">
          <label>长度
            <select v-model="summaryLength" :disabled="summarizing || isStreaming()">
              <option value="short">极简</option>
              <option value="normal">几句</option>
              <option value="detailed">详细</option>
            </select>
          </label>
          <label>风格
            <select v-model="summaryStyle" :disabled="summarizing || isStreaming()">
              <option value="plain">平实</option>
              <option value="friendly">亲切</option>
              <option value="academic">严谨</option>
            </select>
          </label>
          <button :disabled="summarizing || isStreaming()" @click="askSummary">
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

    <!-- ============ Week13 流式路径 ============ -->
    <section class="ai-panel ai-stream">
      <div class="ai-head">
        <h3>AI 实时摘要（流式 · SSE）</h3>
        <span class="stream-state" :class="streamState">{{ stateLabel() }}</span>
      </div>
      <div class="ai-controls">
        <button v-if="streamState !== 'streaming'" @click="askStream">生成实时摘要</button>
        <button v-else class="stop-btn" @click="stopStream">停止生成</button>
        <span v-if="streamState === 'done'" class="elapsed">用时 {{ elapsed }}s</span>
      </div>

      <div v-if="streamState === 'idle'" class="ai-loading">尚未开始 —— 点“生成实时摘要”看文字逐字到达</div>
      <div v-else class="stream-box">
        <span v-if="streamState === 'streaming'" class="ai-tag live">● 正在逐字到达……（未完成草稿）</span>
        <span v-else-if="streamState === 'done'" class="ai-tag">建议 —— 请对照原文核验后再采用</span>
        <span v-else class="ai-tag warn">⚠ 未完成的片段</span>
        <p class="stream-text">{{ streamText }}<span v-if="isStreaming()" class="cursor">▍</span></p>
        <p v-if="streamNote" class="msg-error">{{ streamNote }}</p>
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
            border-radius: 12px; padding: 14px 18px; text-align: left; }
.ai-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.ai-head h3 { margin: 0; font-size: 15px; color: #374151; }
.ai-controls { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.ai-controls label { font-size: 13px; color: #4b5563; }
.ai-controls select { margin-left: 4px; padding: 4px 6px; border: 1px solid #d1d5db; border-radius: 6px; }
.ai-controls button { margin-top: 0; }
.msg-error, .msg-error { color: #c0392b; font-size: 14px; margin: 10px 0 0; }
.ai-loading { color: #6b7280; font-size: 14px; margin: 10px 0 0; }
.ai-suggestion { margin-top: 10px; }
.ai-tag { display: inline-block; font-size: 12px; padding: 3px 10px; border-radius: 999px;
          background: #fef3c7; color: #92400e; }
.ai-text { margin: 8px 0 0; line-height: 1.7; white-space: pre-wrap; color: #374151; }

/* 流式面板 */
.ai-stream { border-color: #93c5fd; background: #f8fbff; }
.stop-btn { background: #fee2e2; color: #b91c1c; border: 1px solid #fca5a5; border-radius: 6px; }
.elapsed { font-size: 12px; color: #6b7280; }
.stream-state { font-size: 12px; padding: 3px 10px; border-radius: 999px; background: #e5e7eb; color: #4b5563; white-space: nowrap; }
.stream-state.streaming { background: #dbeafe; color: #1d4ed8; }
.stream-state.done { background: #dcfce7; color: #15803d; }
.stream-state.error { background: #fee2e2; color: #b91c1c; }
.stream-state.stopped { background: #fef3c7; color: #92400e; }
.stream-box { margin-top: 12px; }
.ai-tag.live { background: #dbeafe; color: #1d4ed8; }
.ai-tag.warn { background: #fee2e2; color: #b91c1c; }
.stream-text { margin: 8px 0 0; line-height: 1.8; white-space: pre-wrap; color: #1f2937; min-height: 1.8em; }
.cursor { display: inline-block; color: #2563eb; animation: blink 1s step-end infinite; }
@keyframes blink { 50% { opacity: 0; } }
</style>
