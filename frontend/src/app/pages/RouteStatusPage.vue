<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { resolveRedirect, roleHome, roleName } from '@/app/router/access'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const requiredRole = computed(() => Object.hasOwn(roleName, route.query.role) ? roleName[route.query.role] : '')
const retry = computed(() => resolveRedirect(router, route.query.redirect))
const message = computed(() => {
  if (route.name === 'forbidden') return requiredRole.value
    ? '请使用' + requiredRole.value + '账号访问此页面。'
    : '当前账号没有访问权限。'
  if (route.name === 'session-unavailable') return '暂时无法验证账号或读取工作区，请重试。'
  return '请检查链接，或返回首页继续浏览。'
})

function switchAccount() {
  const target = roleHome[route.query.role]
  session.clear()
  router.replace({ name: 'login', query: target ? { redirect: target } : {} })
}
</script>

<template>
  <section class="shell simple-page">
    <p v-if="route.name !== 'session-unavailable'" class="error-number">{{ route.name === 'forbidden' ? '403' : '404' }}</p>
    <h1>{{ route.meta.title }}</h1>
    <p>{{ message }}</p>
    <div class="actions">
      <RouterLink v-if="retry && route.name === 'session-unavailable'" class="button button-primary" :to="retry" replace>重试</RouterLink>
      <button v-if="requiredRole && session.account && route.name === 'forbidden'" class="button button-primary" type="button" @click="switchAccount">切换账号</button>
      <RouterLink v-if="session.account" class="button button-quiet" :to="roleHome[session.account.role]">返回工作区</RouterLink>
      <RouterLink v-else class="button button-quiet" to="/">返回首页</RouterLink>
    </div>
  </section>
</template>
