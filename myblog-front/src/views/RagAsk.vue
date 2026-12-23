<script setup>
import { ref, onMounted } from 'vue'
import { http, unwrap } from '../api/http.js'

const question = ref('')
const topK = ref(3)
const answer = ref('')
const sources = ref([])
const status = ref('idle')      // idle / loading / ok / empty_index / no_hit / error
const note = ref('')
const indexed = ref(0)
const indexing = ref(false)

async function loadStats() {
  try {
    const { data: body } = await http.get('/ai/rag/stats')
    indexed.value = unwrap(body).chunksStored
  } catch { /* ignore */ }
}

onMounted(loadStats)

async function reindex() {
  indexing.value = true
  note.value = ''
  try {
    const { data: body } = await http.post('/ai/rag/index', { scope: 'all' })
    const d = unwrap(body)
    indexed.value = d.chunksStored
    note.value = `已索引 ${d.indexedArticles} 篇文章，共 ${d.chunksStored} 个文本块（含元数据）`
  } catch (e) {
    note.value = '索引失败：' + (e.response?.data?.message || e.message)
  } finally {
    indexing.value = false
  }
}

async function ask() {
  if (!question.value.trim()) return
  answer.value = ''
  sources.value = []
  status.value = 'loading'
  note.value = ''
  try {
    const { data: body } = await http.post('/ai/rag/ask', {
      question: question.value,
      topK: Number(topK.value)
    })
    const d = unwrap(body)
    answer.value = d.answer
    sources.value = d.sources || []
    if (d.status === 'empty_index') {
      status.value = 'empty_index'
      note.value = '知识库为空 —— 请先点「索引文章」'
    } else if (d.status === 'no_hit' || sources.value.length === 0) {
      status.value = 'no_hit'
      note.value = '语料内没有相关内容 —— 不编造答案与来源（诚实边界）'
    } else {
      status.value = 'ok'
    }
  } catch (e) {
    status.value = 'error'
    note.value = e.response?.data?.message || e.message
  }
}
</script>

<template>
  <div class="rag-page">
    <h2>问我 · 个人知识（RAG）</h2>
    <p class="sub">从你自己的文章里检索摘录 → 据此作答 → 列出来源；没有依据就诚实说不知道。</p>

    <section class="rag-card">
      <div class="rag-head">
        <span class="badge">索引状态：{{ indexed }} 个文本块</span>
        <button class="index-btn" :disabled="indexing" @click="reindex">
          {{ indexing ? '索引中…' : '索引文章' }}
        </button>
      </div>
      <p v-if="note" class="note">{{ note }}</p>
    </section>

    <section class="rag-card">
      <label class="q-label">你的问题</label>
      <textarea v-model="question" rows="2" placeholder="例如：我给 MyBlog 起的实验代号是什么？"></textarea>
      <div class="q-actions">
        <label class="topk">检索宽度 topK
          <select v-model="topK">
            <option :value="1">1</option>
            <option :value="3">3（默认）</option>
            <option :value="5">5</option>
          </select>
        </label>
        <button class="ask-btn" :disabled="status === 'loading' || !question.trim()" @click="ask">
          {{ status === 'loading' ? '检索并生成中…' : '提问' }}
        </button>
      </div>
    </section>

    <section v-if="status !== 'idle'" class="rag-card result">
      <div class="ans-head">
        <h3>回答</h3>
        <span v-if="status === 'ok'" class="tag ok">有来源依据</span>
        <span v-else-if="status === 'no_hit'" class="tag warn">诚实边界 · 无依据</span>
        <span v-else-if="status === 'empty_index'" class="tag warn">请先索引</span>
        <span v-else class="tag warn">出错</span>
      </div>
      <p class="answer">{{ answer }}</p>

      <div v-if="sources.length" class="sources">
        <h3>来源（可对照原文核验）</h3>
        <div v-for="(s, i) in sources" :key="s.articleId + '-' + i" class="source-card">
          <div class="source-title">#{{ s.articleId }} · {{ s.title }}</div>
          <p class="source-excerpt">{{ s.excerpt }}</p>
        </div>
      </div>
      <p v-else class="no-sources">（无来源卡片 —— 未编造任何引用）</p>
    </section>
  </div>
</template>

<style scoped>
.rag-page { text-align: left; }
.sub { color: #6b7280; font-size: 13px; margin: 4px 0 16px; }
.rag-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 12px;
            padding: 14px 18px; margin-bottom: 14px; text-align: left; }
.rag-head { display: flex; justify-content: space-between; align-items: center; }
.badge { font-size: 12px; padding: 4px 10px; border-radius: 999px; background: #e0f2fe; color: #075985; }
button { cursor: pointer; padding: 6px 14px; border-radius: 6px; border: 1px solid #d1d5db; background: #fff; }
button:disabled { opacity: .6; cursor: not-allowed; }
.index-btn { border-color: #93c5fd; color: #1d4ed8; }
.ask-btn { background: #2563eb; color: #fff; border-color: #2563eb; }
.note { margin: 10px 0 0; font-size: 13px; color: #1d4ed8; }
.q-label, .topk { font-size: 13px; color: #4b5563; display: block; margin-bottom: 6px; }
textarea { width: 100%; box-sizing: border-box; padding: 10px; border: 1px solid #d1d5db;
           border-radius: 8px; font: inherit; resize: vertical; }
.q-actions { display: flex; justify-content: space-between; align-items: center; margin-top: 10px; }
.topk select { margin-left: 6px; padding: 4px 6px; border: 1px solid #d1d5db; border-radius: 6px; }
.ans-head { display: flex; align-items: center; gap: 10px; }
h3 { margin: 0; font-size: 15px; color: #374151; }
.tag { font-size: 12px; padding: 3px 10px; border-radius: 999px; }
.tag.ok { background: #dcfce7; color: #15803d; }
.tag.warn { background: #fef3c7; color: #92400e; }
.answer { margin: 10px 0 0; line-height: 1.8; color: #1f2937; white-space: pre-wrap; }
.sources { margin-top: 16px; }
.sources h3 { margin-bottom: 8px; }
.source-card { background: #f9fafb; border-left: 3px solid #2563eb; border-radius: 6px;
               padding: 8px 12px; margin-bottom: 8px; }
.source-title { font-size: 13px; font-weight: 600; color: #1d4ed8; }
.source-excerpt { margin: 4px 0 0; font-size: 13px; color: #4b5563; line-height: 1.6; white-space: pre-wrap; }
.no-sources { font-size: 13px; color: #92400e; margin: 12px 0 0; }
</style>
