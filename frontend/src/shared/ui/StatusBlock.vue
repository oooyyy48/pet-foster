<script setup>
defineProps({
  kind: { type: String, default: 'empty' },
  title: { type: String, required: true },
  message: { type: String, default: '' },
  requestId: { type: String, default: '' },
})
</script>

<template>
  <section class="status-block" :class="'status-' + kind">
    <div :role="kind === 'error' ? 'alert' : 'status'" :aria-busy="kind === 'loading'">
      <h2>{{ title }}</h2>
      <p v-if="message">{{ message }}</p>
      <p v-if="requestId" class="status-reference">请求编号 {{ requestId }}</p>
    </div>
    <div v-if="$slots.default" class="actions"><slot /></div>
  </section>
</template>
