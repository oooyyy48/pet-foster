<script setup>
import { ref } from 'vue'
import { ElInput } from 'element-plus'
import { Eye, EyeOff, KeyRound, LockKeyhole } from 'lucide-vue-next'

defineProps({
  label: { type: String, required: true },
  disabled: Boolean,
  autocomplete: { type: String, required: true },
})
const value = defineModel({ type: String, required: true })
const visible = ref(false)
</script>

<template>
  <ElInput v-model="value" :type="visible ? 'text' : 'password'" :disabled="disabled"
    :prefix-icon="autocomplete === 'off' ? KeyRound : LockKeyhole"
    :autocomplete="autocomplete" autocapitalize="none" :spellcheck="false">
    <template #suffix>
      <button class="auth-visibility" type="button" :disabled="disabled"
        :aria-label="(visible ? '隐藏' : '显示') + label" @mousedown.prevent @click="visible = !visible">
        <component :is="visible ? EyeOff : Eye" :size="18" aria-hidden="true" />
      </button>
    </template>
  </ElInput>
</template>
