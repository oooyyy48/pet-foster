<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { species } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { getService, saveService } from './api'

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const blank = { name: '', petSpecies: '', nightlyPrice: '', defaultCapacity: 0, description: '' }
const form = ref({ ...blank })
const { data, pending, error, reload } = useRead(id, (id, signal) => id ? getService(id, signal) : null)
const { pending: saving, error: saveError, notice, run } = useWrite()
watch(data, (item) => {
  form.value = item ? Object.fromEntries(Object.keys(blank).map((field) => [field, item[field]])) : { ...blank }
})

function submit() {
  return run(async (signal) => {
    const currentId = id.value
    const result = await saveService(currentId, { ...form.value, nightlyPrice: String(form.value.nightlyPrice) }, signal)
    if (!currentId) await router.replace({ name: 'institution-capacity', params: { id: result.id } })
  }, '套餐已保存。')
}
</script>

<template>
  <RouterLink :to="{ name: 'institution-services' }">返回寄养套餐</RouterLink>
  <h1 data-page-enter="shell">{{ id ? '编辑套餐' : '新建套餐' }}</h1>
  <ReadState page-entrance :pending="pending" :error="error" private-resource @retry="reload">
    <form class="work-form work-section" data-page-enter="body" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="saving">
        <div class="field-grid">
          <label class="form-field">套餐名称<input v-model.trim="form.name" required maxlength="120" /></label>
          <label class="form-field">宠物类型
            <select v-model="form.petSpecies" required>
              <option value="" disabled>请选择</option>
              <option v-if="form.petSpecies && !species.some((item) => item.value === form.petSpecies)" :value="form.petSpecies">{{ form.petSpecies }}</option>
              <option v-for="item in species" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="form-field">每晚价格（元）<input v-model="form.nightlyPrice" required inputmode="decimal" pattern="[0-9]{1,8}(\.[0-9]{1,2})?" /></label>
          <label class="form-field">默认日容量<input v-model="form.defaultCapacity" type="number" required min="0" max="2147483647" step="1" /></label>
          <label class="form-field field-wide">服务说明<textarea v-model.trim="form.description" required maxlength="4000" rows="4" /></label>
        </div>
        <WriteState :error="saveError" :notice="notice" />
        <button class="button button-primary" type="submit">{{ id ? '保存套餐' : '创建并设置日容量' }}</button>
      </fieldset>
    </form>
  </ReadState>
</template>
