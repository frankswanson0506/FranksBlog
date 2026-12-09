<script setup>
import { ref, onMounted } from 'vue'
import { getData, http, unwrap } from '../api/http.js'

const groups = ref([])
const loading = ref(false)
const error = ref('')
const showForm = ref(false)
const editingId = ref(null)
const submitting = ref(false)
const formError = ref('')

const blank = () => ({ year: new Date().getFullYear(), title: '', category: '', description: '' })
const form = ref(blank())

async function load() {
  loading.value = true
  error.value = ''
  try {
    groups.value = await getData('/experiences')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openAdd() {
  editingId.value = null
  form.value = blank()
  formError.value = ''
  showForm.value = true
}

function openEdit(item) {
  editingId.value = item.id
  form.value = {
    year: item.year,
    title: item.title,
    category: item.category,
    description: item.description
  }
  formError.value = ''
  showForm.value = true
}

function closeForm() {
  showForm.value = false
  editingId.value = null
  formError.value = ''
}

async function submit() {
  if (!form.value.title.trim() || !form.value.category.trim() || !form.value.description.trim()) {
    formError.value = 'Year / Title / Category / Description 都不能为空'
    return
  }
  submitting.value = true
  formError.value = ''
  try {
    const payload = {
      year: Number(form.value.year),
      title: form.value.title.trim(),
      category: form.value.category.trim(),
      description: form.value.description.trim()
    }
    if (editingId.value) {
      await http.put(`/experiences/${editingId.value}`, payload)
    } else {
      await http.post('/experiences', payload)
    }
    closeForm()
    await load()
  } catch (e) {
    formError.value = e.response?.data?.message || e.message
  } finally {
    submitting.value = false
  }
}

async function remove(item) {
  if (!confirm(`确定删除“${item.title}”吗？此操作不可撤销。`)) return
  try {
    await http.delete(`/experiences/${item.id}`)
    await load()
  } catch (e) {
    error.value = e.response?.data?.message || e.message
  }
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>岁月足迹</h1>
        <p class="subtitle">My Journey Through the Years · 按年份回溯我的成长轨迹</p>
      </div>
      <button class="primary" @click="openAdd">+ 添加经历</button>
    </header>

    <section v-if="showForm" class="form-card">
      <h2>{{ editingId ? '编辑经历' : '添加经历' }}</h2>
      <div class="form-grid">
        <label>年份
          <input v-model.number="form.year" type="number" min="1900" max="2100" />
        </label>
        <label>类别
          <input v-model="form.category" placeholder="项目 / 学习 / 竞赛 / 活动..." />
        </label>
        <label class="full">标题
          <input v-model="form.title" placeholder="这段经历叫什么？" />
        </label>
        <label class="full">描述
          <textarea v-model="form.description" rows="3" placeholder="做了什么、学到了什么？"></textarea>
        </label>
      </div>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="form-actions">
        <button class="primary" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中...' : (editingId ? '保存修改' : '添加') }}
        </button>
        <button class="ghost" @click="closeForm">取消</button>
      </div>
    </section>

    <p v-if="loading" class="hint">加载中...</p>
    <p v-else-if="error" class="err">{{ error }}</p>

    <div v-else-if="groups.length" class="timeline">
      <section v-for="group in groups" :key="group.year" class="year-block">
        <div class="year-label">{{ group.year }}</div>
        <div class="year-line">
          <span class="dot"></span>
          <div class="cards">
            <article v-for="item in group.items" :key="item.id" class="card">
              <div class="card-top">
                <span class="badge">{{ item.category }}</span>
                <div class="card-actions">
                  <button @click="openEdit(item)">编辑</button>
                  <button class="danger" @click="remove(item)">删除</button>
                </div>
              </div>
              <h3>{{ item.title }}</h3>
              <p>{{ item.description }}</p>
            </article>
          </div>
        </div>
      </section>
    </div>
    <p v-else class="hint">还没有经历，点“添加经历”记录第一段故事吧。</p>
  </div>
</template>

<style scoped>
.page { max-width: 820px; margin: 0 auto; text-align: left; }
.page-head { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 24px; flex-wrap: wrap; }
.page-head button { white-space: nowrap; }
h1 { margin: 0; font-size: 28px; }
.subtitle { margin: 6px 0 0; color: #6b7280; font-size: 14px; }
button { padding: 8px 16px; border-radius: 8px; border: 1px solid #d1d5db; background: #fff; cursor: pointer; font-size: 14px; }
button.primary { background: #2563eb; border-color: #2563eb; color: #fff; }
button.primary:hover { background: #1d4ed8; }
button.ghost { color: #4b5563; }
button.danger { color: #dc2626; }
button:disabled { opacity: .6; cursor: not-allowed; }
.hint { color: #6b7280; }
.err { color: #c0392b; }

.form-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 12px; padding: 18px 20px; margin-bottom: 24px; }
.form-card h2 { margin: 0 0 14px; font-size: 18px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.form-grid .full { grid-column: 1 / -1; }
label { display: flex; flex-direction: column; gap: 6px; font-size: 13px; color: #4b5563; }
input, textarea { padding: 8px 10px; border: 1px solid #d1d5db; border-radius: 8px; font: inherit; }
.form-actions { display: flex; gap: 10px; margin-top: 14px; }

.timeline { position: relative; }
.year-block { position: relative; display: grid; grid-template-columns: 86px 1fr; gap: 12px; margin-bottom: 28px; }
.year-label { font-size: 30px; font-weight: 800; color: #d1d5db; line-height: 1; padding-top: 4px; letter-spacing: -1px; }
.year-line { position: relative; border-left: 2px solid #e5e7eb; padding-left: 26px; }
.dot { position: absolute; left: -7px; top: 6px; width: 12px; height: 12px; border-radius: 50%; background: #10b981; box-shadow: 0 0 0 3px #d1fae5; }
.cards { display: flex; flex-direction: column; gap: 12px; }
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 12px; padding: 14px 16px; box-shadow: 0 1px 3px rgba(0,0,0,.05); }
.card-top { display: flex; justify-content: space-between; align-items: center; gap: 10px; }
.badge { display: inline-block; font-size: 12px; padding: 3px 10px; border-radius: 999px; background: #ecfdf5; color: #047857; }
.card-actions { display: flex; gap: 6px; }
.card-actions button { padding: 4px 10px; font-size: 12px; }
.card h3 { margin: 10px 0 6px; font-size: 16px; }
.card p { margin: 0; color: #4b5563; line-height: 1.6; white-space: pre-wrap; font-size: 14px; }
</style>
