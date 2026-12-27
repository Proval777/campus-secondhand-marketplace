import { assetUrl } from './api'

const fallbackImage = `${import.meta.env.BASE_URL}assets/bag.svg`
const productStatus = product => {
  if (product.status === 'SOLD') return '已售罄'
  if (product.status === 'OFF_SHELF') return '已下架'
  return product.stock <= 2 ? '低库存' : '在售'
}
export function mapProduct(product) {
  const images = (product.imageUrls || []).map(assetUrl)
  return {
    ...product,
    price: Number(product.price || 0),
    originalPrice: Number(product.originalPrice ?? product.price ?? 0),
    condition: product.conditionLevel || '成色未填写',
    image: images[0] || fallbackImage,
    images,
    seller: product.seller || '校园用户',
    school: product.school || '',
    campus: product.campus || '',
    location: `${product.campus || ''} · ${product.tradeLocation || '校内自提'}`,
    category: product.category || '其他',
    status: productStatus(product),
    serverStatus: product.status,
    stock: product.stock || 0,
    views: product.viewCount || 0,
    sold: product.soldCount || 0,
    likes: product.likes || 0,
    tags: ['校内自提'],
    accent: '#f2f3f5',
  }
}
export function mapCart(item) {
  return {
    ...mapProduct({
      ...item,
      id: item.productId,
      imageUrls: item.imageUrl ? [item.imageUrl] : [],
    }),
    cartId: item.id,
    title: item.title || '商品已被删除',
    quantity: item.quantity,
  }
}

const orderStates = {
  PENDING_PAYMENT: ['待取货', 'ready'],
  PAID: ['待取货', 'ready'],
  READY_FOR_PICKUP: ['待取货', 'ready'],
  COMPLETED: ['交易完成', 'done'],
  CANCELLED: ['已取消', 'cancelled'],
  REFUND_REQUESTED: ['售后处理中', 'refund'],
  REFUNDED: ['退款流程已完成', 'refunded'],
}
export function mapOrder(order) {
  const [status, statusType] = orderStates[order.status] || [order.status, 'other']
  return {
    ...order,
    serverStatus: order.status,
    status,
    statusType,
    total: Number(order.totalAmount),
    pickupLocation: order.confirmedPickupLocation || order.tradeLocation,
    pickupTime: order.pickupTime?.replace('T', ' ').slice(0, 16),
    createdAt: (order.createdAt || '').replace('T', ' '),
    items: order.items.map(item => ({
      id: item.productId,
      title: item.productTitle,
      image: assetUrl(item.productImage) || fallbackImage,
      price: Number(item.unitPrice),
      quantity: item.quantity,
      condition: item.conditionLevel || '成色未记录',
      seller: item.sellerName || '校园用户',
      school: item.school,
      campus: item.campus,
      location: `${item.campus || ''} · ${item.tradeLocation || '校内自提'}`,
    })),
  }
}
