<script setup>
import { computed, ref } from 'vue'
import { ArrowLeft, MapPin, PackageCheck } from 'lucide-vue-next'

const props = defineProps({
  order: { type: Object, required: true }, userId: Number, busy: Boolean,
})
const emit = defineEmits(['back', 'action', 'invite'])
const isBuyer = computed(() => props.userId === props.order.buyerId)
const isSeller = computed(() => props.userId === props.order.sellerId)
const canRefund = computed(() => isBuyer.value && ['ready', 'done'].includes(props.order.statusType))
const showRefundForm = ref(false)
const refundReason = ref('')
const refundError = ref('')
function submitRefund() {
  if (!refundReason.value.trim()) {
    refundError.value = '请填写售后原因'
    return
  }
  emit('action', 'refund', { reason: refundReason.value.trim() })
}

const formatMoney = amount => `¥${Number(amount).toLocaleString('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})}`
const itemTotal = computed(() => Math.round(props.order.items.reduce(
  (total, item) => total + item.price * item.quantity, 0,
) * 100) / 100)
const pickupLocations = computed(() => {
  if (props.order.pickupLocation) return props.order.pickupLocation
  const locations = props.order.items.map(item => item.location).filter(Boolean)
  return [...new Set(locations)].join('；') || '待与卖家确认'
})
const sellers = computed(() => [...new Set(props.order.items.map(item => item.seller).filter(Boolean))].join('、'))
</script>

<template>
  <div class="order-details">
    <button class="plain-link order-back" type="button" @click="$emit('back')">
      <ArrowLeft :size="18" /> 返回订单列表
    </button>
    <header class="order-detail-heading">
      <div>
        <h1>订单详情</h1>
        <p>订单号 {{ order.orderNo || order.id }}</p>
      </div>
      <span class="order-detail-status"><PackageCheck :size="20" /> {{ order.status }}</span>
    </header>

    <section class="order-detail-panel" aria-labelledby="order-goods-heading">
      <h2 id="order-goods-heading">商品清单</h2>
      <article v-for="item in order.items" :key="item.id" class="order-detail-item">
        <img :src="item.image" :alt="item.title" />
        <div>
          <h3>{{ item.title }}</h3>
          <p>{{ item.condition }} · {{ item.seller }}</p>
          <span>单价 {{ formatMoney(item.price) }} · 数量 × {{ item.quantity }}</span>
        </div>
        <strong>{{ formatMoney(item.price * item.quantity) }}</strong>
      </article>
    </section>

    <div class="order-detail-columns">
      <section class="order-detail-panel" aria-labelledby="order-pickup-heading">
        <h2 id="order-pickup-heading"><MapPin :size="18" /> 取货信息</h2>
        <dl class="order-detail-fields">
          <div><dt>交易方式</dt><dd>校内当面交易</dd></div>
          <div><dt>取货地点</dt><dd>{{ pickupLocations }}</dd></div>
          <div><dt>取货时间</dt><dd>{{ order.pickupTime || '待与卖家确认' }}</dd></div>
          <div v-if="order.pickupTime"><dt>面交邀约</dt><dd>双方已确认 · 北京时间</dd></div>
          <div><dt>卖家</dt><dd>{{ sellers || '未记录' }}</dd></div>
          <div v-if="order.buyerName"><dt>买家</dt><dd>{{ order.buyerName }}</dd></div>
          <div><dt>下单时间</dt><dd>{{ order.createdAt }}</dd></div>
          <div v-if="order.completedAt"><dt>完成时间</dt><dd>{{ order.completedAt.replace('T', ' ') }}</dd></div>
          <div v-if="order.remindedAt"><dt>最近提醒</dt><dd>{{ order.remindedAt.replace('T', ' ') }}</dd></div>
        </dl>
      </section>
      <section class="order-detail-panel" aria-labelledby="order-amount-heading">
        <h2 id="order-amount-heading">金额明细</h2>
        <dl class="order-detail-fields">
          <div><dt>商品小计</dt><dd>{{ formatMoney(itemTotal) }}</dd></div>
          <div v-if="itemTotal !== order.total"><dt>订单调整</dt><dd>{{ formatMoney(order.total - itemTotal) }}</dd></div>
          <div class="order-detail-total"><dt>订单合计</dt><dd>{{ formatMoney(order.total) }}</dd></div>
        </dl>
      </section>
    </div>
    <section v-if="order.refundReason || order.refundAmount != null" class="order-detail-panel" aria-labelledby="order-refund-heading">
      <h2 id="order-refund-heading">售后 / 退款信息</h2>
      <dl class="order-detail-fields">
        <div v-if="order.refundReason"><dt>申请原因</dt><dd>{{ order.refundReason }}</dd></div>
        <div v-if="order.refundAmount != null"><dt>申请金额</dt><dd>{{ formatMoney(order.refundAmount) }}</dd></div>
      </dl>
    </section>
    <section class="order-action-panel" aria-label="订单操作">
      <button v-if="isBuyer && order.statusType === 'ready' && order.items.length" class="outline-button" type="button" :disabled="busy" @click="emit('invite', order.items[0])">{{ order.pickupTime ? '重新协调面交' : '与卖家约面交' }}</button>
      <button v-if="isBuyer && order.statusType === 'ready'" class="primary-button" type="button" :disabled="busy" @click="emit('action', 'complete')">确认已取货</button>
      <button v-if="order.statusType === 'ready'" class="outline-button" type="button" :disabled="busy" @click="emit('action', 'cancel')">取消订单</button>
      <button v-if="canRefund" class="outline-button" type="button" :disabled="busy" @click="showRefundForm = !showRefundForm">申请售后/退款</button>
      <button v-if="isSeller && order.statusType === 'refund'" class="primary-button" type="button" :disabled="busy" @click="emit('action', 'refund/approve')">同意售后</button>
      <button v-if="isSeller && order.statusType === 'refund'" class="outline-button" type="button" :disabled="busy" @click="emit('action', 'refund/reject')">拒绝售后</button>
    </section>
    <form v-if="canRefund && showRefundForm" class="order-refund-form" @submit.prevent="submitRefund">
      <label>售后原因<textarea v-model="refundReason" rows="3" maxlength="500" placeholder="请说明商品的问题或申请原因" :disabled="busy"></textarea></label>
      <p v-if="refundError" class="photo-error" role="alert">{{ refundError }}</p>
      <p>申请金额 {{ formatMoney(order.total) }}，提交后由卖家处理。</p>
      <button class="primary-button" type="submit" :disabled="busy">提交申请</button>
    </form>
  </div>
</template>
