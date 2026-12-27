<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ArrowRight, Bell, BookOpen, Compass, MapPin, MessageCircle, Plus, Search, X } from 'lucide-vue-next'
import { api, assetUrl } from './api'

const props = defineProps({ school: String, campus: String, categories: Array, inventory: Array, unread: Number })
const emit = defineEmits(['product', 'conversation', 'refresh-unread', 'publish-product', 'inbox'])
const tab = ref('campus')
const posts = ref([])
const page = ref(1)
const hasMore = ref(false)
const loading = ref(false)
const error = ref('')
const success = ref('')
const writing = ref(false)
const titleInput = ref(null)
const busy = ref(false)
const initialDraft = () => ({ title: '', keyword: '', categoryId: '', budget: '', detail: '' })
const draft = ref(initialDraft())
const matchPost = ref(null)
const matches = ref([])
const matchLoading = ref(false)
const offerPost = ref(null)
const offer = ref({ productId: '', message: '' })
const closingId = ref(null)
let feedVersion = 0
let matchVersion = 0

const eligible = computed(() => {
  const post = offerPost.value
  if (!post) return []
  return props.inventory.filter(item => item.serverStatus === 'ON_SALE' && item.stock > 0
    && item.categoryId === post.categoryId && item.price <= Number(post.budget)
    && item.school === post.school && item.campus === post.campus)
})
const money = value => '¥' + Number(value).toLocaleString('zh-CN')
const postedAt = value => value?.slice(0, 10) || ''

async function loadFeed(append = false) {
  const version = ++feedVersion
  const nextPage = append ? page.value + 1 : 1
  loading.value = true
  error.value = ''
  try {
    const result = await api.getWants(tab.value === 'mine', nextPage)
    if (version !== feedVersion) return
    posts.value = append ? [...new Map([...posts.value, ...result.posts].map(post => [post.id, post])).values()] : result.posts
    hasMore.value = result.hasMore
    page.value = nextPage
  } catch (e) {
    if (version === feedVersion) error.value = e.message
  } finally {
    if (version === feedVersion) loading.value = false
  }
}
function changeTab(value) {
  tab.value = value
  posts.value = []
  matchPost.value = null
  offerPost.value = null
  closingId.value = null
  loadFeed()
}
async function openForm() {
  writing.value = true
  await nextTick()
  titleInput.value?.focus()
  titleInput.value?.scrollIntoView({ block: 'nearest' })
}
async function publish() {
  if (busy.value) return
  error.value = ''
  if (draft.value.keyword.trim().length < 2 || !draft.value.title.trim()) {
    error.value = '请填写求购标题和至少 2 个字的匹配关键词'
    return
  }
  busy.value = true
  try {
    await api.publishWant({ ...draft.value, title: draft.value.title.trim(), keyword: draft.value.keyword.trim(),
      detail: draft.value.detail.trim(), categoryId: Number(draft.value.categoryId), budget: Number(draft.value.budget) })
    draft.value = initialDraft()
    writing.value = false
    success.value = '求购已发布。同校区的同学可以用在售商品回应。'
    changeTab('mine')
    emit('refresh-unread')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function openMatches(post) {
  if (matchPost.value?.id === post.id) { matchPost.value = null; matchVersion++; return }
  const version = ++matchVersion
  matchPost.value = post
  matches.value = []
  matchLoading.value = true
  error.value = ''
  try {
    const result = await api.getWantMatches(post.id)
    if (version !== matchVersion || matchPost.value?.id !== post.id) return
    matches.value = result
    if (result.some(item => item.isNew)) {
      await api.markWantMatchesSeen(post.id, Math.max(...result.map(item => item.id)))
      if (version !== matchVersion || matchPost.value?.id !== post.id) return
      posts.value = posts.value.map(item => item.id === post.id ? { ...item, newMatches: false } : item)
      emit('refresh-unread')
    }
  } catch (e) { if (version === matchVersion) error.value = e.message }
  finally { if (version === matchVersion) matchLoading.value = false }
}
async function closeWant(post) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await api.closeWant(post.id)
    closingId.value = null
    if (matchPost.value?.id === post.id) { matchPost.value = null; matchVersion++ }
    success.value = '已结束求购，商品咨询记录仍可在消息中心查看。'
    await loadFeed()
    emit('refresh-unread')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
function startOffer(post) {
  offerPost.value = post
  offer.value = { productId: '', message: '' }
  error.value = ''
}
async function sendOffer() {
  if (!offerPost.value || !offer.value.productId || busy.value) return
  busy.value = true
  error.value = ''
  try {
    const result = await api.offerWant(offerPost.value.id, {
      productId: Number(offer.value.productId), message: offer.value.message.trim(),
    })
    emit('conversation', result.conversationId)
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
watch(() => [props.school, props.campus], () => changeTab(tab.value))
onMounted(() => loadFeed())
</script>

<template>
  <div class="want-board">
    <header class="want-hero">
      <div>
        <p><MapPin :size="15" /> {{ school }} · {{ campus }}</p>
        <h1>校园求购</h1>
        <div>在市集没找到想要的东西？写下需求和预算，让有货的同学来回应。</div>
      </div>
      <button class="market-cta" type="button" @click="openForm"><Plus :size="17" /> 发布求购</button>
      <Compass class="want-hero-decoration" aria-hidden="true" />
    </header>

    <form v-if="writing" class="want-form" @submit.prevent="publish">
      <div class="want-form-head"><h2>发布求购</h2><button type="button" class="icon-button" aria-label="关闭求购表单" @click="writing = false"><X :size="18" /></button></div>
      <label>想找什么<input ref="titleInput" v-model="draft.title" maxlength="100" required placeholder="例如 求同济版高等数学下册" /></label>
      <div class="want-form-grid">
        <label>商品分类<select v-model="draft.categoryId" required><option value="">请选择</option><option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option></select></label>
        <label>最高预算（元）<input v-model="draft.budget" type="number" step="0.01" min="0.01" max="99999999.99" placeholder="例如 30" required /></label>
      </div>
      <label>匹配关键词<input v-model="draft.keyword" minlength="2" maxlength="60" required placeholder="例如 高等数学" /><small>系统会查找标题或描述中包含该词、且符合预算的同校区商品。</small></label>
      <label>补充要求（选填）<textarea v-model="draft.detail" rows="3" maxlength="500" placeholder="例如 必须是下册，可接受少量笔记，图书馆门口交接" /></label>
      <button class="primary-button" type="submit" :disabled="busy">发布到本校区</button>
    </form>

    <div class="want-notices">
      <div v-if="error && !offerPost" class="want-error" role="alert">{{ error }}</div>
      <div v-if="success" class="want-success" role="status">{{ success }}</div>
    </div>
    <div class="want-toolbar" aria-label="求购筛选">
      <div>
        <button :aria-pressed="tab === 'campus'" @click="changeTab('campus')">本校区求购</button>
        <button :aria-pressed="tab === 'mine'" @click="changeTab('mine')">我的求购 <b v-if="unread">{{ unread }}</b></button>
      </div>
      <button class="plain-link" type="button" :disabled="loading" @click="loadFeed()">刷新</button>
    </div>

    <div v-if="loading && !posts.length" class="want-empty">正在加载求购…</div>
    <div v-else-if="!posts.length" class="want-empty">
      <Search :size="27" />
      <h2>{{ tab === 'mine' ? '你还没有发布求购' : '本校区暂无求购' }}</h2>
      <p>写下你想找的商品，符合条件的商品会出现在「我的求购」。</p>
      <button class="outline-button" type="button" @click="openForm">发布求购</button>
    </div>

    <div v-else class="want-grid">
      <article v-for="post in posts" :key="post.id" class="want-card">
        <div class="want-card-meta"><span><BookOpen :size="14" /> {{ post.category }}</span><span v-if="post.status === 'CLOSED'" class="want-closed">已结束</span><span v-else>{{ postedAt(post.createdAt) }}</span></div>
        <h2>{{ post.title }}</h2>
        <p v-if="post.detail" class="want-detail">{{ post.detail }}</p>
        <p class="want-budget"><span>最高预算</span><strong>{{ money(post.budget) }}</strong></p>
        <p class="want-poster"><MapPin :size="14" /> {{ post.campus }} · {{ post.mine ? '我发布的' : post.requester }}</p>
        <div class="want-actions">
          <button v-if="post.mine && post.status === 'OPEN'" class="outline-button" type="button" @click="openMatches(post)">
            <Bell :size="15" /> {{ matchPost?.id === post.id ? '收起匹配' : '查看匹配' }}<b v-if="post.newMatches" class="want-new">有新匹配</b>
          </button>
          <button v-if="post.mine && post.offers" class="plain-link" type="button" @click="emit('inbox')"><MessageCircle :size="15" /> {{ post.offers }} 个回应</button>
          <button v-if="post.mine && post.status === 'OPEN'" class="plain-link" type="button" @click="closingId = post.id">结束求购</button>
          <button v-if="!post.mine" class="primary-button" type="button" @click="startOffer(post)">我有这件 <ArrowRight :size="16" /></button>
        </div>
        <div v-if="closingId === post.id" class="want-close-check">
          <span>结束后将停止匹配并从本校区列表移除。</span>
          <button class="plain-link" type="button" @click="closingId = null">返回</button>
          <button class="outline-button" type="button" :disabled="busy" @click="closeWant(post)">确认结束</button>
        </div>
        <section v-if="matchPost?.id === post.id" class="want-matches" aria-label="匹配商品">
          <h3>匹配商品</h3>
          <p v-if="matchLoading">正在查找…</p>
          <p v-else-if="!matches.length">暂时没有符合条件的在售商品。有新匹配时，这条求购会出现提醒。</p>
          <button v-for="item in matches" :key="item.id" class="want-match" type="button" @click="emit('product', item)">
            <img v-if="item.image" :src="assetUrl(item.image)" alt="" loading="lazy" />
            <span><strong>{{ item.title }}</strong><small>{{ item.condition }} · {{ item.place || '校内交接' }}</small></span>
            <b>{{ money(item.price) }}</b>
          </button>
        </section>
      </article>
    </div>
    <button v-if="hasMore" class="outline-button want-more" type="button" :disabled="loading" @click="loadFeed(true)">加载更多</button>

    <Teleport to="body">
      <div v-if="offerPost" class="overlay want-overlay" @click.self="!busy && (offerPost = null)">
        <form class="want-form want-offer" role="dialog" aria-modal="true" aria-labelledby="want-offer-title" @keydown.esc="!busy && (offerPost = null)" @submit.prevent="sendOffer">
          <div class="want-form-head"><h2 id="want-offer-title">回应求购</h2><button type="button" class="icon-button" aria-label="关闭回应表单" :disabled="busy" @click="offerPost = null"><X :size="18" /></button></div>
          <p>{{ offerPost.title }} · 预算 {{ money(offerPost.budget) }}</p>
          <template v-if="eligible.length">
            <label>推荐你的在售商品<select v-model="offer.productId" required><option value="">选择一件</option><option v-for="item in eligible" :key="item.id" :value="item.id">{{ item.title }} · {{ money(item.price) }}</option></select></label>
            <label>给求购同学留言（选填）<textarea v-model="offer.message" rows="3" maxlength="500" placeholder="例如 有少量笔记，可以当面检查" /></label>
          </template>
          <p v-else>你还没有符合分类、预算和校区的在售商品。发布符合条件的商品后即可回应。</p>
          <div v-if="error" class="want-error" role="alert">{{ error }}</div>
          <button v-if="eligible.length" type="submit" class="primary-button" :disabled="busy">推荐并进入会话</button>
          <button v-else type="button" class="primary-button" @click="emit('publish-product')">发布闲置商品</button>
        </form>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.want-board { max-width: 1300px; margin: auto; }
.want-hero { position: relative; isolation: isolate; display: flex; gap: 21px; justify-content: space-between; align-items: center; overflow: hidden; padding: clamp(22px,5vw,49px); background: #202747; color: white; border-radius: 18px; }
.want-hero p { display: flex; gap: 6px; align-items: center; margin: 0; color: #dfe995; font-size: 13px; }
.want-hero h1 { margin: 10px 0; font-size: clamp(29px,5vw,51px); letter-spacing: -.04em; }
.want-hero div div { color: #e0e5f6; font-size: 14px; line-height: 1.7; }
.want-hero-decoration { position: absolute; z-index: -1; right: 12%; width: 245px; height: 245px; color: #c9d0ff; opacity: .15; transform: rotate(-15deg); stroke-width: .7; }
.want-hero button { flex: none; }
.want-toolbar { display: flex; gap: 10px; align-items: center; justify-content: space-between; margin: 21px 0 14px; }
.want-toolbar > div { display: flex; gap: 7px; }
.want-toolbar > div button { padding: 10px 13px; border-radius: 8px; background: #fff; }
.want-toolbar > div button[aria-pressed="true"] { background: #e7eafb; color: #202747; font-weight: 700; }
.want-toolbar b { font-size: 11px; padding: 2px 6px; border-radius: 12px; color: #fff; background: #a73d32; }
.want-toolbar .plain-link, .want-actions .plain-link { color: #424c70; font-size: 13px; }
.want-grid { display: grid; grid-template-columns: repeat(auto-fit,minmax(min(100%, 290px),1fr)); gap: 13px; align-items: start; }
.want-card { padding: 19px; border: 1px solid #dee2ed; border-radius: 13px; background: #fff; overflow-wrap: anywhere; }
.want-card h2 { margin: 12px 0 8px; font-size: 20px; line-height: 1.3; }
.want-card-meta, .want-poster { display: flex; align-items: center; gap: 7px; color: #555e70; font-size: 12px; }
.want-card-meta { justify-content: space-between; }
.want-card-meta span:first-child { display: inline-flex; align-items: center; gap: 5px; color: #33416d; background: #eef0fb; padding: 5px 8px; border-radius: 7px; }
.want-closed { background: #eeefef; color: #5c6470; padding: 5px 7px; border-radius: 7px; }
.want-detail { color: #555e70; font-size: 13px; line-height: 1.65; white-space: pre-wrap; }
.want-budget { display: flex; gap: 8px; align-items: baseline; margin: 13px 0 8px; }
.want-budget span { font-size: 12px; color: #555e70; }
.want-budget strong { color: #a83e35; font-size: 24px; }
.want-actions, .want-close-check { display: flex; flex-wrap: wrap; align-items: center; gap: 9px 13px; margin-top: 13px; }
.want-actions .plain-link { display: inline-flex; align-items: center; gap: 5px; }
.want-new { font-size: 10px; color: #28364b; background: #e6f487; padding: 4px 6px; border-radius: 6px; }
.want-close-check { padding: 9px; background: #f5f3e8; border-radius: 8px; font-size: 12px; }
.want-matches { margin-top: 14px; border-top: 1px solid #e2e6ed; padding-top: 12px; }
.want-matches h3 { margin: 0 0 8px; font-size: 14px; }
.want-matches p, .want-form p { color: #555e70; font-size: 13px; line-height: 1.65; }
.want-match { width: 100%; display: flex; align-items: center; gap: 9px; padding: 8px; margin-bottom: 5px; border: 1px solid #e5e8f0; border-radius: 8px; text-align: left; background: #f9faff; }
.want-match img { width: 44px; height: 44px; object-fit: cover; border-radius: 6px; }
.want-match > span { flex: 1; min-width: 0; }
.want-match strong, .want-match small { display: block; overflow-wrap: anywhere; }
.want-match small { font-size: 11px; color: #555e70; margin-top: 3px; }
.want-match b { color: #a83e35; white-space: nowrap; }
.want-empty { display: grid; justify-items: center; padding: 38px 17px; text-align: center; border: 1px dashed #d5dbe9; border-radius: 12px; color: #555e70; background: #ffffff94; }
.want-empty h2 { font-size: 18px; color: #202747; }
.want-empty p { margin: 0 0 15px; font-size: 13px; }
.want-form { width: min(100%, 620px); margin-top: 15px; padding: 20px; border: 1px solid #e0e4ee; border-radius: 13px; background: white; }
.want-form-head { display: flex; justify-content: space-between; align-items: center; }
.want-form h2 { margin: 0; font-size: 20px; }
.want-form label { display: block; min-width: 0; margin: 10px 0; color: #303954; font-size: 13px; font-weight: 600; }
.want-form input,.want-form select,.want-form textarea { display: block; width: 100%; margin-top: 5px; padding: 9px; border: 1px solid #d8dfed; border-radius: 7px; font: inherit; color: var(--ink); background: #fff; }
.want-form label small { display: block; color: #555e70; font-size: 11px; font-weight: 400; margin-top: 4px; }
.want-form-grid { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 10px; }
.want-overlay { justify-content: center; }
.want-offer { align-self: center; max-height: calc(100dvh - 30px); overflow: auto; width: min(520px,calc(100vw - 26px)); }
.want-error, .want-success { padding: 8px 12px; margin: 9px 0; border-radius: 8px; font-size: 13px; }
.want-error { background: #fce6e3; color: #8b3129; }
.want-success { background: #eaf0d7; color: #3c5327; }
.want-more { display: flex; margin: 17px auto 0; }
@media (max-width: 560px) {
  .want-hero { align-items: flex-start; flex-direction: column; gap: 14px; }
  .want-toolbar > div button { padding: 8px; }
}
</style>
