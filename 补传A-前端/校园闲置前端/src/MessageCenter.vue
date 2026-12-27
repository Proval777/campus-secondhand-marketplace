<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { ArrowLeft, Bot, CheckCheck, ChevronRight, CircleHelp, Headphones, MessageCircle, Send, ShieldCheck } from 'lucide-vue-next'
import { api, assetUrl } from './api'

const props = defineProps({ userId: [Number, String], initialId: Number, initialOrderId: Number, initialFilter: String })
const emit = defineEmits(['navigate', 'contact', 'order'])
const conversations = ref([])
const selected = ref(null)
const messages = ref([])
const filter = ref(props.initialFilter || 'all')
const draft = ref('')
const error = ref('')
const sending = ref(false)
const loading = ref(false)
const orderId = ref('')
const orders = ref([])
const relatedOrders = computed(() => orders.value.filter(o =>
  selected.value?.kind === 'MERCHANT'
  && o.buyerId === selected.value.buyerId && o.sellerId === selected.value.sellerId
  && ['READY_FOR_PICKUP', 'PAID', 'PENDING_PAYMENT'].includes(o.status)
  && o.items.some(i => i.productId === selected.value.product?.id),
))
const threadBox = ref(null)
const ticketOpen = ref(false)
const ticketReason = ref('')
const ticket = ref(null)
const appointmentOpen = ref(false)
const appointmentForm = ref({ proposedAt: '', location: '', note: '' })
let timer, alive = true, selectionVersion = 0, refreshing = false
const filtered = computed(() => conversations.value.filter(c => filter.value === 'all' || c.kind === filter.value))
const support = computed(() => selected.value?.kind === 'SUPPORT')
const ticketActive = computed(() => support.value && ticket.value && ticket.value.status !== 'RESOLVED')
const modelAvailable = computed(() => support.value && selected.value?.modelEnabled && !ticketActive.value && !orderId.value)
const ticketStatuses = { OPEN: '待人工处理', IN_PROGRESS: '人工处理中', RESOLVED: '已结单' }
const quickQuestions = computed(() => support.value
  ? [...(selected.value?.product ? ['介绍一下这个商品'] : []), '我的订单怎么取货？', '怎么申请售后退款？', '如何发布商品？', '交易安全吗？']
  : ['你好，商品还在吗？', '请问有哪些配件和瑕疵？', '什么时候方便当面验货？'])
const actionLabels = { ORDERS: '打开我的订单', ORDER_DETAIL: '查看这笔订单', INVENTORY: '管理我的闲置', PROFILE: '打开个人中心', HOME: '浏览好物', WANTS: '打开校园求购', MERCHANT: '联系商品卖家', MERCHANT_INBOX: '打开商品会话', TICKET: '提交人工工单' }
watch(() => props.initialFilter, value => { filter.value = value || 'all' })
const formatTime = value => value ? new Date(value).toLocaleString('zh-CN', { month:'2-digit', day:'2-digit', hour:'2-digit', minute:'2-digit', hour12:false }) : ''
const appointmentTime = value => value?.replace('T', ' ').slice(0, 16) || ''
function closeThread() {
  selected.value = null
  ticket.value = null
  selectionVersion++
  loading.value = false
}
function messageSender(message) {
  if (message.action === 'STAFF_REPLY') return '平台客服 · 人工回复'
  if (['STAFF_EVENT', 'TICKET_STATUS'].includes(message.action)) return '工单通知'
  if (message.modelGenerated) return '虚拟客服 · DeepSeek'
  if (message.senderId == null) return '虚拟客服 · 自动回答'
  return String(message.senderId) === String(props.userId) ? '我' : selected.value.peerName
}
async function scrollBottom(force = false) {
  const box = threadBox.value
  const nearBottom = !box || box.scrollHeight - box.scrollTop - box.clientHeight < 120
  await nextTick()
  if (threadBox.value && (force || nearBottom)) threadBox.value.scrollTop = threadBox.value.scrollHeight
}
function merge(data, replace = false) {
  selected.value = data.conversation
  ticket.value = data.ticket || null
  const combined = replace ? data.messages : [...messages.value, ...data.messages]
  const updatedAppointments = new Map(data.messages.filter(m => m.appointmentId).map(m => [m.appointmentId, m.appointmentStatus]))
  messages.value = [...new Map(combined.map(m => [m.id, m])).values()].slice(-200).map(message => {
    const status = updatedAppointments.get(message.appointmentId)
    return status ? { ...message, appointmentStatus: status } : message
  })
  const index = conversations.value.findIndex(c => c.id === data.conversation.id)
  if (index >= 0) conversations.value[index] = data.conversation
}
async function choose(conversation) {
  const version = ++selectionVersion
  selected.value = conversation
  messages.value = []
  ticket.value = null
  draft.value = ''; orderId.value = ''; ticketOpen.value = false; appointmentOpen.value = false; error.value = ''; loading.value = true
  try {
    const data = await api.getMessages(conversation.id)
    if (!alive || version !== selectionVersion) return
    merge(data, true)
    await scrollBottom(true)
  } catch (e) { if (version === selectionVersion) error.value = e.message }
  finally { if (version === selectionVersion) loading.value = false }
}
async function startSupport() {
  const version = selectionVersion
  const productId = selected.value?.product?.id || null
  error.value = ''
  try {
    const conversation = await api.openConversation({ kind: 'SUPPORT', productId })
    if (!alive || version !== selectionVersion) return
    const list = await api.getConversations()
    if (!alive || version !== selectionVersion) return
    conversations.value = list
    filter.value = 'all'
    await choose(conversation)
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
}
async function refresh() {
  if (refreshing || sending.value || loading.value || !alive) return
  refreshing = true
  const version = selectionVersion
  const id = selected.value?.id
  const after = messages.value.at(-1)?.id || 0
  try {
    const list = await api.getConversations()
    if (!alive || version !== selectionVersion || sending.value) return
    conversations.value = list
    if (id) {
      const data = await api.getMessages(id, after)
      if (!alive || version !== selectionVersion || sending.value) return
      await scrollBottom()
      merge(data)
      await scrollBottom()
    }
    error.value = ''
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
  finally { refreshing = false }
}
async function send() {
  const originalDraft = draft.value
  const text = draft.value.trim()
  if (!text || !selected.value || sending.value || loading.value) return
  sending.value = true; error.value = ''
  const version = ++selectionVersion
  const id = selected.value.id
  try {
    const data = await api.sendMessage(id, { content: text, orderId: support.value && !ticketActive.value && orderId.value ? Number(orderId.value) : null })
    if (!alive || version !== selectionVersion) return
    merge(data, true)
    if (draft.value === originalDraft) draft.value = ''
    await scrollBottom(true)
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
  finally { sending.value = false }
}
function handleComposerKeydown(event) {
  if (event.key === 'Enter' && !event.shiftKey && !event.isComposing && event.keyCode !== 229) {
    event.preventDefault()
    send()
  }
}
async function submitTicket() {
  if (!ticketReason.value.trim() || sending.value || loading.value || !support.value) return
  sending.value = true; error.value = ''
  const version = ++selectionVersion
  try {
    const data = await api.createSupportTicket(selected.value.id, ticketReason.value.trim())
    if (!alive || version !== selectionVersion) return
    merge(data, true); ticketReason.value = ''; ticketOpen.value = false
    await scrollBottom(true)
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
  finally { sending.value = false }
}
function campusDateAfter(minutes) {
  return new Date(Date.now() + (480 + minutes) * 60000).toISOString().slice(0, 16)
}
function openAppointment(preselectedId) {
  if (loading.value || sending.value) return
  orderId.value = relatedOrders.value.find(order => order.id === preselectedId)?.id
    ?? (relatedOrders.value.length === 1 ? relatedOrders.value[0].id : '')
  appointmentForm.value = {
    proposedAt: campusDateAfter(60),
    location: selected.value?.product?.location?.split(' · ').at(-1) || '',
    note: '',
  }
  appointmentOpen.value = true
}
async function submitAppointment() {
  if (!selected.value || !appointmentForm.value.proposedAt || !appointmentForm.value.location.trim() || sending.value || loading.value) return
  sending.value = true; error.value = ''
  const version = ++selectionVersion
  try {
    const data = await api.proposeAppointment(selected.value.id, {
      proposedAt: appointmentForm.value.proposedAt,
      location: appointmentForm.value.location.trim(),
      note: appointmentForm.value.note.trim(),
      orderId: orderId.value ? Number(orderId.value) : null,
    })
    if (!alive || version !== selectionVersion) return
    merge(data, true); appointmentOpen.value = false
    await scrollBottom(true)
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
  finally { sending.value = false }
}
async function respondAppointment(message, status) {
  if (!selected.value || sending.value || !message.appointmentId) return
  sending.value = true; error.value = ''
  const version = ++selectionVersion
  try {
    const data = await api.respondAppointment(selected.value.id, message.appointmentId, status)
    if (!alive || version !== selectionVersion) return
    merge(data, true); await scrollBottom(true)
  } catch (e) { if (alive && version === selectionVersion) error.value = e.message }
  finally { sending.value = false }
}
function act(message) {
  const { action, targetId } = message
  if (action === 'TICKET') { ticketOpen.value = true; return }
  if (action === 'ORDER_DETAIL' && targetId) { emit('order', targetId); return }
  if (action === 'MERCHANT') { emit('contact', selected.value.product); return }
  if (action === 'MERCHANT_INBOX') {
    closeThread()
    filter.value = 'MERCHANT'
    return
  }
  emit('navigate', { ORDERS:'orders', INVENTORY:'inventory', PROFILE:'profile', WANTS:'wants', HOME:'home' }[action] || 'home')
}
onMounted(async () => {
  try {
    const [list, bought, sold] = await Promise.all([api.getConversations(), api.getOrders('buyer'), api.getOrders('seller')])
    if (!alive) return
    conversations.value = list
    orders.value = [...new Map([...bought, ...sold].map(o => [o.id, o])).values()]
    const initial = list.find(c => c.id === props.initialId)
    if (initial) {
      await choose(initial)
      if (alive && props.initialOrderId && selected.value?.id === initial.id) openAppointment(props.initialOrderId)
    }
  } catch (e) { error.value = e.message }
  if (alive) timer = setInterval(refresh, 5000)
})
onUnmounted(() => { alive = false; clearInterval(timer); selectionVersion++ })
</script>

<template>
  <section class="message-page">
    <header class="message-page-header">
      <h1>消息与客服</h1>
      <button class="primary-button" @click="startSupport"><Bot :size="17" /> 虚拟客服</button>
    </header>
    <div class="messenger" :class="{ 'thread-selected': selected, 'appointment-editing': appointmentOpen }">
      <aside class="conversation-panel">
        <div class="conversation-panel-head"><h2>我的会话</h2></div>
        <div class="message-filters" aria-label="会话分类"><button :class="{active:filter==='all'}" @click="filter='all'">全部</button><button :class="{active:filter==='MERCHANT'}" @click="filter='MERCHANT'">商品咨询</button><button :class="{active:filter==='SUPPORT'}" @click="filter='SUPPORT'">客服</button></div>
        <div class="conversation-list">
          <button v-for="c in filtered" :key="c.id" class="conversation-item" :class="{active:selected?.id===c.id}" @click="choose(c)">
            <span class="conversation-avatar" :class="{robot:c.kind==='SUPPORT'}"><Bot v-if="c.kind==='SUPPORT'" :size="23"/><img v-else-if="c.product?.image" :src="assetUrl(c.product.image)" alt=""/><MessageCircle v-else :size="22" /></span>
            <span class="conversation-copy"><span><strong>{{c.peerName}}</strong><small>{{formatTime(c.updatedAt)}}</small></span><b v-if="c.product">{{c.product.title}}</b><p>{{c.lastMessage}}</p></span><span v-if="c.unread" class="message-unread">{{c.unread}}</span>
          </button>
          <div v-if="!filtered.length" class="conversation-empty"><MessageCircle :size="27"/><strong>还没有会话</strong><p>打开商品点击“联系卖家”，或向虚拟客服提问。</p></div>
        </div>
      </aside>
      <div class="chat-panel">
        <template v-if="selected">
          <header class="chat-header">
            <button class="icon-button chat-back" aria-label="返回会话列表" @click="closeThread"><ArrowLeft :size="20"/></button>
            <h2 class="chat-heading">{{selected.peerName}}<em v-if="ticketActive">人工工单</em></h2>
            <button v-if="!support" class="text-button" @click="startSupport">求助客服</button>
          </header>
          <div v-if="selected.product" class="chat-product"><img v-if="selected.product.image" :src="assetUrl(selected.product.image)" alt="商品照片"/><span><strong>{{selected.product.title}}</strong><small>{{selected.product.condition}} · {{selected.product.location}}</small></span><b>¥{{selected.product.price}}</b></div>
          <div class="chat-notice"><ShieldCheck :size="15"/><span>{{modelAvailable ? '一般咨询可能由 DeepSeek 生成参考答复，咨询文字会发送至模型服务。请勿填写学号、手机号、访问码或付款信息。' : support ? '自动回答仅供操作参考。退款审核、验货与线下款项由交易双方处理。' : selected.product?.title.includes('（示例）') ? '这是示例商品，卖家暂无真人值守。可发送消息体验流程，或咨询虚拟客服。' : '请在站内沟通，校内当面验货，不要向陌生链接支付押金。'}}</span></div>
          <div v-if="support && ticket" class="ticket-progress" role="status">
            <Headphones :size="17" />
            <div><strong>工单 SG-{{ ticket.id }}</strong><small>{{ ticketActive ? '可在下方补充情况，工作人员的回复会显示在这里。' : '仍需帮助时，可以再提交工单。' }}</small></div>
            <span :class="['ticket-state', ticket.status.toLowerCase()]">{{ ticketStatuses[ticket.status] }}</span>
          </div>
          <div ref="threadBox" class="chat-history" role="log" aria-label="聊天记录" aria-live="polite">
            <p v-if="loading" class="chat-history-note">正在加载会话…</p>
            <div v-if="!loading && !messages.length" class="chat-welcome"><MessageCircle :size="30"/><h3>从一句问候开始</h3><p>成色、配件、价格、取货地点，都可以在这里确认。</p></div>
            <article v-for="m in messages" :key="m.id" class="chat-message" :class="{mine:String(m.senderId)===String(userId)}">
              <span class="chat-message-avatar"><Headphones v-if="['STAFF_REPLY','STAFF_EVENT','TICKET_STATUS'].includes(m.action)" :size="18"/><Bot v-else-if="m.senderId == null" :size="18"/><template v-else>{{String(m.senderId)===String(userId) ? '我' : selected.peerName.slice(0,1)}}</template></span>
              <div>
                <small>{{ messageSender(m) }} · {{ formatTime(m.createdAt) }}</small>
                <div class="chat-bubble">
                  {{m.content}}
                  <button v-if="actionLabels[m.action] && (m.action !== 'TICKET' || !ticketActive)" class="chat-action" @click="act(m)">{{actionLabels[m.action]}} <ChevronRight :size="14"/></button>
                  <section v-if="m.action==='APPOINTMENT' && m.appointmentId" class="appointment-card">
                    <header><span>校内面交邀约</span><b :class="['appointment-status',m.appointmentStatus?.toLowerCase()]">{{({PENDING:'等待确认',CONFIRMED:'已确认',REJECTED:'已拒绝',CANCELLED:'已取消'})[m.appointmentStatus]}}</b></header>
                    <p><strong>时间</strong>{{appointmentTime(m.proposedAt)}}</p>
                    <p><strong>地点</strong>{{m.location}}</p>
                    <p v-if="m.note"><strong>说明</strong>{{m.note}}</p>
                    <p v-if="m.orderId"><strong>关联订单</strong>{{orders.find(o=>o.id===m.orderId)?.orderNo.slice(-8) || m.orderId}}</p>
                    <div v-if="m.appointmentStatus==='PENDING'" class="appointment-actions">
                      <template v-if="String(m.senderId)===String(userId)"><button class="outline-button" :disabled="sending" @click="respondAppointment(m,'CANCELLED')">取消邀约</button></template>
                      <template v-else><button class="outline-button" :disabled="sending" @click="respondAppointment(m,'REJECTED')">暂不方便</button><button class="primary-button" :disabled="sending" @click="respondAppointment(m,'CONFIRMED')">确认邀约</button></template>
                    </div>
                    <p v-if="m.appointmentStatus==='CONFIRMED'" class="appointment-confirmed">{{m.orderId ? '时间和地点已同步到订单详情。' : '见面时请先验货，再完成交易。'}}</p>
                  </section>
                </div>
                <span v-if="String(m.senderId)===String(userId)" class="message-saved"><CheckCheck :size="12"/> 已保存</span>
              </div>
            </article>
          </div>
          <div v-if="error" class="chat-error" role="alert">{{error}} <button @click="refresh">重新连接</button></div>
          <form v-if="appointmentOpen" class="ticket-form appointment-form" @submit.prevent="submitAppointment">
            <strong>发起面交邀约</strong>
            <div class="appointment-inputs">
              <label>见面时间（北京时间）<input v-model="appointmentForm.proposedAt" type="datetime-local" required :min="campusDateAfter(10)"/></label>
              <label>校内公共地点<input v-model="appointmentForm.location" maxlength="200" required placeholder="例如 图书馆南门"/></label>
            </div>
            <label>关联交接订单<select v-model="orderId"><option value="">先聊一聊，暂不关联订单</option><option v-for="o in relatedOrders" :key="o.id" :value="o.id">{{o.items.map(i=>i.productTitle).join('、')}} · {{o.orderNo.slice(-8)}}</option></select></label>
            <label>补充说明<textarea v-model="appointmentForm.note" maxlength="500" rows="2" placeholder="选填，可写明要验看的功能或配件"/></label>
            <small>对方确认后，时间与地点会显示在关联订单详情中。</small>
            <div class="appointment-form-actions"><button type="button" class="outline-button" @click="appointmentOpen=false">取消</button><button class="primary-button" :disabled="sending">发送面交邀约</button></div>
          </form>
          <form v-else-if="ticketOpen" class="ticket-form" @submit.prevent="submitTicket">
            <label>说明需要人工协助的问题<textarea v-model="ticketReason" maxlength="1000" rows="3" required placeholder="说明发生了什么，相关订单及希望如何处理"/></label>
            <small>处理进度和回复会保存在当前会话。</small>
            <div><button type="button" class="outline-button" @click="ticketOpen=false">取消</button><button class="primary-button" :disabled="sending || !ticketReason.trim()">提交工单</button></div>
          </form>
          <form v-else class="chat-composer" @submit.prevent="send">
            <div v-if="!ticketActive" class="composer-tools">
              <div class="quick-questions"><button v-for="q in quickQuestions" :key="q" type="button" @click="draft=q">{{q}}</button></div>
              <div v-if="support" class="support-context">
                <label>关联订单<select v-model="orderId" aria-label="关联订单"><option value="">不关联订单</option><option v-for="o in orders" :key="o.id" :value="o.id">{{o.items.map(i=>i.productTitle).join('、')}} · {{o.orderNo.slice(-8)}}</option></select></label>
                <button type="button" @click="ticketOpen=true"><CircleHelp :size="14"/> 提交人工工单</button>
              </div>
              <button v-else-if="selected.product" class="appointment-start" type="button" @click="openAppointment()">发起面交邀约</button>
            </div>
            <div class="composer-input">
              <textarea v-model="draft" aria-label="消息内容" maxlength="1000" rows="2" :placeholder="ticketActive ? '补充给工作人员的信息…' : support ? '描述你遇到的问题…' : '询问商品细节或约定交接时间…'" @keydown="handleComposerKeydown"/>
              <button class="primary-button" :disabled="sending || loading || !draft.trim()"><Send :size="16"/>{{sending ? '发送中…' : ticketActive ? '发送到工单' : '发送'}}</button>
            </div>
            <div class="composer-footer"><span v-if="sending" role="status">{{modelAvailable ? '正在等待客服回复…' : '正在发送…'}}</span><span v-else class="composer-keyboard">Enter 发送，Shift + Enter 换行</span><span>{{draft.length}}/1000</span></div>
          </form>
        </template>
        <div v-else class="message-start"><MessageCircle :size="32"/><h2>选择会话开始聊天</h2><p v-if="error" class="chat-error" role="alert">{{error}}</p></div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.message-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 100%;
  max-width: 1680px;
  min-height: 0;
  margin-inline: auto;
  padding: 14px clamp(14px, 2vw, 30px) 18px;
}
.message-page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.message-page-header h1 { margin: 0; color: var(--ink); font-size: clamp(21px, 2vw, 28px); line-height: 1.25; }
.message-page-header .primary-button { width: auto; }
.messenger {
  display: grid;
  grid-template-columns: clamp(225px, 21vw, 288px) minmax(0, 1fr);
  flex: 1;
  min-height: 0;
  overflow: hidden;
  border: 1px solid #e4e9e5;
  border-radius: 15px;
  background: #fff;
  box-shadow: 0 6px 24px #23473008;
}

.conversation-panel { display: flex; flex-direction: column; min-height: 0; border-right: 1px solid #e8ece9; background: #fbfcfa; }
.conversation-panel-head { padding: 14px 15px 9px; }
.conversation-panel-head h2 { margin: 0; font-size: 15px; }
.message-filters { display: flex; gap: 4px; padding: 0 12px 10px; }
.message-filters button { border: 0; border-radius: 7px; background: transparent; color: #627064; padding: 6px 11px; font-size: 12px; }
.message-filters button.active { background: #e5eee5; color: #346147; font-weight: 650; }
.conversation-list { flex: 1; overflow-y: auto; }
.conversation-item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 11px 12px;
  text-align: left;
  background: transparent;
  border: 0;
  border-block-end: 1px solid #edf0eb;
}
.conversation-item:hover, .conversation-item.active { background: #eef4eb; }
.conversation-item.active { box-shadow: inset 3px 0 #527956; }
.conversation-avatar { display: grid; place-items: center; width: 36px; height: 36px; flex: none; overflow: hidden; border-radius: 9px; background: #e9eee5; color: #4c7353; }
.conversation-avatar img { width: 100%; height: 100%; object-fit: cover; }
.conversation-copy { flex: 1; min-width: 0; }
.conversation-copy > span { display: flex; justify-content: space-between; align-items: center; gap: 5px; }
.conversation-copy strong, .conversation-copy b, .conversation-copy p { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.conversation-copy strong { font-size: 13px; }
.conversation-copy small { font-size: 10px; color: #687767; white-space: nowrap; }
.conversation-copy b { display: block; margin-top: 2px; color: #586850; font-size: 11px; font-weight: 500; }
.conversation-copy p { margin: 3px 0 0; color: #687767; font-size: 11px; }
.message-unread { flex: none; border-radius: 20px; background: #b65743; color: white; font-size: 10px; padding: 2px 5px; }
.conversation-empty { display: grid; justify-items: center; gap: 8px; padding: 30px 14px; text-align: center; color: #627064; font-size: 12px; }
.conversation-empty p { margin: 0; line-height: 1.6; }

.chat-panel { display: flex; flex-direction: column; min-width: 0; min-height: 0; }
.chat-header { display: flex; align-items: center; gap: 9px; padding: 10px 16px; min-height: 46px; border-bottom: 1px solid #edf0eb; }
.chat-heading { flex: 1; min-width: 0; margin: 0; font-size: 15px; overflow-wrap: anywhere; }
.chat-heading em { display: inline-block; margin-left: 8px; padding: 3px 6px; border-radius: 4px; background: #ebf0e4; color: #536f43; font-size: 11px; font-style: normal; vertical-align: middle; }
.chat-back { display: none; }
.chat-product { display: flex; align-items: center; gap: 9px; margin: 8px 16px 4px; padding: 7px 9px; border: 1px solid #e8ece4; border-radius: 9px; }
.chat-product img { width: 34px; height: 34px; object-fit: cover; border-radius: 6px; }
.chat-product > span { flex: 1; min-width: 0; }
.chat-product strong, .chat-product small { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.chat-product strong { font-size: 13px; }
.chat-product small { margin-top: 2px; color: #67735f; font-size: 11px; }
.chat-product > b { color: #ab674a; font-size: 14px; }
.chat-notice { display: flex; align-items: flex-start; gap: 6px; margin: 6px 16px; color: #67745f; font-size: 11px; line-height: 1.5; }
.chat-notice svg { flex: none; margin-top: 1px; }
.chat-history { flex: 1; overflow-y: auto; min-height: 74px; padding: 11px 16px; background: #fafbf8; }
.chat-history-note { margin: 4px 0; color: #687767; font-size: 11px; text-align: center; }
.chat-message { display: flex; align-items: flex-start; gap: 8px; max-width: min(88%, 760px); margin: 0 0 10px; }
.chat-message:last-child { margin-bottom: 0; }
.chat-message-avatar { display: grid; place-items: center; flex: none; width: 28px; height: 28px; border-radius: 8px; background: #edf1e7; color: #58724d; font-size: 12px; }
.chat-message > div { min-width: 0; }
.chat-message small { display: block; margin: 0 0 4px; color: #687767; font-size: 11px; }
.chat-bubble {
  padding: 8px 12px;
  border: 1px solid #e9ede3;
  border-radius: 0 10px 10px 10px;
  background: #fff;
  color: #404d39;
  font-size: 14px;
  line-height: 1.55;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.chat-message.mine { margin-left: auto; flex-direction: row-reverse; }
.mine .chat-bubble { background: #eaf1e3; border-color: #dfe9d6; border-radius: 10px 0 10px 10px; }
.mine small { text-align: right; }
.message-saved { display: flex; align-items: center; justify-content: flex-end; gap: 3px; margin-top: 2px; color: #677963; font-size: 10px; }
.chat-action { display: flex; align-items: center; gap: 5px; margin-top: 7px; padding: 5px 8px; border: 1px solid #e1e9d7; border-radius: 6px; background: #f0f5e9; color: #4b6a38; font-size: 12px; font-weight: 600; white-space: normal; }

.chat-composer { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; padding: 8px 12px; border-top: 1px solid #e9ede4; }
.composer-tools { display: flex; align-items: center; flex-wrap: wrap; gap: 5px 12px; }
.quick-questions { display: flex; flex: 1 1 290px; min-width: 0; gap: 5px; overflow-x: auto; scrollbar-width: thin; padding: 2px; }
.quick-questions button { border: 1px solid #e3e8dd; border-radius: 6px; background: #fafbf8; color: #59694e; padding: 5px 7px; font-size: 11px; white-space: nowrap; }
.support-context { display: flex; align-items: center; justify-content: space-between; gap: 8px; max-width: 100%; }
.support-context label { display: flex; align-items: center; gap: 5px; min-width: 0; color: #627054; font-size: 11px; white-space: nowrap; }
.support-context select { width: clamp(105px, 13vw, 172px); max-width: 100%; min-width: 0; border: 1px solid #e3e8dd; border-radius: 5px; background: #fcfdf9; color: #556447; padding: 4px; font-size: 11px; }
.support-context > button { display: flex; align-items: center; gap: 4px; border: 0; background: transparent; color: #685b41; font-size: 11px; white-space: nowrap; }
.composer-input { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: end; gap: 8px; }
.chat-composer textarea, .ticket-form textarea { display: block; resize: vertical; width: 100%; min-width: 0; min-height: 46px; max-height: 110px; background: #fff; color: #404d39; font: inherit; font-size: 14px; line-height: 1.45; }
.chat-composer textarea { field-sizing: content; padding: 5px 9px; border: 1px solid #dce5d8; border-radius: 8px; }
.chat-composer textarea:focus-visible { outline: 2px solid #527956; outline-offset: 1px; }
.composer-input .primary-button { width: auto; height: 36px; padding-inline: 12px; font-size: 12px; }
.composer-footer { display: flex; justify-content: space-between; gap: 8px; color: #697662; font-size: 10px; }
.composer-footer > :last-child { margin-inline-start: auto; }
.chat-error { padding: 8px 14px; background: #fff1e9; color: #a65b3a; font-size: 12px; }
.chat-error button { margin-left: 10px; border: 0; background: transparent; color: inherit; text-decoration: underline; }
.message-start { display: grid; flex: 1; place-content: center; justify-items: center; gap: 10px; padding: 20px; text-align: center; color: #617455; background: #fafbf8; }
.message-start h2 { margin: 0; font-size: 17px; }
.chat-welcome { padding: 20px 10px; text-align: center; color: #687767; }
.chat-welcome h3 { margin: 7px 0 3px; font-size: 14px; }
.chat-welcome p { font-size: 12px; }

.ticket-form { padding: 10px 14px; background: #fcfcf6; border-top: 1px solid #e4e8db; }
.ticket-form label { font-size: 12px; color: #60724e; }
.ticket-form textarea { margin: 5px 0; padding: 8px; border: 1px solid #dce4d2; border-radius: 8px; }
.ticket-form small { font-size: 11px; color: #626e54; }
.ticket-form > div { display: flex; justify-content: flex-end; gap: 8px; margin-top: 6px; }
.ticket-form button { font-size: 11px; padding: 7px 10px; }
button:disabled { opacity: .5; cursor: not-allowed; }

@media (max-width: 720px) {
  .message-page { gap: 8px; padding: 8px 10px 10px; }
  .message-page:has(.thread-selected) .message-page-header { display: none; }
  .messenger { display: flex; border-radius: 12px; }
  .conversation-panel { width: 100%; border: 0; }
  .chat-panel, .thread-selected .conversation-panel { display: none; }
  .thread-selected .chat-panel { display: flex; width: 100%; }
  .chat-back { display: grid; width: 34px; height: 34px; }
  .chat-header { padding: 5px 9px; }
  .chat-header .text-button, .chat-notice { font-size: 11px; }
  .chat-notice, .chat-product { margin-inline: 10px; }
  .chat-history { padding: 9px 10px; }
  .chat-message { max-width: 97%; }
  .chat-bubble { padding: 7px 9px; font-size: 13px; }
  .chat-composer { gap: 4px; padding: 6px 9px; }
  .composer-keyboard { display: none; }
  .support-context { width: 100%; }
  .chat-composer textarea, .ticket-form textarea { font-size: 16px; }
}
.appointment-start { display: inline-flex; margin: 0; padding: 5px 8px; background: #e9ebf6; color: #293159; border-radius: 7px; font-size: 12px; font-weight: 650; }
.appointment-card { margin-top: 7px; min-width: min(250px, 58vw); color: #2c324f; }
.appointment-card header { display: flex; flex-wrap: wrap; gap: 7px; justify-content: space-between; align-items: center; font-weight: 750; }
.appointment-status { border-radius: 20px; padding: 2px 8px; background: #f9eecf; color: #755525; font-size: 11px; }
.appointment-status.confirmed { background: #e2efd8; color: #31523d; }
.appointment-status.rejected, .appointment-status.cancelled { background: #eeeef1; color: #545567; }
.appointment-card p { margin: 4px 0; }
.appointment-card p strong { margin-right: 9px; }
.appointment-card .appointment-confirmed { margin-top: 8px; color: #31523d; }
.appointment-actions { display: flex; gap: 7px; margin-top: 8px; }
.appointment-actions button { height: 35px; font-size: 12px; padding-inline: 9px; }
.appointment-form { max-height: 61%; overflow: auto; }
.appointment-form .appointment-inputs { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); margin: 8px 0; gap: 8px; }
.appointment-form label { display: block; color: #383e5c; }
.appointment-form input, .appointment-form select { display: block; margin: 5px 0 7px; min-width: 0; width: 100%; min-height: 36px; border: 1px solid #dbe0ea; color: #252d47; background: #fff; border-radius: 8px; padding: 5px; }
.appointment-form .appointment-form-actions { margin-top: 8px; }
@media (max-width: 420px) {
  .appointment-form .appointment-inputs { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .messenger.appointment-editing { overflow-y: auto; }
  .appointment-editing .chat-history { display: none; }
  .appointment-editing .appointment-form { max-height: none; overflow: visible; }
}
.ticket-progress { display: flex; align-items: center; gap: 9px; margin: 0 15px 9px; padding: 9px 11px; border: 1px solid #dfe4f2; background: #f2f4fc; color: #2e395d; border-radius: 10px; font-size: 12px; }
.ticket-progress div { flex: 1; }
.ticket-progress small { display: block; margin-top: 4px; color: #536081; font-size: 11px; line-height: 1.4; }
.ticket-state { flex: none; padding: 4px 7px; background: #f7e7c0; color: #694912; border-radius: 6px; font-size: 11px; }
.ticket-state.in_progress { background: #dce4ff; color: #243d7a; }
.ticket-state.resolved { background: #dfeccd; color: #30552a; }
</style>
