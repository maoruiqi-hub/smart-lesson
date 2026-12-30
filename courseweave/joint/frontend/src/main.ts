import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import '@wangeditor/editor/dist/css/style.css'
import './style.css'
import App from './App.vue'
import router from './router'
import { authState, storedToken, studentClassKey } from './stores/authStorage'

// A remembered login belongs to the origin. Never reuse the previous role's
// component tree, private drafts or selected student with the new token.
function syncLogin() {
  if (authState.token === storedToken()) return
  for (const key of ['token','user',studentClassKey,'student-home-ai-reply']) sessionStorage.removeItem(key)
  // Resolve the actual home via the role guard, without loading the old tab's URL.
  window.location.replace(storedToken() ? '/login?changed=1' : '/login')
}
window.addEventListener('storage', event => {
  if (event.storageArea === localStorage && (!event.key || event.key === 'token')) syncLogin()
})
window.addEventListener('pageshow', event => { if (event.persisted) syncLogin() })

createApp(App).use(router).use(ElementPlus, { locale: zhCn }).mount('#app')
