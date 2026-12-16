import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { makeRouter } from './app/router'
import { loginTarget } from './app/router/access'
import { useSessionStore } from './features/auth/session.store'
import { useInstitutionProfile } from './features/institution/profile.store'
import { configureSession } from './shared/api/http'
import '@fontsource-variable/noto-sans-sc'
import '@fontsource/ma-shan-zheng/400.css'
import '@fontsource/ibm-plex-mono/latin-400.css'
import '@fontsource/ibm-plex-mono/latin-500.css'
import '@fontsource/ibm-plex-mono/latin-600.css'
import './shared/styles/base.css'
import './shared/styles/workflows.css'
import './shared/styles/role-typography.css'

const app = createApp(App)
const pinia = createPinia()
const session = useSessionStore(pinia)
const institution = useInstitutionProfile(pinia)
const router = makeRouter(pinia)

configureSession({
  current: session.current,
  invalidate: session.invalidate,
})
session.$subscribe(() => {
  if (!session.account) institution.reset()
  if (session.expired && router.currentRoute.value.meta.requiresAuth) {
    router.replace(loginTarget(router.currentRoute.value.fullPath, 'expired'))
  }
}, { flush: 'sync' })

app.use(pinia)
app.use(router)
app.mount('#app')

// Public pages render independently of verification of a saved session.
router.isReady().then(() => session.restore()).catch(() => {})
