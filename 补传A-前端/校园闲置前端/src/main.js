import { createApp } from 'vue'
import App from './App.vue'
import './styles.css'
import './market.css'

if (new URLSearchParams(location.search).get('page') === 'staff') {
  document.title = '拾光集 · 人工客服工作台'
  import('./StaffDesk.vue').then(({ default: StaffDesk }) => createApp(StaffDesk).mount('#app'))
} else {
  createApp(App).mount('#app')
}
