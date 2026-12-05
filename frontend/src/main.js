import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { makeRouter } from './app/router'
import { loginTarget } from './app/router/access'
import { useSessionStore } from './features/auth/session.store'
import { useInstitutionProfile } from './features/institution/profile.store'
import { configureSession } from './shared/api/http'
import './shared/styles/base.css'
import './shared/styles/workflows.css'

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
