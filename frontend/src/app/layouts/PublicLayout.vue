<script setup>
import { ArrowLeft, Bell } from 'lucide-vue-next'
import { useMessages } from '@/features/messages/message.store'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { roleHome } from '@/app/router/access'
import { site } from '@/shared/config/site'
import brand from '@/shared/assets/brand.webp'
import PublicFooter from './PublicFooter.vue'
import { headerOffset, homeScroll } from '@/features/landing/home-scroll'

const session = useSessionStore()
const messages = useMessages()
const unread = useUnreadStore()
const route = useRoute()
const menu = ref(false)
const toggle = ref()
const activeAnchor = ref('')
const scrolled = ref(false)
const links = [
  { id: 'about', label: '平台介绍' },
  { id: 'how-it-works', label: '使用流程' },
  { id: 'join', label: '机构入驻' },
]

watch(() => route.fullPath, () => { menu.value = false })
watch(() => route.path, async (path, _, cleanup) => {
  activeAnchor.value = ''
  let frame
  let canceled = false
  const update = () => {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(() => {
      scrolled.value = window.scrollY > 32
      if (path !== '/' || !scrolled.value) {
        activeAnchor.value = ''
        return
      }
      const atBottom = window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 2
      const element = links.findLast(({ id }) => {
        const target = document.getElementById(id)
        return target && target.getBoundingClientRect().top <= (atBottom ? window.innerHeight : headerOffset() + 24)
      })
      activeAnchor.value = element?.id || ''
    })
  }
  cleanup(() => {
    canceled = true
    cancelAnimationFrame(frame)
    window.removeEventListener('scroll', update)
    window.removeEventListener('resize', update)
  })
  await nextTick()
  if (canceled) return
  window.addEventListener('scroll', update, { passive: true })
  window.addEventListener('resize', update)
  update()
}, { immediate: true })

const header = ref()
let headerSize
watch(header, (element) => {
  if (!element) return
  headerSize = new ResizeObserver(() => {
    document.documentElement.style.setProperty('--measured-header', element.offsetHeight + 'px')
    homeScroll.refresh?.()
  })
  headerSize.observe(element)
})
onUnmounted(() => {
  headerSize?.disconnect()
  document.documentElement.style.removeProperty('--measured-header')
})

async function closeMenu(restoreFocus = false) {
  menu.value = false
  if (restoreFocus) {
    await nextTick()
    toggle.value?.focus()
  }
}
</script>

<template>
  <a class="skip-link" href="#main-content">跳到主要内容</a>
  <header ref="header" class="site-header"
    :class="{ 'site-header-over-hero': route.path === '/', 'site-header-compact': scrolled }"
    @keydown.esc="menu && closeMenu(true)">
    <div class="header-inner">
      <RouterLink class="brand" to="/" aria-label="爪爪邻居首页" @click="closeMenu()">
        <img :src="brand" width="49" height="49" alt="" />
        <span class="site-nav-label">{{ site.name }}</span>
      </RouterLink>
      <nav id="public-navigation" class="public-nav" :class="{ open: menu }" aria-label="网站导航">
        <RouterLink
          v-for="link in links" :key="link.id"
          :to="{ path: '/', hash: '#' + link.id }"
          :aria-current="activeAnchor === link.id ? 'location' : undefined"
          @click="closeMenu()"
        ><span class="site-nav-label">{{ link.label }}</span></RouterLink>
      </nav>
      <div class="header-actions">
        <button v-if="session.account && !session.account.mustChangePassword" class="customer-notice" type="button" :aria-label="unread.count ? '通知，' + unread.count + ' 条未读' : '通知'" @click="messages.show()">
          <Bell :size="20" /><span v-if="unread.count" class="unread-badge">{{ unread.count > 99 ? '99+' : unread.count }}</span>
        </button>
        <RouterLink v-if="session.account" class="button button-quiet" :to="roleHome[session.account.role]"><span class="site-nav-label">进入工作区</span></RouterLink>
        <RouterLink v-else-if="route.meta.guestOnly" class="button button-quiet auth-home" to="/">
          <ArrowLeft :size="16" aria-hidden="true" />返回首页
        </RouterLink>
        <RouterLink v-else class="button button-quiet" to="/login"><span class="site-nav-label">登录</span></RouterLink>
        <button ref="toggle" class="button button-quiet menu-toggle" type="button"
          aria-controls="public-navigation" :aria-expanded="menu" @click="menu = !menu"
        ><span class="site-nav-label">{{ menu ? '关闭' : '菜单' }}</span></button>
      </div>
    </div>
  </header>

  <main id="main-content" class="site-main" tabindex="-1">
    <RouterView />
  </main>

  <PublicFooter :class="{ 'site-footer-home': route.path === '/' }" />
</template>
