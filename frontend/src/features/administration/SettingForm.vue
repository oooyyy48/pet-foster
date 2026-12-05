<script setup>
import { computed, ref, shallowRef } from 'vue'
import { ApiError } from '@/shared/api/api-error'
import { useWrite } from '@/shared/composables/request'
import { cents } from '@/shared/lib/money'
import { formatTime } from '@/shared/lib/fields'
import WriteState from '@/shared/ui/WriteState.vue'
import { listSettings, updateSetting } from './api'

const props = defineProps({ setting: { type: Object, required: true } })
const sections = {
  ORDER_PAYMENT_TIMEOUT_MINUTES: ['支付期限', [['value', '分钟', 1, 1440, 1]]],
  DEMO_TOPUP_MAX_AMOUNT: ['单次模拟充值上限', [['value', '金额（元）', .01, 99999999.99, .01]]],
  DEFAULT_CANCELLATION_RULE: ['默认退款规则', [['beforeCheckInRatio', '入住前退款比例', 0, 1, 'any'], ['afterCheckInRatio', '入住后退款比例', 0, 1, 'any']]],
  UPLOAD_LIMITS: ['附件上传限制', [['imageMaxBytes', '图片字节上限', 1, 1073741824, 1], ['videoMaxBytes', '视频字节上限', 1, 1073741824, 1], ['documentMaxBytes', '文档字节上限', 1, 1073741824, 1], ['maxFilesPerRecord', '单条记录附件数量', 1, 100, 1]]],
}
const rounding = { HALF_UP: '四舍五入（半入）', HALF_DOWN: '半舍', HALF_EVEN: '半偶数', UP: '远离零', DOWN: '趋近零', CEILING: '向上取整', FLOOR: '向下取整' }
const section = computed(() => sections[props.setting.key])
const scalar = computed(() => section.value[1][0][0] === 'value')
const isRule = computed(() => props.setting.key === 'DEFAULT_CANCELLATION_RULE')
const draftOf = (setting) => scalar.value ? { value: setting.value } : { ...setting.value }
const current = shallowRef(props.setting)
const draft = ref(section.value ? draftOf(props.setting) : {})
const reason = ref('')
const conflict = ref(false)
const latest = ref(false)
const confirmed = ref(false)
const edited = computed(() => reason.value || JSON.stringify(draft.value) !== JSON.stringify(draftOf(current.value)))
const write = useWrite()

async function refresh(signal) {
  const updated = (await listSettings(signal)).find((item) => item.key === props.setting.key)
  if (!updated) throw new ApiError('MISSING_SETTING', '未找到当前参数，请刷新页面。')
  current.value = updated
  latest.value = true
}
function useLatest() {
  draft.value = draftOf(current.value)
  reason.value = ''
  confirmed.value = false
  conflict.value = false
  latest.value = false
  write.error.value = null
  write.notice.value = ''
}
function submit() {
  return write.run(async (signal) => {
    if (!reason.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写变更原因。')
    if (conflict.value && !confirmed.value) return
    if (props.setting.key === 'DEMO_TOPUP_MAX_AMOUNT' && (cents(draft.value.value) ?? 0n) <= 0n) {
      throw new ApiError('INVALID_AMOUNT', '请输入有效的充值上限，最多两位小数。')
    }
    let value = scalar.value ? Number(draft.value.value) : { ...draft.value }
    if (isRule.value) {
      value = { beforeCheckInRatio: Number(value.beforeCheckInRatio), afterCheckInRatio: Number(value.afterCheckInRatio), roundingMode: value.roundingMode }
    }
    try {
      current.value = await updateSetting(props.setting.key, { value, version: current.value.version, reason: reason.value.trim() }, signal)
      useLatest()
    } catch (error) {
      if (error.code === 'SETTING_VERSION_CONFLICT') {
        conflict.value = true
        latest.value = false
        confirmed.value = false
        await refresh(signal)
      }
      throw error
    }
  }, '平台参数已保存。')
}
</script>

<template>
  <section v-if="section" class="work-section">
    <div class="page-heading"><h2>{{ section[0] }}</h2><span class="order-status">版本 {{ current.version }}</span></div>
    <p>更新时间 {{ formatTime(current.updatedAt, 'Asia/Shanghai') }}</p>
    <form class="work-form" @submit.prevent="submit" @input.capture="confirmed = false">
      <fieldset class="form-reset" :disabled="write.pending.value">
        <div class="field-grid">
          <label v-for="[key, label, min, max, step] in section[1]" :key="key" class="form-field">{{ label }}
            <input v-model="draft[key]" type="number" :min="min" :max="max" :step="step" required />
          </label>
          <label v-if="isRule" class="form-field">舍入方式<select v-model="draft.roundingMode" required>
            <option v-for="(label, key) in rounding" :key="key" :value="key">{{ label }}</option>
          </select></label>
          <label class="form-field field-wide">变更原因<textarea v-model="reason" rows="2" maxlength="1000" required /></label>
        </div>
        <div v-if="conflict && latest" class="work-form">
          <p>请核对服务器版本 {{ current.version }} 后再提交。</p>
          <dl class="data-list">
            <template v-for="[key, label] in section[1]" :key="key"><dt>{{ label }}</dt><dd>{{ scalar ? current.value : current.value[key] }}</dd></template>
            <template v-if="isRule"><dt>舍入方式</dt><dd>{{ rounding[current.value.roundingMode] }}</dd></template>
          </dl>
          <label><input v-model="confirmed" type="checkbox" required @input.stop /> 已核对服务器值，确认提交当前编辑</label>
        </div>
        <button v-else-if="conflict" type="button" class="button button-quiet work-form" @click="write.run(refresh)">重新读取服务器值</button>
        <div class="actions work-form">
          <button class="button button-primary" type="submit" :disabled="conflict && !confirmed">保存{{ section[0] }}</button>
          <button v-if="conflict ? latest : edited" class="button button-quiet" type="button" @click="useLatest">{{ conflict ? '使用服务器值' : '重置编辑' }}</button>
        </div>
      </fieldset>
    </form>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
  </section>
</template>
