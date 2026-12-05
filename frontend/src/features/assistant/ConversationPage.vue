<script setup>
import { useRoute } from 'vue-router'
import CustomerConversation from './CustomerConversation.vue'

const route = useRoute()
</script>
<template><CustomerConversation :key="route.params.id" :id="route.params.id" /></template>
