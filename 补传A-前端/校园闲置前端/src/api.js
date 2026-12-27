const configuredBase = import.meta.env.VITE_API_BASE_URL
const useSameOrigin = configuredBase === 'same-origin' || (!configuredBase && import.meta.env.DEV)
const API_BASE_URL = useSameOrigin ? '' : (configuredBase || 'http://localhost:8080').replace(/\/$/, '')

export function setToken(token) {
  if (token) localStorage.setItem('campus-token', token)
  else localStorage.removeItem('campus-token')
}

export function assetUrl(url) {
  if (!url) return ''
  return url.startsWith('/uploads/') ? API_BASE_URL + url : url
}

export async function request(path, options = {}) {
  const { auth = true, ...fetchOptions } = options
  const token = localStorage.getItem('campus-token')
  const headers = new Headers(options.headers)
  if (!(options.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  if (auth && token) headers.set('Authorization', `Bearer ${token}`)
  let response
  try {
    response = await fetch(API_BASE_URL + path, { ...fetchOptions, headers })
  } catch {
    throw new Error('无法连接后端，请确认 Spring Boot 已启动')
  }
  const result = await response.json().catch(() => ({}))
  if (!response.ok || ![0, 200].includes(result.code)) {
    const error = new Error(result.message || `请求失败（${response.status}）`)
    error.status = response.status
    throw error
  }
  return result.data
}

const body = payload => JSON.stringify(payload)
export const api = {
  getAuthConfig: () => request('/api/auth/config', { auth: false }),
  login: async payload => {
    const result = await request('/api/auth/login', { method: 'POST', body: body(payload), auth: false })
    setToken(result.token)
    return result
  },
  getProfile: () => request('/api/auth/me'),
  updateProfile: payload => request('/api/auth/me', { method: 'PUT', body: body(payload) }),
  getCategories: () => request('/api/categories', { auth: false }),
  getSchools: () => request('/api/schools', { auth: false }),
  getProducts: params => request(`/api/products?${new URLSearchParams(params)}`, { auth: false }),
  getProduct: id => request(`/api/products/${id}`),
  createProduct: payload => request('/api/products', { method: 'POST', body: body(payload) }),
  setProductStatus: (id, status) => request(`/api/products/${id}/status`, { method: 'PUT', body: body({ status }) }),
  getInventory: () => request('/api/inventory'),
  getFavorites: () => request('/api/favorites'),
  addFavorite: id => request(`/api/favorites/${id}`, { method: 'POST' }),
  removeFavorite: id => request(`/api/favorites/${id}`, { method: 'DELETE' }),
  getCart: () => request('/api/cart'),
  addCart: payload => request('/api/cart', { method: 'POST', body: body(payload) }),
  updateCart: (id, quantity) => request(`/api/cart/${id}`, { method: 'PUT', body: body({ quantity }) }),
  removeCart: id => request(`/api/cart/${id}`, { method: 'DELETE' }),
  createOrder: payload => request('/api/orders', { method: 'POST', body: body(payload) }),
  getOrders: role => request(`/api/orders?role=${role}`),
  getOrder: id => request(`/api/orders/${id}`),
  getConversations: () => request('/api/conversations'),
  getWants: (mine, page) => request(`/api/wants?mine=${mine}&page=${page}`),
  publishWant: payload => request('/api/wants', { method: 'POST', body: body(payload) }),
  getWantUnread: () => request('/api/wants/unread'),
  getWantMatches: id => request(`/api/wants/${id}/matches`),
  markWantMatchesSeen: (id, throughProductId) => request(`/api/wants/${id}/seen`, { method: 'POST', body: body({ throughProductId }) }),
  closeWant: id => request(`/api/wants/${id}/close`, { method: 'POST' }),
  offerWant: (id, payload) => request(`/api/wants/${id}/offers`, { method: 'POST', body: body(payload) }),
  openConversation: payload => request('/api/conversations', { method: 'POST', body: body(payload) }),
  getMessages: (id, after = 0) => request(`/api/conversations/${id}/messages?after=${after}`),
  sendMessage: (id, payload) => request(`/api/conversations/${id}/messages`, { method: 'POST', body: body(payload) }),
  createSupportTicket: (id, reason) => request(`/api/conversations/${id}/tickets`, { method: 'POST', body: body({ reason }) }),
  proposeAppointment: (id, payload) => request(`/api/conversations/${id}/appointments`, { method: 'POST', body: body(payload) }),
  respondAppointment: (id, appointmentId, status) => request(`/api/conversations/${id}/appointments/${appointmentId}`, { method: 'POST', body: body({ status }) }),
  orderAction: (id, action, payload) => request(`/api/orders/${id}/${action}`, { method: 'POST', body: payload ? body(payload) : undefined }),
  uploadPhoto: async photo => {
    const blob = await (await fetch(photo.url)).blob()
    const form = new FormData()
    form.append('file', blob, 'product.jpg')
    return request('/api/uploads', { method: 'POST', body: form })
  },
}
