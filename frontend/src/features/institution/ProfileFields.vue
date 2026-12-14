<script setup>
import { computed } from 'vue'
import { Building2, Clock3, LockKeyhole, MapPin } from 'lucide-vue-next'
import HoursFields from './HoursFields.vue'
import LocationFields from './LocationFields.vue'

const form = defineModel({ type: Object, required: true })
const openDays = computed(() => Object.values(form.value.hours).filter(day => day.open).length)
</script>

<template>
  <section id="profile-basics" class="profile-card" tabindex="-1">
    <h2><Building2 :size="20" aria-hidden="true" />基本资料</h2>
    <div class="basics-grid">
      <label class="form-field field-wide">机构名称<input v-model.trim="form.name" required maxlength="120" /></label>
      <label class="form-field">联系人<input v-model.trim="form.contactName" required maxlength="80" /></label>
      <label class="form-field">联系电话<input v-model.trim="form.contactPhone" required type="tel" maxlength="32" /></label>
      <div class="form-field field-wide intro-field">
        <div><label for="profile-intro">机构介绍</label><small>{{ form.description.length }} / 4000</small></div>
        <textarea id="profile-intro" v-model.trim="form.description" required maxlength="4000" rows="6" placeholder="介绍寄养环境、照护方式和接待须知" />
      </div>
    </div>
  </section>
  <section id="profile-hours" class="profile-card" tabindex="-1" aria-labelledby="hours-title">
    <div class="profile-row">
      <h2 id="hours-title"><Clock3 :size="20" aria-hidden="true" />营业时间</h2>
      <small role="status">每周营业 {{ openDays }} 天</small>
    </div>
    <HoursFields v-model="form.hours" />
  </section>
  <section id="profile-location" class="profile-card" tabindex="-1">
    <div class="profile-row">
      <h2><MapPin :size="20" aria-hidden="true" />机构位置</h2>
      <small><LockKeyhole :size="14" aria-hidden="true" />已审核 · 只读</small>
    </div>
    <div class="location-grid">
      <LocationFields v-model="form" readonly plain />
      <label class="form-field">时区<input v-model.trim="form.timeZone" readonly required maxlength="64" placeholder="Asia/Shanghai" /></label>
    </div>
  </section>
</template>

<style scoped>
#profile-basics { display: flex; flex-direction: column; }
.basics-grid { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); flex: 1; grid-template-rows: auto auto 1fr; gap: 1.1rem; }
.intro-field { grid-template-rows: auto 1fr; }
.intro-field > div { display: flex; justify-content: space-between; align-items: center; }
.intro-field label { font-weight: inherit; }
small { display: flex; align-items: center; gap: .35rem; font-weight: 450; color: var(--muted); font-size: .85rem; font-variant-numeric: tabular-nums; }
#profile-location { grid-column: 1 / -1; }
.location-grid { display: grid; grid-template-columns: 3fr 1fr; gap: 1rem; align-items: start; }
.location-grid :deep(.field-grid) { max-width: none; grid-template-columns: repeat(3, minmax(0,1fr)); margin: 0; }
.location-grid :deep(.field-wide) { grid-column: 1 / -1; }
.location-grid :deep(.location-fields) { grid-column: auto; }
#profile-hours { container-type: inline-size; }
#profile-hours :deep(.hours-list) { border-top: 0; }
#profile-hours :deep(.hours-day) { grid-template-columns: minmax(6rem, 1fr) minmax(0, 17.5rem); gap: .4rem; }
#profile-hours :deep(.hours-day:last-child) { border: none; }
#profile-hours :deep(.hours-times input) { min-width: 0; min-height: 38px; width: auto; flex: 1; padding-inline: .35rem; }
#profile-hours :deep(.hours-closed) { font-size: .88rem; }
@container profile (max-width: 46rem) {
  .location-grid { grid-template-columns: minmax(0,1fr); }
}
@container profile (max-width: 32rem) {
  .basics-grid, .location-grid :deep(.field-grid) { grid-template-columns: minmax(0,1fr); }
}
@container (max-width: 24rem) {
  #profile-hours :deep(.hours-day) { grid-template-columns: auto minmax(0,1fr); }
  #profile-hours :deep(.hours-times) { gap: .25rem; font-size: .86rem; }
  #profile-hours :deep(.hours-switch) { gap: .4rem; font-size: .9rem; }
  #profile-hours :deep(.hours-times input:first-child) { flex: 1.45; }
}
@container (max-width: 18rem) {
  #profile-hours :deep(.hours-day.is-open) { grid-template-columns: 1fr; padding-bottom: .6rem; }
}
</style>
