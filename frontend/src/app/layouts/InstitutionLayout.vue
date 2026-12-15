<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import { useSessionStore } from '@/features/auth/session.store'
import { isInstitutionStaff } from '@/app/router/institution-access'
import illustration from '@/shared/assets/workspace-institution-pencil.webp'
import WorkspaceLayout from './WorkspaceLayout.vue'
import { institutionNavigation } from './workspace-navigation'

const institution = useInstitutionProfile()
const session = useSessionStore()
const route = useRoute()
const employee = computed(() => isInstitutionStaff(session.account))
const roleLabel = computed(() => employee.value ? '店员' : session.account?.institutionRole === 'MANAGER' ? '店长' : '')
const menu = computed(() => institutionNavigation(institution.profile, route.name, session.account))
</script>

<template>
  <WorkspaceLayout workspace-key="institution" title="寄养机构" :menu="menu" :illustration="illustration"
    :identity-role="roleLabel" :show-inbox="!session.account?.mustChangePassword" />
</template>
