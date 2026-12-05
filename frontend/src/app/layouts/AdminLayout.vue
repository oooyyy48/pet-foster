<script setup>
import { computed } from 'vue'
import { useSessionStore } from '@/features/auth/session.store'
import illustration from '@/shared/assets/workspace-admin-pencil.webp'
import WorkspaceLayout from './WorkspaceLayout.vue'
import { adminNavigation } from './workspace-navigation'

const session = useSessionStore()
const menu = computed(() => adminNavigation(session.account?.siteOwner))
</script>

<template><WorkspaceLayout workspace-key="admin" title="平台管理" :menu="menu" :illustration="illustration" /></template>
