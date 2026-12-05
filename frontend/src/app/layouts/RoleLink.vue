<script setup>
import { useSessionStore } from '@/features/auth/session.store'
import { loginTarget, roleHome } from '@/app/router/access'

defineProps({
  role: { type: String, required: true },
  guestLabel: { type: String, required: true },
  memberLabel: { type: String, required: true },
})
const session = useSessionStore()
</script>

<template>
  <RouterLink :to="session.account ? roleHome[role] : loginTarget(roleHome[role])">
    {{ session.account?.role === role ? memberLabel : guestLabel }}
  </RouterLink>
</template>
