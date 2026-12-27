<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import {
  ArrowLeft, ArrowRight, Bell, BookOpen, Bot, Check, ChevronDown, Eye,
  Compass, Dumbbell, Heart, LampDesk, LayoutDashboard, MapPin, Menu,
  MessageCircle, Monitor, PackageCheck, Pencil, Plus, Search, Settings2,
  ShoppingBag, ShoppingCart, Sparkles, Store, Tag, Trash2, X,
} from 'lucide-vue-next'
import PublicPages from './PublicPages.vue'
import ProductPhotoPicker from './ProductPhotoPicker.vue'
import OrderDetails from './OrderDetails.vue'
import MessageCenter from './MessageCenter.vue'
import WantBoard from './WantBoard.vue'
import SchoolCampusFields from './SchoolCampusFields.vue'
import { defaultCampus, updateSchools } from './schools'
import { campusPhoto, categories as categoryPresets, currentUser as initialUser } from './mock'
import { api, assetUrl, setToken } from './api'
import { mapProduct, mapCart, mapOrder } from './marketAdapters'

const savedSession = (() => {
  try { return JSON.parse(localStorage.getItem('campus-session') || 'null') }
  catch { return null }
})()
const currentUser = reactive({
  ...initialUser,
  ...savedSession,
  school: savedSession?.school || initialUser.school,
  campus: savedSession?.campus || defaultCampus(savedSession?.school || initialUser.school),
})
const isLoggedIn = ref(Boolean(localStorage.getItem('campus-token')))
const showLanding = ref(true)
const showTradeGuide = ref(false)
watch([showLanding, showTradeGuide], () => window.scrollTo(0, 0), { flush: 'post' })
const isLoggingIn = ref(false)
const isMutating = ref(false)
const connectionError = ref('')
const loginError = ref('')
const accessCodeRequired = ref(false)
const loginForm = ref({
  school: currentUser.school, campus: currentUser.campus,
  name: savedSession?.name || '', studentId: '', accessCode: '',
})
const activePage = ref('home')
watch(activePage, () => window.scrollTo(0, 0), { flush: 'post' })
const searchQuery = ref('')
const selectedCategory = ref('全部商品')
const sortBy = ref('推荐排序')
const showCart = ref(false)
const showMobileNav = ref(false)
const showPublish = ref(false)
const showProduct = ref(null)
const showProfileEdit = ref(false)
const showSchoolPicker = ref(false)
const schoolDraft = ref({ school: '', campus: '' })
const schoolError = ref('')
const toast = ref('')
const profileError = ref('')
const profileForm = ref({ name: '', school: '', campus: '', major: '', grade: '', bio: '' })
const favorites = ref(new Set())
const cart = ref([])
const orders = ref([])
const inventory = ref([])
const catalog = ref([])
const categories = ref([...categoryPresets])
const orderStatus = ref('all')
const orderRole = ref('buyer')
const selectedOrder = ref(null)
const chatInitialId = ref(null)
const chatOrderId = ref(null)
const chatFilter = ref('all')
const unreadMessages = ref(0)
const unreadWants = ref(0)
const orderTabs = [
  { id: 'all', label: '全部订单' },
  { id: 'ready', label: '待取货' },
  { id: 'done', label: '交易完成' },
  { id: 'refund', label: '售后/退款' },
]
const orderGroups = computed(() => ({
  all: orders.value,
  ready: orders.value.filter(order => order.statusType === 'ready'),
  done: orders.value.filter(order => order.statusType === 'done'),
  refund: orders.value.filter(order => ['refund', 'refunded'].includes(order.statusType)),
}))
const filteredOrders = computed(() => orderGroups.value[orderStatus.value])
watch(selectedOrder, () => window.scrollTo(0, 0), { flush: 'post' })
const inventoryStatus = ref('all')
const inventoryTabs = [
  { id: 'all', label: '全部' }, { id: 'selling', label: '在售' },
  { id: 'sold', label: '已售罄' }, { id: 'off', label: '已下架' },
]
const inventoryGroups = computed(() => ({
  all: inventory.value,
  selling: inventory.value.filter(item => ['在售', '低库存'].includes(item.status)),
  sold: inventory.value.filter(item => item.status === '已售罄'),
  off: inventory.value.filter(item => item.status === '已下架'),
}))
const filteredInventory = computed(() => inventoryGroups.value[inventoryStatus.value])
const campusProducts = computed(() => catalog.value.filter(product =>
  product.school === currentUser.school && product.campus === currentUser.campus,
))
const publishPhotos = ref([])
const isPreparingPhotos = ref(false)
const publishError = ref('')
const detailPhoto = ref(0)
watch(showProduct, () => { detailPhoto.value = 0 })
const emptyPublishForm = () => ({
  title: '', category: '数码电子', price: '', condition: '9成新', description: '',
  defects: '', accessories: '', tradeLocation: '',
})
const publishForm = ref(emptyPublishForm())
let toastTimer
let catalogRequest = 0
const navItems = [
  { id: 'home', label: '发现好物', icon: LayoutDashboard },
  { id: 'wants', label: '校园求购', icon: Compass },
  { id: 'orders', label: '我的订单', icon: PackageCheck },
  { id: 'inventory', label: '我的闲置', icon: Store },
  { id: 'messages', label: '消息中心', icon: MessageCircle },
]
const categoryIconMap = { Monitor, BookOpen, LampDesk, ShoppingBag, Dumbbell, Sparkles }
const filteredProducts = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  const result = campusProducts.value.filter(product =>
    (selectedCategory.value === '全部商品' || product.category === selectedCategory.value)
    && (!query || [product.title, product.category, product.seller].some(value => value.toLowerCase().includes(query))),
  )
  if (sortBy.value === '价格最低') return [...result].sort((a, b) => a.price - b.price)
  if (sortBy.value === '价格最高') return [...result].sort((a, b) => b.price - a.price)
  return result
})
const cartCount = computed(() => cart.value.reduce((total, item) => total + item.quantity, 0))
const cartTotal = computed(() => cart.value.reduce((total, item) => total + item.price * item.quantity, 0))
const formatMoney = amount => `¥${Number(amount).toLocaleString('zh-CN')}`
const isFavorite = id => favorites.value.has(id)

function notify(message) {
  toast.value = message
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => { toast.value = '' }, 3200)
}
function persistSession() {
  localStorage.setItem('campus-session', JSON.stringify(currentUser))
}
function applyProfile(profile) {
  Object.assign(currentUser, profile, {
    nickname: `${profile.name}同学`,
    avatar: assetUrl(profile.avatarUrl) || initialUser.avatar,
    major: profile.major || '', grade: profile.grade || '', bio: profile.bio || '',
  })
  persistSession()
}
function profilePayload(changes = {}) {
  return {
    name: currentUser.name, school: currentUser.school, campus: currentUser.campus,
    major: currentUser.major || '', grade: currentUser.grade || '', bio: currentUser.bio || '',
    ...changes,
  }
}
function clearSession() {
  setToken(null)
  localStorage.removeItem('campus-session')
  isLoggedIn.value = false
  cart.value = []
  orders.value = []
  inventory.value = []
  favorites.value = new Set()
  unreadMessages.value = 0
  unreadWants.value = 0
  chatInitialId.value = null
  orderRole.value = 'buyer'
  orderStatus.value = 'all'
  selectedOrder.value = null
  showProduct.value = null
  showCart.value = false
  showPublish.value = false
  publishPhotos.value = []
}
async function perform(action) {
  if (isMutating.value) return
  isMutating.value = true
  try { await action() }
  catch (error) {
    if (error.status === 401) clearSession()
    notify(error.message)
  } finally { isMutating.value = false }
}
async function loadCatalog() {
  const requestId = ++catalogRequest
  const params = { school: currentUser.school, campus: currentUser.campus, size: '50' }
  const records = []
  let page = 1
  let total
  do {
    const result = await api.getProducts({ ...params, page: String(page) })
    if (requestId !== catalogRequest) return
    records.push(...result.records)
    total = result.total
    if (!result.records.length) break
    page++
  } while (records.length < total)
  catalog.value = records.map(mapProduct)
}
async function loadOrders() {
  const role = orderRole.value
  const result = await api.getOrders(role)
  if (role === orderRole.value) orders.value = result.map(mapOrder)
}
async function loadPrivate() {
  const [cartItems, ownProducts, favoriteItems] = await Promise.all([
    api.getCart(), api.getInventory(), api.getFavorites(), loadOrders(),
  ])
  cart.value = cartItems.map(mapCart)
  inventory.value = ownProducts.map(mapProduct)
  favorites.value = new Set(favoriteItems.map(item => item.productId))
  currentUser.sold = inventory.value.reduce((total, item) => total + item.sold, 0)
  currentUser.saved = favoriteItems.length
  await Promise.all([loadMessageBadge(), loadWantBadge()])
}
async function loadMessageBadge() {
  if (!isLoggedIn.value) return
  const list = await api.getConversations()
  if (isLoggedIn.value) unreadMessages.value = list.reduce((sum, c) => sum + c.unread, 0)
}
async function loadWantBadge() {
  if (!isLoggedIn.value) return
  const count = await api.getWantUnread()
  if (isLoggedIn.value) unreadWants.value = count
}
function refreshWantBadge() { loadWantBadge().catch(() => {}) }
let messageTimer
onMounted(() => { messageTimer = setInterval(() => {
  if (isLoggedIn.value && !showLanding.value) {
    loadMessageBadge().catch(() => {})
    refreshWantBadge()
  }
}, 10000) })
onUnmounted(() => clearInterval(messageTimer))
async function openChat(product, kind = 'MERCHANT', orderId = null) {
  if (kind === 'MERCHANT' && Number(product?.sellerId) === Number(currentUser.id)) {
    navigate('messages')
    notify('这是你发布的商品，在消息中心查看并回复买家咨询')
    return
  }
  await perform(async () => {
    const conversation = await api.openConversation({ kind, productId: product?.id || null })
    navigate('messages')
    chatInitialId.value = conversation.id
    chatOrderId.value = orderId
    await loadMessageBadge()
  })
}
async function bootstrap() {
  connectionError.value = ''
  try {
    const [serverCategories, schools, authConfig] = await Promise.all([api.getCategories(), api.getSchools(), api.getAuthConfig()])
    accessCodeRequired.value = authConfig.accessCodeRequired
    categories.value = serverCategories.map(category => ({
      ...category, icon: categoryPresets.find(item => item.name === category.name)?.icon || 'Sparkles',
    }))
    updateSchools(schools)
    if (isLoggedIn.value) {
      try { applyProfile(await api.getProfile()) }
      catch (error) {
        if (error.status !== 401) throw error
        clearSession()
      }
    }
    await loadCatalog()
    if (isLoggedIn.value) await loadPrivate()
  } catch (error) { connectionError.value = error.message }
}
onMounted(bootstrap)
async function toggleFavorite(product) {
  await perform(async () => {
    const alreadySaved = isFavorite(product.id)
    if (alreadySaved) await api.removeFavorite(product.id)
    else await api.addFavorite(product.id)
    const next = new Set(favorites.value)
    if (alreadySaved) next.delete(product.id)
    else next.add(product.id)
    favorites.value = next
    await loadCatalog()
    notify(alreadySaved ? '已取消收藏' : '已收藏这件好物')
  })
}
function openProfileEdit() {
  profileForm.value = profilePayload()
  profileError.value = ''
  showProfileEdit.value = true
}
async function saveProfile() {
  const form = profileForm.value
  if (![form.name, form.school, form.campus, form.major, form.grade].every(value => value?.trim())) {
    profileError.value = '请完整填写姓名、学校、校区、专业和年级'
    return
  }
  await perform(async () => {
    applyProfile(await api.updateProfile(form))
    showProfileEdit.value = false
    await loadCatalog()
    notify('个人资料已保存')
  })
}
async function handleLogin() {
  if (isLoggingIn.value) return
  loginError.value = ''
  const form = Object.fromEntries(Object.entries(loginForm.value).map(([key, value]) => [key, value.trim()]))
  if (!form.school || !form.campus || !form.name || !/^\d{6,20}$/.test(form.studentId)) {
    loginError.value = '请填写学校、校区、姓名和 6–20 位数字学号'
    return
  }
  if (accessCodeRequired.value && !/^[a-fA-F0-9]{48}$/.test(form.accessCode)) {
    loginError.value = '请输入试用管理员发给你的 48 位访问码'
    return
  }
  isLoggingIn.value = true
  try {
    await api.login({ ...form, accessCode: accessCodeRequired.value ? form.accessCode : undefined })
    loginForm.value.accessCode = ''
    applyProfile(await api.getProfile())
    isLoggedIn.value = true
    await Promise.all([loadPrivate(), loadCatalog()])
    showLanding.value = false
    connectionError.value = ''
  } catch (error) { loginError.value = error.message }
  finally { isLoggingIn.value = false }
}
function openSchoolPicker() {
  if (accessCodeRequired.value) {
    notify('试用期间，学校和校区由名单确定')
    return
  }
  schoolDraft.value = { school: currentUser.school, campus: currentUser.campus }
  schoolError.value = ''
  showMobileNav.value = false
  showSchoolPicker.value = true
}
async function saveSchoolCampus() {
  const school = schoolDraft.value.school.trim()
  const campus = schoolDraft.value.campus.trim()
  if (!school || !campus) {
    schoolError.value = '请选择或填写学校和校区'
    return
  }
  await perform(async () => {
    applyProfile(await api.updateProfile(profilePayload({ school, campus })))
    Object.assign(loginForm.value, { school, campus })
    selectedCategory.value = '全部商品'
    searchQuery.value = ''
    showSchoolPicker.value = false
    await loadCatalog()
    notify('学校和校区已保存')
  })
}
function logout() {
  clearSession()
  showLanding.value = true
  showTradeGuide.value = false
  showMobileNav.value = false
  loginForm.value = { school: currentUser.school, campus: currentUser.campus, name: '', studentId: '', accessCode: '' }
}
function enterPlatform() {
  showLanding.value = false
  showTradeGuide.value = false
}
function browseMarket(category = '全部商品') {
  navigate('home')
  searchQuery.value = ''
  chooseCategory(category)
  enterPlatform()
}
async function openFeaturedProduct(product) {
  browseMarket(product.category)
  await openProduct(product)
}
async function openProduct(product) {
  try { showProduct.value = mapProduct(await api.getProduct(product.id)) }
  catch (error) { notify(error.message) }
}
function openLanding() {
  showLanding.value = true
  showTradeGuide.value = false
  showProduct.value = null
  showCart.value = false
  showMobileNav.value = false
  selectedOrder.value = null
}
function openTradeGuide() {
  showLanding.value = true
  showTradeGuide.value = true
}
function navigate(page) {
  activePage.value = page
  chatInitialId.value = null
  chatOrderId.value = null
  chatFilter.value = 'all'
  showProduct.value = null
  showCart.value = false
  showMobileNav.value = false
  selectedOrder.value = null
}
function enterWants() {
  navigate('wants')
  enterPlatform()
}
function openWantConversation(id) {
  navigate('messages')
  chatInitialId.value = id
  chatFilter.value = 'MERCHANT'
}
function openMerchantInbox() {
  navigate('messages')
  chatFilter.value = 'MERCHANT'
}
async function openSupportOrder(id) {
  await perform(async () => {
    const order = mapOrder(await api.getOrder(id))
    navigate('orders')
    orderRole.value = order.buyerId === currentUser.id ? 'buyer' : 'seller'
    orderStatus.value = 'all'
    selectedOrder.value = order
    await loadOrders()
  })
}
function publishFromWant() {
  navigate('home')
  showPublish.value = true
}
function chooseCategory(category) {
  selectedCategory.value = category
  activePage.value = 'home'
}
async function addToCart(product) {
  await perform(async () => {
    await api.addCart({ productId: product.id, quantity: 1 })
    cart.value = (await api.getCart()).map(mapCart)
    notify('已加入购物车')
  })
}
async function updateQuantity(item, delta) {
  if (item.quantity + delta <= 0) return removeFromCart(item.id)
  await perform(async () => {
    await api.updateCart(item.cartId, item.quantity + delta)
    cart.value = (await api.getCart()).map(mapCart)
  })
}
async function removeFromCart(id) {
  const item = cart.value.find(entry => entry.id === id)
  if (!item) return
  await perform(async () => {
    await api.removeCart(item.cartId)
    cart.value = cart.value.filter(entry => entry.id !== id)
    notify('已移出购物车')
  })
}
async function checkout() {
  if (!cart.value.length) return notify('购物车还是空的')
  await perform(async () => {
    await api.createOrder({ cartItemIds: cart.value.map(item => item.cartId) })
    orderRole.value = 'buyer'
    orderStatus.value = 'all'
    selectedOrder.value = null
    showCart.value = false
    activePage.value = 'orders'
    await Promise.all([loadPrivate(), loadCatalog()])
    notify('订单已保存，请与卖家确认取货')
  })
}
async function publishProduct() {
  if (isPreparingPhotos.value) return
  publishError.value = ''
  const form = { ...publishForm.value }
  const price = Number(form.price)
  if (!form.title.trim() || !Number.isFinite(price) || price <= 0) {
    publishError.value = '请填写商品名称和大于 0 的价格'
    return
  }
  if (!publishPhotos.value.length) {
    publishError.value = '请至少添加一张商品照片'
    return
  }
  const category = categories.value.find(item => item.name === form.category)
  if (!category?.id) return notify('商品分类尚未加载，请稍后重试')
  await perform(async () => {
    const urls = []
    for (const photo of publishPhotos.value) {
      if (!photo.uploadedUrl) photo.uploadedUrl = (await api.uploadPhoto(photo)).url
      urls.push(photo.uploadedUrl)
    }
    await api.createProduct({
      categoryId: category.id, title: form.title.trim(), description: form.description.trim() || '暂无描述',
      price, originalPrice: price, conditionLevel: form.condition, campus: currentUser.campus,
      tradeLocation: form.tradeLocation.trim() || '校内自提', stock: 1, imageUrls: urls,
      defects: form.defects.trim(), accessories: form.accessories.trim(),
    })
    publishForm.value = emptyPublishForm()
    publishPhotos.value = []
    inventoryStatus.value = 'all'
    showPublish.value = false
    activePage.value = 'inventory'
    await Promise.all([loadPrivate(), loadCatalog()])
    notify('商品和照片已保存')
  })
}
async function toggleInventory(product) {
  await perform(async () => {
    const status = product.serverStatus === 'ON_SALE' ? 'OFF_SHELF' : 'ON_SALE'
    await api.setProductStatus(product.id, status)
    await Promise.all([loadPrivate(), loadCatalog()])
    notify(status === 'ON_SALE' ? '商品已上架' : '商品已下架')
  })
}
async function openOrderDetails(order) {
  await perform(async () => { selectedOrder.value = mapOrder(await api.getOrder(order.id)) })
}
function inviteForOrder(item) {
  const order = selectedOrder.value
  if (order && item) openChat({ id: item.id, sellerId: order.sellerId }, 'MERCHANT', order.id)
}
async function remindOrder(order) {
  await perform(async () => {
    await api.orderAction(order.id, 'remind')
    await loadOrders()
    notify('提醒已记录，卖家可在订单中查看')
  })
}
async function changeOrderRole() {
  selectedOrder.value = null
  orderStatus.value = 'all'
  await perform(loadOrders)
}
async function orderAction(action, payload) {
  await perform(async () => {
    const order = await api.orderAction(selectedOrder.value.id, action, payload)
    selectedOrder.value = mapOrder(order)
    await Promise.all([loadPrivate(), loadCatalog()])
    notify('订单状态已更新')
  })
}
</script>

<template>
  <div v-if="connectionError" class="service-banner" role="alert">
    <span>{{ connectionError }}</span><button type="button" @click="bootstrap">重新连接</button>
  </div>
  <PublicPages
    v-if="showLanding"
    :guide="showTradeGuide"
    :logged-in="isLoggedIn"
    :listings="campusProducts"
    @home="openLanding"
    @guide="openTradeGuide"
    @market="browseMarket"
    @wants="enterWants"
    @product="openFeaturedProduct"
  />

  <main v-else-if="!isLoggedIn" class="entry-screen">
    <div class="entry-shell">
      <div class="entry-photo">
        <img :src="campusPhoto" alt="" />
        <div class="entry-photo-caption"><span>拾光集</span><p>校园二手市集</p></div>
      </div>
      <div class="entry-panel">
        <button class="plain-link entry-back" type="button" @click="openLanding"><ArrowLeft :size="16" /> 返回首页</button>
        <h1>登录拾光集</h1>
        <p>选择学校和校区，再填写姓名与学号。</p>
        <form class="entry-form" @submit.prevent="handleLogin">
          <SchoolCampusFields v-model="loginForm" />
          <label>姓名<input v-model="loginForm.name" autocomplete="name" placeholder="请输入姓名" /></label>
          <label>学号<input v-model="loginForm.studentId" inputmode="numeric" autocomplete="username" maxlength="20" placeholder="请输入 6–20 位数字学号" /></label>
          <label v-if="accessCodeRequired">试用访问码<input v-model="loginForm.accessCode" type="password" maxlength="48" autocomplete="current-password" placeholder="向试用管理员领取" required /></label>
          <p v-if="loginError" class="login-error" role="alert">{{ loginError }}</p>
          <button class="market-cta" type="submit" :disabled="isLoggingIn">{{ isLoggingIn ? '正在进入…' : '登录并进入市集' }} <ArrowRight :size="18" /></button>
        </form>
        <p class="entry-note">{{ accessCodeRequired ? '请使用试用名单上的信息和个人访问码登录。' : '当前支持校园身份信息登录，学校统一认证待接入。' }}</p>
      </div>
    </div>
  </main>

  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand" @click="navigate('home')">
        <div class="brand-mark"><span></span><span></span><span></span></div>
        <div><strong>拾光集</strong><small>校园闲置循环平台</small></div>
      </div>

      <button
        class="campus-pill campus-selector"
        type="button"
        :aria-label="'选择学校和校区，当前为' + currentUser.school + '，' + currentUser.campus"
        :title="currentUser.school + ' · ' + currentUser.campus"
        @click="openSchoolPicker"
      ><span class="online-dot"></span><span class="campus-selection-text"><small>{{ currentUser.school }}</small><strong>{{ currentUser.campus }}</strong></span><ChevronDown :size="16" /></button>

      <nav class="main-nav" aria-label="主导航">
        <button v-for="item in navItems" :key="item.id" :class="['nav-item', { active: activePage === item.id }]" @click="navigate(item.id)">
          <component :is="item.icon" :size="18" stroke-width="1.8" />
          <span>{{ item.label }}</span>
          <span v-if="item.id === 'orders'" class="nav-count">{{ orders.length }}</span>
          <span v-if="item.id === 'wants' && unreadWants" class="nav-count" :aria-label="unreadWants + ' 条求购有新匹配'">{{ unreadWants }}</span>
          <span v-if="item.id === 'messages' && unreadMessages" class="nav-count">{{ unreadMessages }}</span>
        </button>
      </nav>

      <div class="side-label">分类浏览</div>
      <nav class="category-nav">
        <button :class="['category-link', { active: selectedCategory === '全部商品' && activePage === 'home' }]" @click="chooseCategory('全部商品')">
          <span class="category-icon all-icon"><Tag :size="15" /></span><span>全部商品</span><small>{{ campusProducts.length }}</small>
        </button>
        <button v-for="item in categories" :key="item.name" :class="['category-link', { active: selectedCategory === item.name && activePage === 'home' }]" @click="chooseCategory(item.name)">
          <span class="category-icon"><component :is="categoryIconMap[item.icon]" :size="15" /></span><span>{{ item.name }}</span><small>{{ campusProducts.filter(product => product.category === item.name).length }}</small>
        </button>
      </nav>

      <div class="sidebar-bottom">
        <button class="nav-item" @click="openChat(null, 'SUPPORT')"><Bot :size="18" /><span>虚拟客服</span></button>
        <button class="nav-item setting-item" @click="logout"><Settings2 :size="18" /><span>退出登录</span></button>
        <div class="profile-mini" @click="navigate('profile')">
          <img :src="currentUser.avatar" alt="用户头像" /><div><strong>{{ currentUser.nickname }}</strong><small>{{ currentUser.school }}</small></div><ChevronDown :size="15" />
        </div>
      </div>
    </aside>

    <main class="main-content" :class="{ 'messages-main': activePage === 'messages' }">
      <header class="topbar">
        <div class="topbar-left"><button class="mobile-menu" aria-label="打开菜单" @click="showMobileNav = true"><Menu :size="21" /></button><button class="public-home-button" @click="openLanding"><span>←</span> 首页</button><div class="breadcrumb"><span>首页</span><ArrowRight :size="14" /><strong>{{ activePage === 'home' ? '发现好物' : activePage === 'orders' ? '我的订单' : activePage === 'inventory' ? '我的闲置' : activePage === 'messages' ? '消息与客服' : activePage === 'wants' ? '校园求购' : '个人中心' }}</strong></div></div>
        <div class="top-actions">
          <div class="global-search"><Search :size="17" /><input v-model="searchQuery" placeholder="搜索你想要的校园好物..." @keyup.enter="activePage = 'home'" /><kbd>⌘ K</kbd></div>
          <button class="icon-button notification-button" :aria-label="'消息' + (unreadMessages ? '，' + unreadMessages + ' 条未读' : '')" @click="navigate('messages')"><Bell :size="19" /><i v-if="unreadMessages"></i></button>
          <button class="user-chip" @click="navigate('profile')"><img :src="currentUser.avatar" alt="用户头像" /><span>{{ currentUser.nickname }}</span><ChevronDown :size="14" /></button>
        </div>
      </header>

      <section v-if="activePage === 'home'" class="page-section home-page">
        <div class="welcome-row">
          <div class="welcome-copy">
            <h1>发现好物</h1>
            <p class="subcopy">浏览校园闲置，按分类或价格找你需要的东西。</p>
          </div>
          <button class="primary-button" @click="showPublish = true"><Plus :size="18" /> 发布闲置</button>
        </div>

        <div class="home-toolbar">
          <div class="category-strip"><button :class="['category-chip', { active: selectedCategory === '全部商品' }]" @click="chooseCategory('全部商品')">全部商品</button><button v-for="item in categories" :key="item.name" :class="['category-chip', { active: selectedCategory === item.name }]" @click="chooseCategory(item.name)">{{ item.name }}</button></div>
          <label class="sort-control"><span>排序</span><select v-model="sortBy"><option>推荐排序</option><option>最新发布</option><option>价格最低</option><option>价格最高</option></select><ChevronDown :size="14" /></label>
        </div>

        <div class="catalog-summary"><span>{{ filteredProducts.length }} 件商品</span><span>{{ currentUser.school }} · {{ currentUser.campus }}</span></div>
        <div class="product-grid">
          <article v-for="product in filteredProducts" :key="product.id" class="product-card" @click="openProduct(product)">
            <div class="product-image" :style="{ backgroundColor: product.accent }"><img :src="product.image" :alt="product.title" /><div class="product-tags"><span v-for="tag in product.tags" :key="tag">{{ tag }}</span></div><button :class="['like-button', { active: isFavorite(product.id) }]" aria-label="收藏" @click.stop="toggleFavorite(product)"><Heart :size="17" :fill="isFavorite(product.id) ? 'currentColor' : 'none'" /></button><span class="product-condition">{{ product.condition }}</span></div>
            <div class="product-info"><div class="product-meta"><span>{{ product.category }}</span><span><MapPin :size="12" /> {{ product.location.split(' · ')[1] }}</span></div><h3>{{ product.title }}</h3><div class="product-bottom"><div><strong>{{ formatMoney(product.price) }}</strong><del>{{ formatMoney(product.originalPrice) }}</del></div><div class="seller-avatar">{{ product.seller.slice(0, 1) }}</div></div></div>
            <div class="product-foot"><span><Heart :size="12" :fill="isFavorite(product.id) ? 'currentColor' : 'none'" /> {{ product.likes }} 人想要</span><span>{{ product.stock > 1 ? `剩余 ${product.stock} 件` : '仅剩 1 件' }}</span></div>
            <button class="product-contact-button" @click.stop="openChat(product)"><MessageCircle :size="14" /> {{ Number(product.sellerId) === Number(currentUser.id) ? '查看买家咨询' : '联系卖家' }}<ArrowRight :size="13" /></button>
          </article>
        </div>
        <div v-if="!filteredProducts.length" class="empty-state">
          <Search :size="28" />
          <template v-if="!campusProducts.length">
            <h3>当前学校和校区暂无在售商品</h3>
            <p>{{ currentUser.school }} · {{ currentUser.campus }}</p>
            <button class="outline-button" type="button" @click="openSchoolPicker">切换学校和校区</button>
          </template>
          <template v-else>
            <h3>没有找到匹配的好物</h3>
            <p>换个关键词试试，或者浏览全部商品。</p>
            <button class="outline-button" type="button" @click="searchQuery = ''; selectedCategory = '全部商品'">重置筛选</button>
          </template>
        </div>
      </section>

      <section v-else-if="activePage === 'orders'" class="page-section inner-page">
        <OrderDetails v-if="selectedOrder" :order="selectedOrder" :user-id="currentUser.id" :busy="isMutating" @action="orderAction" @invite="inviteForOrder" @back="selectedOrder = null" />
        <template v-else>
          <div class="page-title-row">
            <div><p class="eyebrow">交易记录</p><h1>我的订单</h1><p>查看每一次交换的进度与足迹。</p></div>
            <div class="order-summary">
              <select v-model="orderRole" aria-label="订单身份" @change="changeOrderRole"><option value="buyer">我买到的</option><option value="seller">我卖出的</option></select>
              <strong>{{ orders.length }}</strong><span>笔订单</span>
            </div>
          </div>
          <div class="tabs order-tabs" role="group" aria-label="订单状态">
            <button
              v-for="tab in orderTabs"
              :key="tab.id"
              type="button"
              :class="{ active: orderStatus === tab.id }"
              :aria-pressed="orderStatus === tab.id"
              @click="orderStatus = tab.id"
            >{{ tab.label }} <span>{{ orderGroups[tab.id].length }}</span></button>
          </div>
          <div class="order-list">
            <article v-for="order in filteredOrders" :key="order.id" class="order-card">
              <div class="order-header">
                <div><span class="order-id">订单号 {{ order.orderNo || order.id }}</span><span class="order-date">{{ order.createdAt }}</span></div>
                <span :class="['status-label', order.statusType]"><span></span>{{ order.status }}</span>
              </div>
              <div class="order-body">
                <div class="order-items">
                  <div v-for="item in order.items" :key="item.id" class="order-item">
                    <img :src="item.image" :alt="item.title" />
                    <div><strong>{{ item.title }}</strong><span>{{ item.condition }} · {{ item.seller }}</span><small>数量 × {{ item.quantity }}</small></div>
                  </div>
                </div>
                <div class="order-total"><span>订单合计</span><strong>{{ formatMoney(order.total) }}</strong></div>
              </div>
              <div class="order-footer">
                <span><MapPin :size="14" /> 校内当面交易</span>
                <div>
                  <button v-if="order.statusType === 'ready' && orderRole === 'buyer'" class="outline-button compact" type="button" :disabled="isMutating" @click="remindOrder(order)"><Bell :size="14" /> 提醒卖家</button>
                  <button class="text-button compact" type="button" :disabled="isMutating" @click="openOrderDetails(order)">查看详情 <ArrowRight :size="14" /></button>
                </div>
              </div>
            </article>
          </div>
          <div v-if="!filteredOrders.length" class="empty-state order-empty">
            <PackageCheck :size="30" />
            <h3>暂无{{ orderTabs.find(tab => tab.id === orderStatus).label }}记录</h3>
            <p>切换其他状态查看订单。</p>
            <button class="outline-button" type="button" @click="orderStatus = 'all'">查看全部订单</button>
          </div>
        </template>
      </section>

      <section v-else-if="activePage === 'inventory'" class="page-section inner-page">
        <div class="page-title-row"><div><p class="eyebrow">出售管理</p><h1>我的闲置</h1><p>管理你发布的商品，让它们找到新主人。</p></div><button class="primary-button" @click="showPublish = true"><Plus :size="18" /> 发布闲置</button></div>
        <div class="inventory-stats">
          <div><span>在售商品</span><strong>{{ inventoryGroups.selling.length }}</strong><small>含低库存商品</small></div>
          <div><span>累计浏览</span><strong>{{ inventory.reduce((total, item) => total + item.views, 0) }}</strong><small><Eye :size="13" /> 实际商品浏览</small></div>
          <div><span>累计卖出</span><strong>{{ inventory.reduce((total, item) => total + item.sold, 0) }}</strong><small><Check :size="13" /> 已完成交接</small></div>
          <div><span>已售罄</span><strong>{{ inventoryGroups.sold.length }}</strong><small>库存为零的商品</small></div>
        </div>
        <div class="inventory-toolbar">
          <div class="tabs inventory-tabs" role="group" aria-label="商品状态">
            <button
              v-for="tab in inventoryTabs"
              :key="tab.id"
              type="button"
              :class="{ active: inventoryStatus === tab.id }"
              :aria-pressed="inventoryStatus === tab.id"
              @click="inventoryStatus = tab.id"
            >{{ tab.label }} <span>{{ inventoryGroups[tab.id].length }}</span></button>
          </div>
        </div>
        <div class="inventory-table-wrap">
          <table class="inventory-table">
            <thead><tr><th>商品信息</th><th>价格</th><th>浏览量</th><th>已售</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="item in filteredInventory" :key="item.id">
                <td><div class="table-product"><img :src="item.image" :alt="item.title" /><div><strong>{{ item.title }}</strong><span>{{ item.category }} · {{ item.condition }}</span></div></div></td>
                <td><strong>{{ formatMoney(item.price) }}</strong></td>
                <td>{{ item.views }}</td>
                <td>{{ item.sold }}</td>
                <td><span :class="['inventory-status', item.status === '在售' ? 'selling' : item.status === '低库存' ? 'warning' : 'muted']"><i></i>{{ item.status }}</span></td>
                <td>
                  <button
                    v-if="!['已售罄', '已出售'].includes(item.status)"
                    class="table-action"
                    type="button"
                    @click="toggleInventory(item)"
                  >{{ ['在售', '低库存'].includes(item.status) ? '下架' : '上架' }}</button>
                  <span v-else>已售罄</span>
                </td>
              </tr>
              <tr v-if="!filteredInventory.length">
                <td colspan="6" class="inventory-empty">
                  <PackageCheck :size="28" />
                  <strong>暂无{{ inventoryTabs.find(tab => tab.id === inventoryStatus).label }}商品</strong>
                  <p>切换其他状态，或发布一件新的闲置。</p>
                  <button class="outline-button" type="button" @click="inventoryStatus = 'all'">查看全部商品</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-else-if="activePage === 'wants'" class="page-section inner-page">
        <WantBoard :school="currentUser.school" :campus="currentUser.campus" :categories="categories" :inventory="inventory" :unread="unreadWants"
          @product="openProduct" @conversation="openWantConversation" @refresh-unread="refreshWantBadge" @publish-product="publishFromWant" @inbox="openMerchantInbox" />
      </section>

      <MessageCenter v-else-if="activePage === 'messages'" :key="chatInitialId || 'inbox'"
          :initial-id="chatInitialId" :initial-order-id="chatOrderId"
          :initial-filter="chatFilter" :user-id="currentUser.id" @navigate="navigate" @contact="openChat" @order="openSupportOrder" />

      <section v-else class="page-section inner-page profile-page">
        <div class="profile-cover"><div class="cover-shape shape-a"></div><div class="cover-shape shape-b"></div><div class="profile-main"><img :src="currentUser.avatar" alt="用户头像" /><div><h1>{{ currentUser.nickname }}</h1><p><MapPin :size="15" /> {{ currentUser.school }} · {{ currentUser.campus }} · {{ currentUser.major || '专业未填写' }} · {{ currentUser.grade || '年级未填写' }}</p><small class="profile-bio">{{ currentUser.bio || '让闲置物品继续在校园里发光。' }}</small></div></div><button class="outline-button light" @click="openProfileEdit"><Pencil :size="15" /> 编辑资料</button></div>
        <div class="profile-columns">
          <div class="profile-content">
            <div class="section-heading small"><h2>最近订单</h2><button class="text-button compact" type="button" @click="navigate('orders')">查看全部 <ArrowRight :size="14" /></button></div>
            <div class="activity-list">
              <div v-for="order in orders.slice(0, 3)" :key="order.id">
                <div class="activity-icon green"><PackageCheck :size="17" /></div>
                <div><strong>{{ order.status }}</strong><p>{{ order.items.map(item => item.title).join('、') }} · {{ order.createdAt }}</p></div>
              </div>
              <p v-if="!orders.length">暂时没有订单记录。</p>
            </div>
          </div>
          <aside class="profile-aside">
            <div class="profile-numbers">
              <div><strong>{{ currentUser.sold }}</strong><span>已卖出</span></div>
              <div><strong>{{ favorites.size }}</strong><span>我的收藏</span></div>
              <div><strong>{{ orders.length }}</strong><span>订单</span></div>
            </div>
          </aside>
        </div>
      </section>
    </main>

    <button v-if="activePage !== 'messages'" class="floating-cart" @click="showCart = true"><ShoppingCart :size="19" /><span>购物车</span><b>{{ cartCount }}</b></button>

    <div v-if="showMobileNav" class="mobile-nav-overlay" @click.self="showMobileNav = false"><aside class="mobile-nav-drawer"><div class="mobile-nav-head"><div class="brand"><div class="brand-mark"><span></span><span></span><span></span></div><div><strong>拾光集</strong><small>校园闲置循环平台</small></div></div><button class="icon-button" @click="showMobileNav = false"><X :size="19" /></button></div><button class="campus-pill campus-selector" type="button" :aria-label="'选择学校和校区，当前为' + currentUser.school + '，' + currentUser.campus" @click="openSchoolPicker"><span class="online-dot"></span><span class="campus-selection-text"><small>{{ currentUser.school }}</small><strong>{{ currentUser.campus }}</strong></span><ChevronDown :size="16" /></button><nav class="main-nav"><button v-for="item in navItems" :key="item.id" class="nav-item" :class="{ active: activePage === item.id }" @click="navigate(item.id)"><component :is="item.icon" :size="18" /><span>{{ item.label }}</span><span v-if="item.id === 'wants' && unreadWants" class="nav-count">{{ unreadWants }}</span><span v-if="item.id === 'messages' && unreadMessages" class="nav-count">{{ unreadMessages }}</span></button></nav><div class="side-label">分类浏览</div><nav class="category-nav"><button class="category-link" @click="chooseCategory('全部商品'); showMobileNav = false"><span class="category-icon all-icon"><Tag :size="15" /></span><span>全部商品</span></button><button v-for="item in categories" :key="item.name" class="category-link" @click="chooseCategory(item.name); showMobileNav = false"><span class="category-icon"><component :is="categoryIconMap[item.icon]" :size="15" /></span><span>{{ item.name }}</span></button></nav></aside></div>

    <div v-if="showCart" class="overlay" @click.self="showCart = false"><aside class="cart-drawer"><div class="drawer-header"><div><p class="eyebrow">准备好了吗</p><h2>购物车 <span>{{ cartCount }} 件</span></h2></div><button class="icon-button" @click="showCart = false"><X :size="19" /></button></div><div v-if="cart.length" class="cart-items"><div v-for="item in cart" :key="item.id" class="cart-item"><img :src="item.image" :alt="item.title" /><div class="cart-item-info"><strong>{{ item.title }}</strong><span>{{ item.condition }} · {{ item.location }}</span><div class="cart-item-bottom"><b>{{ formatMoney(item.price) }}</b><div class="quantity"><button @click="updateQuantity(item, -1)">−</button><span>{{ item.quantity }}</span><button @click="updateQuantity(item, 1)">+</button></div></div></div><button class="remove-button" @click="removeFromCart(item.id)"><Trash2 :size="15" /></button></div></div><div v-else class="drawer-empty"><ShoppingCart :size="30" /><h3>购物车还是空的</h3><p>去发现一些刚刚好的好物吧。</p><button class="primary-button" @click="showCart = false">去逛逛</button></div><div v-if="cart.length" class="checkout-box"><div><span>商品小计</span><strong>{{ formatMoney(cartTotal) }}</strong></div><div><span>校内配送</span><span class="free">当面交易 · 免费</span></div><div class="checkout-total"><span>合计</span><strong>{{ formatMoney(cartTotal) }}</strong></div><button class="primary-button checkout-button" :disabled="isMutating" @click="checkout">去结算 <ArrowRight :size="17" /></button><p><MapPin :size="13" /> 校内当面交易，请先验货再交接</p></div></aside></div>

    <div v-if="showProduct" class="overlay" @click.self="showProduct = null" @keydown.esc="showProduct = null">
      <div class="product-modal listing-detail" role="dialog" aria-modal="true" aria-labelledby="listing-title">
        <button class="modal-close icon-button" type="button" aria-label="关闭商品详情" @click="showProduct = null"><X :size="19" /></button>
        <div class="product-gallery">
        <div class="modal-image" :style="{ backgroundColor: showProduct.accent }"><img :src="showProduct.images?.[detailPhoto] || showProduct.image" :alt="showProduct.title" /></div>
        <div v-if="showProduct.images?.length > 1" class="product-gallery-thumbnails" aria-label="商品照片">
          <button v-for="(photo, index) in showProduct.images" :key="index" type="button" :aria-label="'查看第 ' + (index + 1) + ' 张照片'" :aria-pressed="detailPhoto === index" @click="detailPhoto = index">
            <img :src="photo" alt="" />
          </button>
        </div>
        </div>
        <div class="modal-content">
          <div class="product-meta"><span>{{ showProduct.category }}</span><span>还剩 {{ showProduct.stock }} 件</span></div>
          <h2 id="listing-title">{{ showProduct.title }}</h2>
          <div class="modal-price"><strong>{{ formatMoney(showProduct.price) }}</strong><del v-if="showProduct.originalPrice > showProduct.price">{{ formatMoney(showProduct.originalPrice) }}</del></div>
          <dl class="listing-facts">
            <div><dt>成色</dt><dd>{{ showProduct.condition }}</dd></div>
            <div><dt>交接地点</dt><dd>{{ showProduct.location }}</dd></div>
            <div><dt>外观瑕疵</dt><dd>{{ showProduct.defects || '见卖家描述，建议联系确认' }}</dd></div>
            <div><dt>随附配件</dt><dd>{{ showProduct.accessories || '见卖家描述，建议联系确认' }}</dd></div>
          </dl>
          <section class="listing-description"><h3>卖家描述</h3><p>{{ showProduct.description }}</p></section>
          <div class="seller-row"><div class="seller-avatar large" aria-hidden="true">{{ showProduct.seller.slice(0, 1) }}</div><div><strong>{{ showProduct.seller }}</strong><span><MapPin :size="12" /> {{ showProduct.school }}</span></div></div>
          <div class="listing-detail-actions">
            <button class="primary-button" @click="openChat(showProduct)"><MessageCircle :size="17" />{{ Number(showProduct.sellerId) === Number(currentUser.id) ? '查看买家咨询' : '联系卖家' }}</button>
            <button v-if="Number(showProduct.sellerId) !== Number(currentUser.id)" class="outline-button" @click="addToCart(showProduct)"><ShoppingCart :size="17" /> 加入购物车</button>
            <button :class="['outline-button', 'favorite-button', { active: isFavorite(showProduct.id) }]" :aria-label="isFavorite(showProduct.id) ? '取消收藏' : '收藏商品'" @click="toggleFavorite(showProduct)"><Heart :size="17" :fill="isFavorite(showProduct.id) ? 'currentColor' : 'none'" /></button>
          </div>
          <button class="plain-link listing-support" @click="openChat(showProduct, 'SUPPORT')"><Bot :size="16" />问问虚拟客服</button>
        </div>
      </div>
    </div>

    <div v-if="showPublish" class="overlay" @click.self="!isPreparingPhotos && !isMutating && (showPublish = false)">
      <div class="publish-modal" role="dialog" aria-modal="true" aria-labelledby="publish-heading">
        <div class="drawer-header">
          <div><p class="eyebrow">分享一件好物</p><h2 id="publish-heading">发布闲置</h2></div>
          <button class="icon-button" type="button" aria-label="关闭发布闲置" :disabled="isPreparingPhotos || isMutating" @click="showPublish = false"><X :size="19" /></button>
        </div>
        <form @submit.prevent="publishProduct">
          <fieldset class="publish-fields" :disabled="isMutating">
          <ProductPhotoPicker v-model="publishPhotos" :disabled="isMutating" @busy="isPreparingPhotos = $event" />
          <label>商品名称<input v-model="publishForm.title" maxlength="80" placeholder="例如：九成新计算器" /></label>
          <div class="form-row">
            <label>分类<select v-model="publishForm.category"><option v-for="category in categories" :key="category.name">{{ category.name }}</option></select></label>
            <label>价格<input v-model="publishForm.price" type="number" min="0.01" step="0.01" placeholder="¥ 0.00" /></label>
          </div>
          <label>商品成色<select v-model="publishForm.condition"><option>全新</option><option>95新</option><option>9成新</option><option>8成新</option><option>功能正常</option></select></label>
          <label>校内交接地点<input v-model="publishForm.tradeLocation" maxlength="200" placeholder="例如 图书馆南门" /></label>
          <div class="form-row">
            <label>外观瑕疵<input v-model="publishForm.defects" maxlength="400" placeholder="例如 封面有折痕" /></label>
            <label>随附配件<input v-model="publishForm.accessories" maxlength="400" placeholder="例如 附原装充电线" /></label>
          </div>
          <label>描述信息<textarea v-model="publishForm.description" rows="3" maxlength="5000" placeholder="说明规格、使用情况和其他需要提前确认的信息"></textarea></label>
          <p v-if="publishError" class="photo-error" role="alert">{{ publishError }}</p>
          <button class="primary-button publish-button" type="submit" :disabled="isPreparingPhotos || isMutating"><Check :size="17" /> {{ isMutating ? '正在保存…' : isPreparingPhotos ? '正在处理照片…' : '发布商品' }}</button>
          </fieldset>
        </form>
      </div>
    </div>

    <div v-if="showProfileEdit" class="overlay" @click.self="showProfileEdit = false"><div class="publish-modal profile-edit-modal"><div class="drawer-header"><div><p class="eyebrow">个人身份</p><h2>编辑资料</h2></div><button class="icon-button" @click="showProfileEdit = false"><X :size="19" /></button></div><div class="edit-avatar-row"><img :src="currentUser.avatar" alt="当前头像" /><div><strong>{{ currentUser.nickname }}</strong><span>校园身份信息</span></div><button class="outline-button compact" type="button" @click="notify('头像上传将在学校认证接入后开放')">更换头像</button></div><form @submit.prevent="saveProfile"><label>姓名<input v-model="profileForm.name" :readonly="accessCodeRequired" autocomplete="name" placeholder="请输入姓名" /></label><p v-if="accessCodeRequired" class="entry-note">{{ profileForm.school }} · {{ profileForm.campus }}（试用名单）</p><SchoolCampusFields v-else v-model="profileForm" /><div class="form-row"><label>专业<input v-model="profileForm.major" placeholder="例如：软件工程" /></label><label>年级<select v-model="profileForm.grade"><option>大一</option><option>大二</option><option>大三</option><option>大四</option><option>研究生</option></select></label></div><label>个人介绍<textarea v-model="profileForm.bio" rows="3" maxlength="60" placeholder="介绍一下自己，方便同学认识你..."></textarea></label><p v-if="profileError" class="login-error">{{ profileError }}</p><button class="primary-button publish-button" type="submit"><Check :size="17" /> 保存资料</button></form></div></div>

    <div v-if="showSchoolPicker" class="overlay school-picker-overlay" @click.self="showSchoolPicker = false" @keydown.esc="showSchoolPicker = false">
      <section class="publish-modal school-picker-modal" role="dialog" aria-modal="true" aria-labelledby="school-picker-heading">
        <div class="drawer-header">
          <div><h2 id="school-picker-heading">选择学校和校区</h2><p class="school-picker-hint">查看对应校区的商品，发布时使用所选校区。</p></div>
          <button class="icon-button" type="button" aria-label="关闭学校和校区选择" @click="showSchoolPicker = false"><X :size="19" /></button>
        </div>
        <form @submit.prevent="saveSchoolCampus">
          <SchoolCampusFields v-model="schoolDraft" />
          <p v-if="schoolError" class="photo-error" role="alert">{{ schoolError }}</p>
          <div class="school-picker-actions">
            <button class="outline-button" type="button" @click="showSchoolPicker = false">取消</button>
            <button class="primary-button" type="submit">确认选择</button>
          </div>
        </form>
      </section>
    </div>
    <transition name="toast"><div v-if="toast" class="toast-message"><Check :size="16" /> {{ toast }}</div></transition>
  </div>
</template>

