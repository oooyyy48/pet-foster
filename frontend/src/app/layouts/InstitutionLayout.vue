<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import illustration from '@/shared/assets/workspace-institution-pencil.webp'
import WorkspaceLayout from './WorkspaceLayout.vue'
import { institutionNavigation } from './workspace-navigation'

const institution = useInstitutionProfile()
const route = useRoute()
const menu = computed(() => institutionNavigation(institution.profile, route.name))
</script>

<template><WorkspaceLayout workspace-key="institution" title="寄养机构" :menu="menu" :illustration="illustration" /></template>
