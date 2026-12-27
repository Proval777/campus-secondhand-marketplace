<script setup>
import { computed, ref } from 'vue'
import { ArrowLeft, ArrowRight, Headphones, Inbox, LogOut, RefreshCw, ShieldCheck } from 'lucide-vue-next'
import { request } from './api'

const filters = [
  { id: 'OPEN', label: '待处理' },
  { id: 'IN_PROGRESS', label: '处理中' },
  { id: 'RESOLVED', label: '已结单' },
  { id: 'ALL', label: '全部' },
]
const statusLabel = status => filters.find(filter => filter.id === status)?.label || status
const role = type => ({ TICKET_USER: '提交人', STAFF_REPLY: '人工回复', STAFF_EVENT: '工单状态' })[type]
const time = value => value ? value.replace('T', ' ').slice(0, 16) : ''
const username = ref('support')
const password = ref('')
const account = ref(null)
const filter = ref('OPEN')
const tickets = ref([])
const page = ref(1)
const hasMore = ref(false)
const selected = ref(null)
const detail = ref(null)
const note = ref('')
const loadingQueue = ref(false)
const loadingDetail = ref(false)
const busy = ref(false)
const error = ref('')
const feedback = ref('')
let authorization = ''
let listVersion = 0
let detailVersion = 0
const working = computed(() => detail.value?.ticket.status === 'IN_PROGRESS')

function staff(path, options = {}, credential = authorization) {
  return request('/api/staff' + path, {
    ...options, auth: false, headers: { Authorization: credential },
  })
}
function signOut() {
  authorization = ''
  account.value = null
  selected.value = null
  detail.value = null
  note.value = ''
  filter.value = 'OPEN'
  tickets.value = []
  feedback.value = ''
  error.value = ''
  listVersion++
  detailVersion++
  loadingQueue.value = false
  loadingDetail.value = false
}
function report(problem) {
  if (problem.status === 401 && account.value) {
    signOut()
    error.value = '工作台登录已失效，请重新登录。'
  } else error.value = problem.message
}
async function login() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    const bytes = new TextEncoder().encode(username.value.trim() + ':' + password.value)
    const credential = 'Basic ' + btoa(String.fromCharCode(...bytes))
    account.value = await staff('/me', {}, credential)
    authorization = credential
    await loadQueue()
  } catch (problem) {
    report(problem)
  } finally {
    busy.value = false
    password.value = ''
  }
}
async function loadQueue(append = false) {
  const version = ++listVersion
  const nextPage = append ? page.value + 1 : 1
  loadingQueue.value = true
  try {
    const result = await staff('/tickets?' + new URLSearchParams({ status: filter.value, page: nextPage }))
    if (version !== listVersion) return
    tickets.value = append ? [...new Map([...tickets.value, ...result.tickets].map(item => [item.id, item])).values()] : result.tickets
    page.value = nextPage
    hasMore.value = result.hasMore
  } catch (problem) {
    if (version === listVersion) report(problem)
  } finally {
    if (version === listVersion) loadingQueue.value = false
  }
}
async function openTicket(id, clearDraft = true) {
  const version = ++detailVersion
  if (clearDraft) {
    note.value = ''
    feedback.value = ''
    detail.value = null
  }
  selected.value = id
  loadingDetail.value = true
  error.value = ''
  try {
    const result = await staff('/tickets/' + id)
    if (version === detailVersion) detail.value = result
  } catch (problem) {
    if (version === detailVersion) report(problem)
  } finally {
    if (version === detailVersion) loadingDetail.value = false
  }
}
function changeFilter(value) {
  filter.value = value
  selected.value = null
  detail.value = null
  loadingDetail.value = false
  detailVersion++
  note.value = ''
  tickets.value = []
  feedback.value = ''
  error.value = ''
  loadQueue()
}
async function refresh() {
  if (busy.value || loadingQueue.value) return
  error.value = ''
  const id = selected.value
  await Promise.all([loadQueue(), id ? openTicket(id, false) : undefined])
}
async function update(action) {
  if (!selected.value || busy.value || loadingDetail.value) return
  if (action !== 'start' && !note.value.trim()) return
  const id = selected.value
  const version = ++detailVersion
  busy.value = true
  error.value = ''
  feedback.value = ''
  try {
    const result = await staff('/tickets/' + id + '/' + action, {
      method: 'POST',
      body: action === 'start' ? undefined : JSON.stringify({ text: note.value.trim() }),
    })
    if (version !== detailVersion) return
    detail.value = result
    note.value = ''
    if (action === 'start') filter.value = 'IN_PROGRESS'
    if (action === 'resolve') filter.value = 'RESOLVED'
    feedback.value = { start: '已受理，提交人已收到通知。', reply: '已向提交人发送人工回复。', resolve: '工单已结单，处理结果已发送。' }[action]
    await loadQueue()
  } catch (problem) {
    if (version === detailVersion) report(problem)
  } finally { busy.value = false }
}
</script>

<template>
  <div class="staff-page">
    <header class="staff-header">
      <a href="?page=market" class="staff-brand"><span><Headphones :size="20" /></span><strong>拾光集 · 人工客服</strong></a>
      <div v-if="account" class="staff-account"><span>{{ account.username }}</span><button class="outline-button" type="button" :disabled="busy" @click="signOut"><LogOut :size="15"/> 退出工作台</button></div>
      <a v-else class="staff-return" href="?page=market"><ArrowLeft :size="15"/> 返回市集</a>
    </header>
    <main v-if="!account" class="staff-login">
      <section class="staff-hero login-hero"><ShieldCheck :size="31"/><h1>人工客服工作台</h1><p>受理校园交易工单，在站内向提交人回复处理结果。</p></section>
      <form class="staff-signin" @submit.prevent="login">
        <h2>工作人员登录</h2>
        <label>客服账号<input v-model="username" required maxlength="80" autocomplete="username"/></label>
        <label>客服密码<input v-model="password" required type="password" autocomplete="current-password" maxlength="72"/></label>
        <p v-if="error" class="staff-error" role="alert">{{error}}</p>
        <button class="primary-button" type="submit" :disabled="busy">{{ busy ? '正在登录…' : '登录工作台' }} <ArrowRight :size="17"/></button>
      </form>
    </main>
    <main v-else class="staff-main">
      <section class="staff-hero queue-hero"><div><h1>校园工单</h1><p>查看学生提交的问题，在原会话回复，并记录处理结果。</p></div><button class="market-cta" type="button" :disabled="loadingQueue || busy" @click="refresh"><RefreshCw :size="16"/> 刷新工单</button></section>
      <div v-if="error" class="staff-error" role="alert">{{ error }}</div>
      <div v-if="feedback" class="staff-success" role="status">{{ feedback }}</div>
      <section class="staff-workspace" :class="{ 'ticket-selected': selected }">
        <aside class="staff-queue" aria-label="工单列表">
          <nav class="staff-filters" aria-label="工单状态">
            <button v-for="item in filters" :key="item.id" type="button" :aria-pressed="filter === item.id" :disabled="busy" @click="changeFilter(item.id)">{{ item.label }}</button>
          </nav>
          <div v-if="loadingQueue && !tickets.length" class="staff-empty">正在加载工单…</div>
          <div v-else-if="!tickets.length" class="staff-empty"><Inbox :size="28"/><p>这个状态下暂无工单</p></div>
          <button v-for="item in tickets" :key="item.id" type="button" class="staff-list-item" :aria-pressed="selected === item.id" :disabled="busy" @click="openTicket(item.id)">
            <span><strong>SG-{{item.id}}</strong><small>{{ time(item.updatedAt) }}</small></span>
            <strong class="staff-list-reason">{{item.reason}}</strong>
            <span><small>{{item.requester}} · {{item.campus || '校区未登记'}}</small><small :class="['staff-status',item.status.toLowerCase()]">{{statusLabel(item.status)}}</small></span>
          </button>
          <button v-if="hasMore" type="button" class="outline-button staff-more" :disabled="loadingQueue || busy" @click="loadQueue(true)">加载更多</button>
        </aside>
        <div class="staff-ticket-area">
          <div v-if="loadingDetail && !detail" class="staff-empty">正在加载工单…</div>
          <div v-else-if="!detail" class="staff-empty"><Headphones :size="30"/><p>选择一张工单查看问题和处理记录</p></div>
          <article v-else class="staff-ticket">
            <button class="staff-back outline-button" type="button" :disabled="busy" @click="changeFilter(filter)"><ArrowLeft :size="16"/> 返回工单列表</button>
            <div class="staff-ticket-head"><div><h2>工单 SG-{{detail.ticket.id}}</h2><p>{{detail.ticket.requester}} · {{detail.ticket.college}} {{detail.ticket.campus}}</p></div><span :class="['staff-status',detail.ticket.status.toLowerCase()]">{{statusLabel(detail.ticket.status)}}</span></div>
            <dl class="staff-metadata"><div><dt>提交</dt><dd>{{time(detail.ticket.createdAt)}}</dd></div><div><dt>处理人</dt><dd>{{detail.ticket.handledBy || '待受理'}}</dd></div><div v-if="detail.ticket.resolvedAt"><dt>结单</dt><dd>{{time(detail.ticket.resolvedAt)}}</dd></div></dl>
            <section class="staff-problem"><h3>提交的问题</h3><p>{{detail.ticket.reason}}</p></section>
            <section class="staff-transcript" aria-label="工单沟通记录">
              <h3>处理记录</h3>
              <p v-if="!detail.messages.length">暂无补充信息和处理记录。</p>
              <div v-for="entry in detail.messages" :key="entry.id" class="staff-entry" :class="entry.type.toLowerCase()">
                <div><strong>{{role(entry.type)}}</strong><time>{{time(entry.createdAt)}}</time></div><p>{{entry.content}}</p>
              </div>
            </section>
            <button v-if="detail.ticket.status==='OPEN'" type="button" class="primary-button" :disabled="busy || loadingDetail" @click="update('start')">受理工单</button>
            <form v-if="working" class="staff-reply" @submit.prevent="update('reply')">
              <label>回复或结单说明<textarea v-model="note" rows="3" maxlength="1000" placeholder="写明目前能提供的帮助，或结单的处理结果"></textarea></label>
              <div><button type="submit" class="primary-button" :disabled="busy || !note.trim()">发送人工回复</button><button type="button" class="outline-button" :disabled="busy || !note.trim()" @click="update('resolve')">结单并通知</button></div>
            </form>
          </article>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.staff-page { min-height: 100vh; color: #202747; background: #f7f7f2; }
.staff-header { display: flex; align-items: center; justify-content: space-between; gap: 10px; min-height: 72px; padding: 13px max(16px, calc((100vw - 1150px)/2)); background: #fff; border-bottom: 1px solid #e1e4ee; }
.staff-brand, .staff-return, .staff-account, .staff-brand span { display: flex; align-items: center; gap: 8px; }
.staff-brand, .staff-return { color: inherit; text-decoration: none; }
.staff-brand span { justify-content: center; width: 34px; height: 34px; background: #202747; color: #e9f285; border-radius: 8px; }
.staff-return, .staff-account { font-size: 13px; }
.staff-login { display: grid; grid-template-columns: 1fr 1fr; max-width: 850px; margin: clamp(28px,8vw,105px) auto; padding: 0 15px; }
.staff-hero { background: #202747; color: #fff; border-radius: 16px; padding: clamp(22px,5vw,46px); }
.staff-hero h1 { margin: 8px 0; font-size: clamp(27px,5vw,48px); letter-spacing: -.035em; }
.staff-hero p { margin: 0; color: #e1e5f4; font-size: 14px; line-height: 1.65; }
.login-hero { display: grid; align-content: center; border-radius: 15px 0 0 15px; min-height: 270px; background: radial-gradient(circle at 80% 15%,#3e4d82 0%,#202747 64%); }
.login-hero svg { color: #e9f285; }
.staff-signin { padding: clamp(22px,4vw,46px); background: #fff; border: 1px solid #e0e3ec; border-radius: 0 15px 15px 0; }
.staff-signin h2 { margin: 0 0 14px; font-size: 21px; }
.staff-signin label, .staff-reply label { display: block; color: #394365; font-size: 13px; margin: 13px 0; }
.staff-signin input, .staff-reply textarea { display: block; width: 100%; margin-top: 6px; padding: 10px; border: 1px solid #d6deec; border-radius: 8px; background: #fff; color: #202747; font: inherit; }
.staff-signin .primary-button { width: 100%; margin-top: 8px; }
.staff-main { width: min(1150px,calc(100% - 32px)); margin: 22px auto 40px; }
.queue-hero { display: flex; justify-content: space-between; align-items: center; gap: 15px; }
.staff-workspace { display: grid; grid-template-columns: minmax(255px,30%) minmax(0,1fr); min-height: 420px; gap: 1px; margin-top: 15px; border: 1px solid #dce1ec; border-radius: 13px; background: #dce1ec; overflow: hidden; }
.staff-queue, .staff-ticket-area { min-width: 0; background: #fff; }
.staff-queue { background: #fafbff; }
.staff-filters { display: flex; gap: 4px; padding: 11px; border-bottom: 1px solid #e0e4ee; }
.staff-filters button { flex: 1; padding: 8px 4px; white-space: nowrap; background: transparent; border-radius: 7px; color: #47506d; font-size: 12px; }
.staff-filters button[aria-pressed=true] { background: #e8ecfd; color: #222d53; font-weight: 700; }
.staff-list-item { display: grid; gap: 6px; text-align: left; width: 100%; padding: 11px 14px; border-bottom: 1px solid #e8ebf4; background: transparent; color: #202747; }
.staff-list-item:hover, .staff-list-item[aria-pressed=true] { background: #eef1fd; }
.staff-list-item>span { display: flex; justify-content: space-between; align-items: center; gap: 6px; }
.staff-list-item small { color: #4f5b77; }
.staff-list-reason { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; font-size: 13px; }
.staff-status { background: #f8ecd0; color: #674a13; flex-shrink: 0; border-radius: 6px; padding: 4px 7px; font-size: 11px; }
.staff-status.in_progress { background: #e7edff; color: #243e7c; }
.staff-status.resolved { background: #e5f0dd; color: #2d582c; }
.staff-ticket { padding: clamp(14px,3vw,25px); }
.staff-ticket-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; }
.staff-ticket h2, .staff-ticket h3 { margin: 0 0 7px; }
.staff-ticket-head p { font-size: 13px; margin: 0; color: #536081; }
.staff-metadata { display: flex; flex-wrap: wrap; gap: 7px 20px; margin: 14px 0; color: #526081; font-size: 12px; }
.staff-metadata div { display: flex; gap: 6px; }
.staff-metadata dd { margin: 0; color: #202747; font-weight: 600; }
.staff-problem { border-left: 3px solid #aab5e9; background: #f5f6ff; padding: 12px; border-radius: 7px; }
.staff-problem h3, .staff-transcript h3 { font-size: 14px; }
.staff-problem p, .staff-entry p { margin: 3px 0; white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.65; font-size: 13px; }
.staff-transcript { margin: 15px 0; }
.staff-entry { border-bottom: 1px solid #e5e8f0; padding: 8px 0; }
.staff-entry > div { display: flex; gap: 10px; font-size: 11px; color: #536081; }
.staff-entry.staff_reply p { color: #264677; }
.staff-reply > div { display: flex; gap: 7px; flex-wrap: wrap; }
.staff-empty { padding: 43px 14px; text-align: center; color: #526081; }
.staff-error, .staff-success { padding: 10px 12px; border-radius: 8px; margin: 10px 0; font-size: 13px; }
.staff-error { background: #fbe7e5; color: #8e322c; }
.staff-success { background: #e5f0dd; color: #2d582c; }
.staff-more { margin: 10px; }
.staff-back { display: none; }
button:disabled { opacity: .6; cursor: wait; }
@media (max-width: 680px) {
  .staff-login, .staff-workspace { grid-template-columns: 1fr; }
  .login-hero { min-height: 155px; border-radius: 13px 13px 0 0; }
  .staff-signin { border-radius: 0 0 13px 13px; }
  .queue-hero { flex-wrap: wrap; }
  .staff-workspace:not(.ticket-selected) .staff-ticket-area { display: none; }
  .ticket-selected .staff-queue { display: none; }
  .staff-back { display: inline-flex; margin-bottom: 13px; }
}
</style>
