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
const blank = {
  name: '', petSpecies: '', nightlyPrice: '', defaultCapacity: 0, description: '',
  customRule: false, beforeCheckInRatio: '', afterCheckInRatio: '',
}
const form = ref({ ...blank })
const { data, pending, error, reload } = useRead(id, (id, signal) => id ? getService(id, signal) : null)
const { pending: saving, error: saveError, notice, run } = useWrite()
watch(data, (item) => {
  form.value = item ? {
    name: item.name,
    petSpecies: item.petSpecies,
    nightlyPrice: item.nightlyPrice,
    defaultCapacity: item.defaultCapacity,
    description: item.description,
    customRule: !!item.cancellationRuleOverride,
    beforeCheckInRatio: item.cancellationRuleOverride?.beforeCheckInRatio ?? '',
    afterCheckInRatio: item.cancellationRuleOverride?.afterCheckInRatio ?? '',
  } : { ...blank }
})

function submit() {
  return run(async (signal) => {
    const currentId = id.value
    const { customRule, beforeCheckInRatio, afterCheckInRatio, ...fields } = form.value
    const payload = {
      ...fields,
      nightlyPrice: String(fields.nightlyPrice),
      cancellationRuleOverride: customRule
        ? { beforeCheckInRatio, afterCheckInRatio }
        : null,
    }
    const result = await saveService(currentId, payload, signal)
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
          <label class="form-field">退款规则
            <select v-model="form.customRule">
              <option :value="false">使用平台默认规则</option>
              <option :value="true">自定义本套餐规则</option>
            </select>
          </label>
          <template v-if="form.customRule">
            <label class="form-field">入住前退款比例（0–1）<input v-model="form.beforeCheckInRatio" type="number" min="0" max="1" step="any" required /></label>
            <label class="form-field">入住后退款比例（0–1）<input v-model="form.afterCheckInRatio" type="number" min="0" max="1" step="any" required /></label>
          </template>
          <label class="form-field field-wide">服务说明<textarea v-model.trim="form.description" required maxlength="4000" rows="4" /></label>
        </div>
        <p class="field-hint">退款比例取 0–1，例如 0.5 表示可退 50%。自定义规则只影响保存后创建的订单，已创建的订单保留原规则快照。</p>
        <WriteState :error="saveError" :notice="notice" />
        <button class="button button-primary" type="submit">{{ id ? '保存套餐' : '创建并设置日容量' }}</button>
      </fieldset>
    </form>
  </ReadState>
</template>
