const asset = (name) => `${import.meta.env.BASE_URL}assets/${name}`

export const campusPhoto = asset('editorial-campus.webp')

const photos = {
  camera: asset('editorial-camera.webp'),
  plant: asset('editorial-watch.webp'),
  desk: asset('editorial-desk.webp'),
  sneaker: asset('editorial-sneaker.webp'),
  book: asset('editorial-book.webp'),
  headphones: asset('editorial-headphones.webp'),
  chair: asset('editorial-chair.webp'),
  bag: asset('editorial-bag.webp'),
}

export const categories = [
  { name: '数码电子', icon: 'Monitor', count: 128 },
  { name: '书籍教材', icon: 'BookOpen', count: 246 },
  { name: '生活用品', icon: 'LampDesk', count: 183 },
  { name: '服饰鞋包', icon: 'ShoppingBag', count: 97 },
  { name: '运动户外', icon: 'Dumbbell', count: 64 },
  { name: '校园服务', icon: 'Sparkles', count: 32 },
]

export const products = [
  { id: 1, title: 'Sony WH-1000XM4 降噪耳机', category: '数码电子', price: 499, originalPrice: 1899, condition: '95新', seller: '林同学', school: '安徽信息工程学院', location: '新芜校区 · A6', stock: 1, likes: 36, image: photos.headphones, tags: ['免邮', '验货'], accent: '#dfeee9', description: '成色很好，功能一切正常，配件齐全。毕业出掉，支持当面试听。' },
  { id: 2, title: '高等数学同济七版 上下册', category: '书籍教材', price: 28, originalPrice: 86, condition: '9成新', seller: '周同学', school: '安徽信息工程学院', location: '新芜校区 · 生活区', stock: 4, likes: 18, image: photos.book, tags: ['教材', '可议价'], accent: '#f4e7d5', description: '考研/期末复习都适用，笔记很少，书页干净，无缺页。' },
  { id: 3, title: '原木色桌面收纳架', category: '生活用品', price: 35, originalPrice: 69, condition: '9成新', seller: '陈同学', school: '安徽信息工程学院', location: '新芜校区 · 3号楼', stock: 2, likes: 24, image: photos.desk, tags: ['自提', '低价'], accent: '#f1e3d6', description: '宿舍桌面整理神器，搬宿舍带不走了，结实无损。' },
  { id: 4, title: 'Nike Air Max 运动鞋', category: '服饰鞋包', price: 159, originalPrice: 599, condition: '8.5成新', seller: '王同学', school: '安徽信息工程学院', location: '新芜校区 · 体育馆', stock: 1, likes: 42, image: photos.sneaker, tags: ['热门', '可议价'], accent: '#eee8e0', description: '42码，正常穿着痕迹，鞋底状态好，适合跑步和日常通勤。' },
  { id: 5, title: '复古胶片相机 Olympus', category: '数码电子', price: 388, originalPrice: 699, condition: '功能正常', seller: '阿泽', school: '安徽信息工程学院', location: '新芜校区 · 校门口', stock: 1, likes: 27, image: photos.camera, tags: ['稀缺', '验货'], accent: '#e5ecea', description: '适合喜欢胶片感的同学，已测试过快门和闪光灯，附肩带。' },
  { id: 6, title: '宿舍懒人沙发椅', category: '生活用品', price: 79, originalPrice: 149, condition: '9.5成新', seller: '李同学', school: '安徽信息工程学院', location: '新芜校区 · 5号楼', stock: 3, likes: 13, image: photos.chair, tags: ['自提'], accent: '#e8e6dc', description: '柔软舒适，几乎没怎么用，适合宿舍阅读和追剧。' },
  { id: 7, title: 'Casio 复古电子表', category: '服饰鞋包', price: 65, originalPrice: 129, condition: '9成新', seller: '小麦', school: '安徽信息工程学院', location: '新芜校区 · A6', stock: 1, likes: 19, image: photos.plant, tags: ['免邮'], accent: '#e8efe8', description: '经典复古款，走时精准，表带有轻微使用痕迹。' },
  { id: 8, title: '通勤双肩包 电脑包', category: '服饰鞋包', price: 49, originalPrice: 139, condition: '95新', seller: '赵同学', school: '安徽信息工程学院', location: '新芜校区 · 图书馆', stock: 2, likes: 31, image: photos.bag, tags: ['大容量', '可议价'], accent: '#e9e5dc', description: '15.6寸电脑可放，内部分层丰富，毕业闲置。' },
]

export const mockOrders = [
  { id: 'SG202610260018', status: '待取货', statusType: 'ready', createdAt: '2026-10-26 14:32', total: 499, items: [{ ...products[0], quantity: 1 }] },
  { id: 'SG202610241102', status: '交易完成', statusType: 'done', createdAt: '2026-10-24 10:18', total: 63, items: [{ ...products[1], quantity: 1 }, { ...products[2], quantity: 1 }] },
]

export const mockInventory = products.slice(0, 6).map((product, index) => ({
  ...product,
  sold: [8, 23, 5, 12, 3, 7][index],
  views: [264, 519, 143, 382, 97, 205][index],
  status: index === 4 ? '已售罄' : index === 1 ? '低库存' : '在售',
}))

export const currentUser = {
  name: '曹文杰',
  nickname: '小曹同学',
  school: '安徽信息工程学院',
  major: '软件工程',
  grade: '大三',
  bio: '让闲置物品继续在校园里发光。',
  avatar: asset('avatar.svg'),
  rating: 4.9,
  sold: 18,
  saved: 26,
}
