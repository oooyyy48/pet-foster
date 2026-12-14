<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Bell, ChevronRight, Menu, PanelLeftClose, PanelLeftOpen, X } from 'lucide-vue-next'
import { useSessionStore } from '@/features/auth/session.store'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { roleSegments } from '@/features/notifications/targets'
import { site } from '@/shared/config/site'
import brand from '@/shared/assets/brand.webp'
import DashboardMenuSearch from './DashboardMenuSearch.vue'
import WorkspaceMenuItem from './WorkspaceMenuItem.vue'
import { usePageEntrance } from '@/app/router/page-entrance'
import { currentMenuPath } from './workspace-navigation'
import './workspace.css'

const props = defineProps({
  workspaceKey: { type: String, required: true },
  title: { type: String, required: true },
  menu: { type: Array, required: true },
  illustration: { type: String, required: true },
  identityRole: { type: String, default: '' },
  showInbox: { type: Boolean, default: true },
})

const session = useSessionStore()
const unread = useUnreadStore()
const inbox = computed(() => roleSegments[session.account?.role] + '-notifications')
const router = useRouter()
const route = useRoute()
const viewport = window.matchMedia('(max-width: 800px)')
const compact = ref(viewport.matches)
const storageKey = `paw-neighbors.sidebar.${props.workspaceKey}`
const desktopCollapsed = ref(false)
try {
  desktopCollapsed.value = localStorage.getItem(storageKey) === 'collapsed'
} catch {
  // The toggle still works in memory when storage is unavailable.
}

const mobileOpen = ref(false)
const collapsed = computed(() => !compact.value && desktopCollapsed.value)
const drawerOpen = computed(() => compact.value && mobileOpen.value)
const sidebarId = `workspace-sidebar-${props.workspaceKey}`
const roleLabelId = `${sidebarId}-role`
const toggleButton = ref(null)
const closeButton = ref(null)
const sidebar = ref(null)
const main = ref(null)
usePageEntrance(main)
const openGroups = ref(new Set())
const activePath = computed(() => currentMenuPath(props.menu, route.name))
const activeLeaf = computed(() => activePath.value.at(-1))
const pageLabel = computed(() => activeLeaf.value && activeLeaf.value.to.name === route.name
  ? activeLeaf.value.label
  : route.meta.title)
const toggleLabel = computed(() => compact.value ? '打开功能菜单' : collapsed.value ? '展开功能菜单' : '收起功能菜单')
let pulse

function revealActiveGroups() {
  for (const item of activePath.value) {
    if (item.children) openGroups.value.add(item.id)
  }
}

function setDesktopCollapsed(value) {
  desktopCollapsed.value = value
  try {
    localStorage.setItem(storageKey, value ? 'collapsed' : 'expanded')
  } catch {
    // Storage is optional.
  }
}

async function toggleSidebar() {
  if (compact.value) {
    revealActiveGroups()
    mobileOpen.value = true
    await nextTick()
    if (drawerOpen.value) closeButton.value?.focus()
  } else {
    if (collapsed.value) revealActiveGroups()
    setDesktopCollapsed(!collapsed.value)
  }
}

function toggleGroup(id) {
  if (collapsed.value) {
    openGroups.value.add(id)
    if (activePath.value[0]?.id === id) revealActiveGroups()
    setDesktopCollapsed(false)
  } else if (openGroups.value.has(id)) {
    openGroups.value.delete(id)
  } else {
    openGroups.value.add(id)
  }
}

async function closeDrawer(restoreFocus = true) {
  if (!mobileOpen.value) return
  mobileOpen.value = false
  if (restoreFocus) {
    await nextTick()
    if (!drawerOpen.value) toggleButton.value?.focus({ preventScroll: true })
  }
}

function onViewportChange(event) {
  const focusInSidebar = sidebar.value?.contains(document.activeElement)
  const focusOnClose = document.activeElement === closeButton.value
  compact.value = event.matches
  mobileOpen.value = false
  if ((event.matches && focusInSidebar) || focusOnClose) {
    nextTick(() => toggleButton.value?.focus({ preventScroll: true }))
  }
}

function onDrawerKey(event) {
  if (!drawerOpen.value) return
  if (event.key === 'Escape') {
    event.preventDefault()
    closeDrawer()
  } else if (event.key === 'Tab') {
    const controls = [...sidebar.value.querySelectorAll('a[href], button:not([disabled])')]
      .filter(control => !control.closest('[inert]'))
    const first = controls[0]
    const last = controls.at(-1)
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault()
      last?.focus()
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault()
      first?.focus()
    }
  }
}

watch(activePath, revealActiveGroups, { immediate: true })
watch(() => route.path, () => closeDrawer())

function updateUnread() {
  if (document.hidden) unread.stop()
  else if (session.account) {
    if (props.showInbox) unread.refresh()
    else session.revalidateStaff()
  }
}

onMounted(() => {
  updateUnread()
  pulse = setInterval(updateUnread, 30000)
  document.addEventListener('visibilitychange', updateUnread)
  window.addEventListener('focus', updateUnread)
  viewport.addEventListener('change', onViewportChange)
})
onUnmounted(() => {
  clearInterval(pulse)
  unread.stop()
  document.removeEventListener('visibilitychange', updateUnread)
  window.removeEventListener('focus', updateUnread)
  viewport.removeEventListener('change', onViewportChange)
})

function signOut() {
  session.clear()
  router.replace({ name: 'login' })
}
</script>

<template>
  <a class="skip-link" href="#main-content" :inert="drawerOpen">跳到主要内容</a>
  <div class="workspace" :class="{ 'is-rail': collapsed, 'is-drawer-open': drawerOpen }" :data-enter-profile="workspaceKey">
    <div class="workspace-backdrop" aria-hidden="true" @click="closeDrawer()"></div>
    <aside :id="sidebarId" ref="sidebar" class="workspace-side"
      :role="compact ? 'dialog' : undefined" :aria-modal="drawerOpen ? true : undefined"
      :aria-label="compact ? `${title}功能菜单` : undefined" :inert="compact && !drawerOpen"
      @keydown="onDrawerKey">
      <div class="workspace-brand-bar">
        <RouterLink to="/" class="workspace-brand" :aria-label="`${site.name}首页`"
          :aria-describedby="roleLabelId" :title="collapsed ? `${site.name}首页 · ${title}` : undefined">
          <span class="workspace-brand-mark"><img :src="brand" alt="" width="38" height="38" /></span>
          <span class="workspace-brand-copy">
            <strong>{{ site.name }}</strong>
            <span :id="roleLabelId" class="workspace-brand-role">{{ title }}</span>
          </span>
        </RouterLink>
        <button ref="closeButton" type="button" class="workspace-drawer-close"
          aria-label="关闭功能菜单" @click="closeDrawer()">
          <X aria-hidden="true" :size="20" />
        </button>
      </div>
      <nav class="workspace-nav" aria-label="工作区导航">
        <ul class="workspace-menu-list">
          <WorkspaceMenuItem v-for="item in menu" :key="item.id" :item="item"
            :active-path="activePath" :route-name="route.name" :open-groups="openGroups"
            :collapsed="collapsed" @toggle-group="toggleGroup" @navigate="closeDrawer()" />
        </ul>
      </nav>
      <div class="workspace-art" aria-hidden="true">
        <img class="workspace-art-image" :src="illustration" alt="" width="472" height="290" decoding="async" draggable="false" />
      </div>
    </aside>
    <div class="workspace-content" :inert="drawerOpen">
      <header class="workspace-header">
        <button ref="toggleButton" type="button" class="workspace-toggle" :aria-label="toggleLabel"
          :title="toggleLabel" :aria-controls="sidebarId" :aria-expanded="compact ? drawerOpen : !collapsed"
          :aria-haspopup="compact ? 'dialog' : undefined" @click="toggleSidebar">
          <Menu v-if="compact" aria-hidden="true" :size="21" />
          <PanelLeftOpen v-else-if="collapsed" aria-hidden="true" :size="21" />
          <PanelLeftClose v-else aria-hidden="true" :size="21" />
        </button>
        <div class="workspace-location">
          <template v-if="activePath.length > 1">
            <span class="workspace-location-section">{{ activePath[0].label }}</span>
            <ChevronRight class="workspace-location-section" aria-hidden="true" :size="13" />
          </template>
          <span class="workspace-location-current" :title="pageLabel">{{ pageLabel || title }}</span>
        </div>
        <DashboardMenuSearch v-if="['admin-dashboard', 'institution-dashboard', 'institution-profile', 'admin-institution-review', 'admin-institution-reviews'].includes(route.name)"
          :menu="menu" :disabled="drawerOpen" :institution="workspaceKey === 'institution'" />
        <span class="workspace-identity" :title="session.account?.nickname || session.account?.phone">{{ session.account?.nickname || session.account?.phone }}</span>
        <span v-if="identityRole" class="workspace-role-tag">{{ identityRole }}</span>
        <RouterLink v-if="session.account && showInbox" class="button button-quiet workspace-inbox" :to="{ name: inbox }" title="通知">
          <Bell aria-hidden="true" :size="17" />
          <span class="workspace-inbox-label">通知</span>
          <span v-if="unread.count" class="unread-badge" :aria-label="unread.count + ' 条未读'">{{ unread.count > 99 ? '99+' : unread.count }}</span>
        </RouterLink>
        <button type="button" class="button button-quiet workspace-sign-out" @click="signOut">退出登录</button>
      </header>
      <main ref="main" id="main-content" class="workspace-main" tabindex="-1">
        <RouterView v-slot="{ Component, route: pageRoute }">
          <component :is="Component" :key="pageRoute.meta.siteOwner ? pageRoute.name : undefined" />
        </RouterView>
      </main>
    </div>
  </div>
</template>
