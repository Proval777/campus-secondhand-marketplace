<script setup>
import {
  ArrowDown, ArrowLeft, ArrowRight, ArrowUpRight, BookOpen, Dumbbell, LampDesk,
  MapPin, Monitor, Recycle, Search, ShoppingBag, ShieldCheck, Tag, Sparkles, Armchair, GraduationCap,
} from 'lucide-vue-next'
import { computed } from 'vue'
import { campusPhoto, categories } from './mock'

const props = defineProps({ guide: Boolean, loggedIn: Boolean, listings: { type: Array, default: () => [] } })
const emit = defineEmits(['home', 'guide', 'market', 'product', 'wants'])
const categoryIcons = { Monitor, BookOpen, LampDesk, ShoppingBag, Dumbbell, Sparkles: Recycle }
const featured = computed(() => props.listings.slice(0, 4))
const campusLabel = computed(() => props.listings[0] ? `${props.listings[0].school} · ${props.listings[0].campus}` : '同校区的闲置好物')
const collections = [
  { icon: GraduationCap, title: '开学教材', detail: '课本、笔记、备考资料', category: '书籍教材', className: 'study' },
  { icon: Armchair, title: '宿舍好物', detail: '桌灯、收纳、日常小物', category: '生活用品', className: 'dorm' },
  { icon: Sparkles, title: '毕业转手', detail: '耳机、键盘、数码小物', category: '数码电子', className: 'season' },
]

const tradeSteps = [
  { icon: Search, title: '看看附近的闲置', description: '按分类和价格筛选，打开商品详情，核对成色、库存和取货位置。' },
  { icon: ShoppingBag, title: '收藏或下单', description: '可以把感兴趣的商品先收藏。选好后加入购物车，并在「我的订单」查看记录。' },
  { icon: MapPin, title: '在校内当面交接', description: '在聊天里发起面交邀约。对方确认后，约好的时间和地点会显示在关联订单中。见面时先验货，再确认取货。' },
]

const questions = [
  { title: '登录需要填写哪些信息？', answer: '请选择学校和校区，并填写姓名与学号。登录后可以发布闲置、收藏商品和管理订单。' },
  { title: '如何发布自己的闲置？', answer: '进入市集后点击「发布闲置」，填写物品名称、分类、成色、价格和描述。可以在「我的闲置」查看。' },
  { title: '当面交易需要注意什么？', answer: '选择校内公共地点，提前确认时间和商品情况。验货时检查功能、配件和外观，避免提前转账。' },
]

function scrollToListings() {
  document.getElementById('featured-listings')?.scrollIntoView({ block: 'start' })
}
</script>

<template>
  <div class="public-site">
    <header class="site-header site-container">
      <button class="site-brand" type="button" aria-label="拾光集首页" @click="emit('home')">
        <span class="site-mark"><Recycle :size="21" aria-hidden="true" /></span>
        <span><strong>拾光集</strong><small>校园二手市集</small></span>
      </button>
      <nav class="site-nav" aria-label="网站导航">
        <button type="button" :aria-current="guide ? undefined : 'page'" @click="emit('home')">首页</button>
        <button type="button" :aria-current="guide ? 'page' : undefined" @click="emit('guide')">交易指南</button>
      </nav>
      <button class="site-header-action" type="button" @click="emit('market')">
        {{ loggedIn ? '进入市集' : '登录' }} <ArrowUpRight :size="17" aria-hidden="true" />
      </button>
    </header>

    <main v-if="!guide" class="site-container">
      <section class="site-hero">
        <div class="site-hero-copy">
          <p class="site-hero-label"><MapPin :size="17" /> {{ campusLabel }}</p>
          <h1>同校好物，<br /><em>当面遇见。</em></h1>
          <p class="site-hero-description">课本换个主人，宿舍腾出空间。看看身边同学正在转让什么，聊好时间，在校园里安心交接。</p>
          <div class="site-hero-actions">
            <button class="market-cta" type="button" @click="emit('market')">逛逛同校好物 <ArrowRight :size="18" /></button>
            <button class="plain-link hero-link" type="button" @click="emit('guide')">了解校园交易 <ArrowUpRight :size="17" /></button>
          </div>
        </div>
        <figure class="site-hero-photo">
          <img :src="campusPhoto" alt="阳光照在图书馆的书架上" fetchpriority="high" />
        </figure>
      </section>

      <div class="site-category-row" aria-label="商品分类">
        <button type="button" @click="scrollToListings"><Tag :size="19" /> 全部分类 <ArrowDown :size="14" /></button>
        <button v-for="category in categories" :key="category.name" type="button" @click="emit('market', category.name)">
          <component :is="categoryIcons[category.icon]" :size="19" /> {{ category.name }}
        </button>
      </div>

      <section class="site-collections" aria-label="校园市集专题">
        <button v-for="item in collections" :key="item.title" :class="['site-collection', item.className]" @click="emit('market', item.category)">
          <span class="collection-title">{{item.title}}</span><span class="collection-detail">{{item.detail}}</span><component :is="item.icon" :size="62" stroke-width="1.25" aria-hidden="true"/><span class="collection-arrow"><ArrowUpRight :size="19" aria-hidden="true"/></span>
        </button>
      </section>

      <section id="featured-listings" class="site-listings" aria-labelledby="featured-title">
        <div class="site-section-header">
          <div><h2 id="featured-title">刚上架的好物</h2><p>看看同学最近发布了什么</p></div>
          <button class="plain-link" type="button" @click="emit('market')">浏览全部 <ArrowRight :size="17" /></button>
        </div>
        <div class="site-listing-grid">
          <button v-for="product in featured" :key="product.id" class="site-listing" type="button" @click="emit('product', product)">
            <div class="site-listing-image">
              <img :src="product.image" alt="" loading="lazy" />
              <span>{{ product.condition }}</span>
            </div>
            <div class="site-listing-data">
              <small>{{ product.category }}</small>
              <h3>{{ product.title }}</h3>
              <div><strong>¥{{ product.price }}</strong><span><MapPin :size="13" /> {{ product.location.split(' · ')[1] }}</span></div>
              <small class="listing-meet"><span></span>校内当面 · 可先聊再约</small>
            </div>
          </button>
        </div>
        <p v-if="!featured.length" class="public-listing-empty">当前校区暂无在售商品，登录后可以发布第一件闲置。</p>
      </section>

      <section class="site-trade-callout">
        <Search :size="30" />
        <div><h2>没找到想要的好物？</h2><p>发一条求购，同校区有货的同学可以直接回应。</p></div>
        <button class="plain-link" type="button" @click="emit('wants')">去校园求购 <ArrowUpRight :size="18" /></button>
      </section>

      <section class="site-trade-callout">
        <ShieldCheck :size="30" />
        <div><h2>第一次在校园里买卖闲置？</h2><p>看看从挑选商品到校内验货的交易流程。</p></div>
        <button class="plain-link" type="button" @click="emit('guide')">查看交易指南 <ArrowUpRight :size="18" /></button>
      </section>
    </main>

    <main v-else class="site-container site-guide">
      <button class="plain-link" type="button" @click="emit('home')"><ArrowLeft :size="17" /> 返回首页</button>
      <section class="site-guide-heading">
        <div><h1>校园交易指南</h1><p>在拾光集挑选二手物品、发布闲置，并在校内完成当面交接。</p></div>
        <button class="market-cta" type="button" @click="emit('market')">进入市集 <ArrowRight :size="18" /></button>
      </section>
      <section class="site-guide-steps" aria-label="交易步骤">
        <article v-for="step in tradeSteps" :key="step.title">
          <component :is="step.icon" :size="26" />
          <h2>{{ step.title }}</h2>
          <p>{{ step.description }}</p>
        </article>
      </section>
      <section class="site-faq">
        <h2>常见问题</h2>
        <details v-for="question in questions" :key="question.title">
          <summary>{{ question.title }}</summary>
          <p>{{ question.answer }}</p>
        </details>
      </section>
    </main>

    <footer class="site-container site-footer">
      <span>拾光集 · 校园二手市集</span>
      <button v-if="guide" class="plain-link" type="button" @click="emit('home')">返回首页 <ArrowRight :size="16" /></button>
      <button v-else class="plain-link" type="button" @click="emit('guide')">交易指南 <ArrowRight :size="16" /></button>
    </footer>
  </div>
</template>
