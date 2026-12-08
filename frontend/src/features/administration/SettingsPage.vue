<script setup>
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import SettingForm from './SettingForm.vue'
import { listSettings } from './api'

const settings = useRead(() => null, (_, signal) => listSettings(signal))
</script>
<template>
  <h1 data-page-enter="shell">平台参数</h1>
  <ReadState page-entrance :pending="settings.pending.value" :error="settings.error.value" @retry="settings.reload">
    <SettingForm v-for="setting in settings.data.value || []" :key="setting.key" :setting="setting" data-page-enter="body" />
  </ReadState>
</template>
