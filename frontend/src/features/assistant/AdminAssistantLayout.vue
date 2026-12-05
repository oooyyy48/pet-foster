<script setup>
import { useRoute } from 'vue-router'
import './assistant.css'

const route = useRoute()
</script>

<template>
  <RouterView :key="route.path" />
</template>
