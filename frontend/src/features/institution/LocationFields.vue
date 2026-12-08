<script setup>
import { computed, defineAsyncComponent, nextTick, ref } from 'vue'
import { MapPin } from 'lucide-vue-next'
import { GCJ02, locationPoint } from '@/shared/maps/amap'
import { locationKey, validLocation } from './profile-form'

const form = defineModel({ type: Object, required: true })
const props = defineProps({ readonly: Boolean, plain: Boolean })
const LocationPicker = defineAsyncComponent(() => import('./LocationPicker.vue'))
const pickerOpen = ref(false)
const pickerTrigger = ref(null)
const manualReady = computed(() => validLocation(form.value))
const confirmed = computed(() => form.value.locationConfirmation === locationKey(form.value))
const legacy = computed(() => props.readonly && form.value.coordinateSystem !== GCJ02)

function confirmManual() {
  if (manualReady.value) form.value.locationConfirmation = locationKey(form.value)
}

async function closePicker() {
  pickerOpen.value = false
  await nextTick()
  pickerTrigger.value?.focus()
}

function applySelection(location) {
  Object.assign(form.value, location, { coordinateSystem: GCJ02 })
  confirmManual()
  closePicker()
}
</script>

<template>
  <fieldset class="location-fields field-wide" :class="{ 'is-plain': plain }">
    <legend>机构位置</legend>
    <div v-if="!readonly" class="location-actions">
      <p>标注实际寄养入口。地图不可用时，也可手填 GCJ‑02（高德）坐标。</p>
      <button ref="pickerTrigger" class="button button-quiet" type="button" :aria-expanded="pickerOpen" @click="pickerOpen = !pickerOpen">
        <MapPin :size="16" aria-hidden="true" /> {{ pickerOpen ? '收起地图' : '在地图上选点' }}
      </button>
    </div>
    <LocationPicker v-if="pickerOpen && !readonly" :address="form.address" :point="locationPoint(form)"
      @confirm="applySelection" @close="closePicker" />
    <div class="field-grid">
      <label class="form-field field-wide">地址<input v-model.trim="form.address" required maxlength="255" :readonly="readonly" /></label>
      <label class="form-field">城市编码<input v-model.trim="form.cityCode" required pattern="[0-9]{6}" maxlength="6" inputmode="numeric" placeholder="六位行政区编码" :readonly="readonly" /></label>
      <label class="form-field">{{ legacy ? '原始经度（未复核）' : '经度（GCJ‑02）' }}<input v-model="form.longitude" inputmode="decimal" type="number" required min="-180" max="180" step="0.000001" :readonly="readonly" /></label>
      <label class="form-field">{{ legacy ? '原始纬度（未复核）' : '纬度（GCJ‑02）' }}<input v-model="form.latitude" inputmode="decimal" type="number" required min="-90" max="90" step="0.000001" :readonly="readonly" /></label>
    </div>
    <div v-if="!readonly" class="location-actions">
      <p role="status">{{ confirmed ? '位置已确认。修改地址或坐标后需重新确认。' : manualReady ? '请核对地址与点位是否一致，再确认位置。' : '选点或填完整地址、编码和坐标后即可确认。' }}</p>
      <button v-if="!confirmed" type="button" class="button button-quiet" :disabled="!manualReady" @click="confirmManual">确认手填位置</button>
    </div>
    <p v-else class="location-note">需要更新地址或坐标？请在下方提交改址申请。</p>
  </fieldset>
</template>

<style scoped>
.location-fields { display: grid; gap: .85rem; min-inline-size: 0; padding: .8rem; border: 1px solid var(--line); border-radius: 10px; }
.location-fields legend { padding-inline: .35rem; font-weight: 650; }
.location-fields.is-plain { padding: 0; border: 0; margin: 0; }
.is-plain legend { position: absolute; width: 1px; height: 1px; padding: 0; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.location-actions { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .55rem; }
.location-actions p, .location-note { font-size: .88rem; color: var(--muted); }
.location-actions .button { display: inline-flex; gap: .4rem; align-items: center; flex: none; }
</style>
