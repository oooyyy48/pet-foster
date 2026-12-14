<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { Bell, Search, Star } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { site } from '@/shared/config/site'
import brandMark from '@/shared/assets/brand-mark.webp'
import AccountAvatar from '@/shared/media/AccountAvatar.vue'
import { usePageEntrance } from '@/app/router/page-entrance'

const session = useSessionStore()
const unread = useUnreadStore()
const route = useRoute()
const router = useRouter()
const accountName = computed(() => session.account?.nickname || session.account?.phone || '我的账户')
const menu = ref()
const menuButton = ref()
const menuOpen = ref(false)
const main = ref(null)
usePageEntrance(main)
const navItems = [
  { key: 'home', label: '首页', to: '/account', match: path => path === '/account' },
  { key: 'orders', label: '预约', to: '/account/orders', match: path => path.startsWith('/account/orders') },
  { key: 'pets', label: '宠物', to: '/account/pets', match: path => path.startsWith('/account/pets') },
  { key: 'reviews', label: '评价', to: '/account/reviews', match: path => path === '/account/reviews' },
  { key: 'profile', label: '我的', to: '/account/profile', match: path => [
    '/account/profile',
    '/account/wallet',
    '/account/favorites',
    '/account/assistant',
  ].some(prefix => path.startsWith(prefix)) },
]
let pulse

function isActive(item) {
  return item.match(route.path)
}

function updateUnread() {
  if (document.hidden) unread.stop()
  else if (session.account) unread.refresh()
}

function signOut() {
  session.clear()
  router.replace({ name: 'login' })
}

function closeOnOutside(event) {
  if (!menu.value?.contains(event.target)) menuOpen.value = false
}

function closeOnEscape(event) {
  if (!menuOpen.value) return
  event.stopPropagation()
  menuOpen.value = false
  menuButton.value?.focus()
}

watch(() => route.fullPath, () => { menuOpen.value = false })

onMounted(() => {
  updateUnread()
  pulse = window.setInterval(updateUnread, 30000)
  document.addEventListener('visibilitychange', updateUnread)
  window.addEventListener('focus', updateUnread)
  document.addEventListener('pointerdown', closeOnOutside)
})

onUnmounted(() => {
  clearInterval(pulse)
  unread.stop()
  document.removeEventListener('visibilitychange', updateUnread)
  window.removeEventListener('focus', updateUnread)
  document.removeEventListener('pointerdown', closeOnOutside)
})
</script>

<template>
  <a class="skip-link" href="#main-content">跳到主要内容</a>
  <div class="customer-shell" :class="{ 'is-home': route.name === 'customer-home' }" data-enter-profile="customer">
    <header class="customer-header">
      <div class="customer-header-inner">
        <RouterLink to="/" class="customer-brand" aria-label="爪爪邻居首页">
          <img :src="brandMark" width="50" height="34" alt="" />
          <span>{{ site.name }}</span>
        </RouterLink>

        <nav class="customer-primary-nav" aria-label="用户工作区导航">
          <RouterLink
            v-for="item in navItems.slice(0, -1)"
            :key="item.key"
            :to="item.to"
            :class="{ 'is-active': isActive(item) }"
            :aria-current="isActive(item) ? 'page' : undefined"
          >{{ item.label }}</RouterLink>
          <RouterLink
            to="/institutions"
            :class="{ 'is-active': route.path.startsWith('/institutions') }"
            :aria-current="route.path.startsWith('/institutions') ? 'page' : undefined"
          >发现</RouterLink>
        </nav>

        <div class="customer-header-actions">
          <RouterLink class="button button-primary customer-find-button" :to="{ name: 'institutions' }"><Search :size="16" aria-hidden="true" />找寄养</RouterLink>
          <RouterLink :aria-label="unread.count ? '通知，' + unread.count + ' 条未读' : '通知'" class="customer-notice" title="通知" :to="{ name: 'customer-notifications' }">
            <Bell :size="21" aria-hidden="true" />
            <span v-if="unread.count" class="unread-badge" :aria-label="unread.count + ' 条未读'">{{ unread.count > 99 ? '99+' : unread.count }}</span>
          </RouterLink>
          <div ref="menu" class="customer-account-menu" @keydown.esc="closeOnEscape">
            <button ref="menuButton" class="account-trigger" type="button" :aria-label="accountName + ' 的账户菜单'"
              :aria-expanded="menuOpen" aria-controls="customer-account-links" @click="menuOpen = !menuOpen">
              <AccountAvatar :id="session.account?.avatarFileId" :name="accountName" aria-hidden="true" />
              <span class="account-name">{{ accountName }}</span>
              <svg class="menu-chevron" viewBox="0 0 16 16" aria-hidden="true"><path d="m4 6 4 4 4-4" /></svg>
            </button>
            <Transition name="account-menu">
              <nav v-show="menuOpen" id="customer-account-links" aria-label="账户菜单" :inert="!menuOpen"
                @click="menuOpen = false">
                <RouterLink :to="{ name: 'customer-wallet' }">钱包</RouterLink>
                <RouterLink :to="{ name: 'customer-pets' }">宠物档案</RouterLink>
                <RouterLink :to="{ name: 'customer-reviews' }">寄养评价</RouterLink>
                <RouterLink :to="{ name: 'customer-favorites' }">我的收藏</RouterLink>
                <RouterLink :to="{ name: 'customer-profile' }">个人资料</RouterLink>
                <RouterLink :to="{ name: 'customer-assistant' }">AI 客服</RouterLink>
                <button type="button" @click="signOut">退出登录</button>
              </nav>
            </Transition>
          </div>
        </div>
      </div>
    </header>

    <main ref="main" id="main-content" class="customer-main" tabindex="-1"><RouterView /></main>

    <nav class="customer-bottom-nav" aria-label="用户工作区快捷导航">
      <RouterLink
        v-for="item in navItems"
        :key="item.key"
        :to="item.to"
        :class="{ 'is-active': isActive(item) }"
        :aria-current="isActive(item) ? 'page' : undefined"
      >
        <svg v-if="item.key === 'home'" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M4.5 10.5 12 4l7.5 6.5v8a1.5 1.5 0 0 1-1.5 1.5h-4.5v-5h-3v5H6a1.5 1.5 0 0 1-1.5-1.5z" />
        </svg>
        <svg v-else-if="item.key === 'orders'" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M7 3.5h10a2 2 0 0 1 2 2v15l-3-2-2 2-2-2-2 2-2-2-3 2v-15a2 2 0 0 1 2-2Z" />
          <path d="M8.5 8h7M8.5 12h7" />
        </svg>
        <svg v-else-if="item.key === 'pets'" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M8.2 11.2c-2.1.8-3.7 3-3.1 5.2.6 2.1 3 2.6 4.5 1.6.8-.5 1.7-.7 2.4-.7s1.6.2 2.4.7c1.5 1 3.9.5 4.5-1.6.6-2.2-1-4.4-3.1-5.2-1.2-.5-2.5-.7-3.8-.7s-2.6.2-3.8.7Z" />
          <path d="M6.5 9.2c0 1.2.7 2.1 1.6 2.1s1.6-.9 1.6-2.1-.7-2.1-1.6-2.1-1.6.9-1.6 2.1ZM14.3 9.2c0 1.2.7 2.1 1.6 2.1s1.6-.9 1.6-2.1-.7-2.1-1.6-2.1-1.6.9-1.6 2.1ZM10.1 5.8c0 1.2.8 2.2 1.9 2.2s1.9-1 1.9-2.2S13.1 3.5 12 3.5s-1.9 1.1-1.9 2.3Z" />
        </svg>
        <Star v-else-if="item.key === 'reviews'" aria-hidden="true" />
        <svg v-else viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="12" cy="8" r="3.5" />
          <path d="M5 20c.4-4 3.1-6 7-6s6.6 2 7 6" />
        </svg>
        {{ item.label }}
      </RouterLink>
    </nav>
  </div>
</template>

<style scoped>
.customer-shell {
  min-height: 100vh;
  background:
    linear-gradient(180deg, #fbf6ed 0, #fffaf2 23rem, var(--paper) 100%);
}

.customer-shell.is-home { background: #faf9f5; }
.is-home .customer-main { padding-top: clamp(1.25rem, 2.5vw, 2.25rem); }

.customer-header {
  position: sticky;
  z-index: 20;
  top: 0;
  border-bottom: 1px solid rgb(89 74 53 / .16);
  background: rgb(255 253 248 / .94);
  backdrop-filter: blur(16px) saturate(1.1);
}

.customer-header-inner {
  width: min(1120px, 100% - 2rem);
  min-height: 68px;
  margin-inline: auto;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 1.25rem;
}

.customer-brand {
  display: inline-flex;
  align-items: center;
  gap: .55rem;
  color: #2d513b;
  font-size: 1.2rem;
  font-weight: 780;
  text-decoration: none;
  white-space: nowrap;
}

.customer-brand img {
  flex: none;
  width: 50px;
  height: 34px;
  border-radius: 8px;
  object-fit: cover;
}

.customer-primary-nav {
  display: flex;
  justify-content: center;
  gap: clamp(.15rem, 1.1vw, 1rem);
  align-self: stretch;
}

.customer-primary-nav a {
  position: relative;
  min-height: 42px;
  display: inline-flex;
  align-items: center;
  padding: .35rem .8rem;
  border-radius: 7px;
  color: #474a40;
  font-size: .92rem;
  font-weight: 620;
  text-decoration: none;
}

.customer-primary-nav a::after {
  content: '';
  position: absolute;
  inset: auto .8rem 0;
  height: 3px;
  background: currentColor;
  border-radius: 3px 3px 0 0;
  transform: scaleX(0);
}
.customer-primary-nav a:hover, .customer-primary-nav a.is-active { color: #286145; }
.customer-primary-nav a:hover::after { transform: scaleX(.45); }
.customer-primary-nav a.is-active::after { transform: scaleX(1); }
@media (prefers-reduced-motion: no-preference) {
  .customer-primary-nav a::after { transition: transform 200ms ease-out; }
  .customer-notice, .customer-find-button, .customer-bottom-nav a { transition: background-color 160ms; }
}

.customer-header-actions {
  display: flex;
  align-items: center;
  gap: .45rem;
}

.customer-find-button { gap: .4rem; min-height: 40px; border-radius: 999px; padding-inline: 1rem; }

.customer-notice {
  position: relative;
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  margin-right: .35rem;
  color: var(--accent);
  border-radius: 50%;
  text-decoration: none;
}
.customer-notice .unread-badge {
  position: absolute;
  top: 0;
  right: -2px;
  display: grid;
  place-items: center;
  min-width: 19px;
  height: 19px;
  padding: 0 .24rem;
  border: 2px solid var(--surface);
  border-radius: 1rem;
  background: #bc4a30;
  color: white;
  font-size: .65rem;
  font-weight: 700;
  line-height: 1;
}
.customer-notice:hover { background: var(--accent-soft); }

.customer-account-menu { position: relative; }

.account-trigger {
  min-height: 40px;
  display: flex;
  align-items: center;
  gap: .45rem;
  padding: .2rem .45rem .2rem .25rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  cursor: pointer;
  color: var(--ink);
  font: inherit;
}

.account-trigger:hover { border-color: #9ca18e; }
.account-trigger .account-avatar { --avatar-size: 1.9rem; font-size: .82rem; }

.account-name {
  max-width: 8rem;
  overflow: hidden;
  font-size: .84rem;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-chevron {
  width: 14px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}

.customer-account-menu nav {
  position: absolute;
  top: calc(100% + .5rem);
  right: 0;
  width: 12rem;
  display: grid;
  gap: .15rem;
  padding: .45rem;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface);
  box-shadow: 0 14px 30px rgb(49 38 21 / .15);
}

.account-menu-enter-active { transition: opacity 180ms ease-out, transform 180ms cubic-bezier(.2, .7, .25, 1); }
.account-menu-leave-active { transition: opacity 120ms ease-in, transform 120ms ease-in; }
.account-menu-enter-from,
.account-menu-leave-to { opacity: 0; transform: translateY(-.35rem); }

@media (prefers-reduced-motion: reduce) {
  .account-menu-enter-active, .account-menu-leave-active { transition: none; }
}

.customer-account-menu nav :is(a, button) {
  min-height: 40px;
  display: flex;
  align-items: center;
  padding: .45rem .65rem;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--ink);
  font-size: .88rem;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
}

.customer-account-menu nav :is(a, button):hover { background: var(--accent-soft); }

.customer-main {
  width: min(1120px, 100% - 2rem);
  min-height: calc(100vh - 68px);
  margin-inline: auto;
  padding: clamp(1.6rem, 4vw, 3.3rem) 0 5rem;
}

.customer-main :deep(h1) {
  font-size: clamp(1.7rem, 3vw, 2.15rem);
  letter-spacing: -.025em;
}

.customer-main :deep(.page-heading) { align-items: center; }

.customer-bottom-nav { display: none; }

@media (max-width: 900px) {
  .customer-primary-nav { display: none; }
  .customer-header-inner { grid-template-columns: 1fr auto; gap: .65rem; }
  .customer-header-actions { grid-column: 2; }
  .account-name,
  .menu-chevron { display: none; }
  .account-trigger { padding-right: .25rem; }
  .customer-main { padding-bottom: 6.6rem; }

  .customer-bottom-nav {
    position: fixed;
    z-index: 30;
    right: 0;
    bottom: 0;
    left: 0;
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    padding: .35rem max(.45rem, env(safe-area-inset-right)) calc(.35rem + env(safe-area-inset-bottom)) max(.45rem, env(safe-area-inset-left));
    border-top: 1px solid var(--line);
    background: rgb(255 253 248 / .97);
    box-shadow: 0 -8px 24px rgb(49 38 21 / .08);
    backdrop-filter: blur(16px);
  }

  .customer-bottom-nav a {
    min-height: 54px;
    display: grid;
    place-items: center;
    align-content: center;
    gap: .1rem;
    border-radius: 8px;
    color: #666960;
    font-size: .7rem;
    font-weight: 650;
    text-decoration: none;
  }

  .customer-bottom-nav a:hover,
  .customer-bottom-nav a.is-active {
    background: var(--accent-soft);
    color: var(--accent);
  }

  .customer-bottom-nav svg {
    width: 21px;
    height: 21px;
    fill: none;
    stroke: currentColor;
    stroke-linecap: round;
    stroke-linejoin: round;
    stroke-width: 1.65;
  }
}

@media (max-width: 520px) {
  .customer-header-inner { width: calc(100% - 1rem); min-height: 58px; }
  .customer-brand { font-size: .95rem; }
  .customer-brand img { width: 42px; height: 29px; border-radius: 7px; }
  .customer-find-button { min-height: 38px; padding-inline: .72rem; font-size: .82rem; }
  .customer-notice { margin: 0; }
  .customer-main { width: calc(100% - 1.25rem); padding-top: 1.3rem; }
  .customer-main :deep(h1) { font-size: 1.65rem; }
}
@media (max-width: 360px) {
  .customer-find-button svg { display: none; }
  .customer-brand img { width: 38px; height: 26px; }
  .customer-header-actions { gap: .14rem; }
  .customer-header-inner { gap: .2rem; }
}
</style>
