<script setup>
import HoursFields from './HoursFields.vue'
import LocationFields from './LocationFields.vue'

const form = defineModel({ type: Object, required: true })
defineProps({ approved: Boolean })
</script>

<template>
  <div class="field-grid">
    <label class="form-field">机构名称<input v-model.trim="form.name" required maxlength="120" /></label>
    <LocationFields v-model="form" :readonly="approved" />
    <label class="form-field">时区<input v-model.trim="form.timeZone" :readonly="approved" required maxlength="64" placeholder="Asia/Shanghai" /></label>
    <label class="form-field">联系人<input v-model.trim="form.contactName" required maxlength="80" /></label>
    <label class="form-field">联系电话<input v-model.trim="form.contactPhone" required type="tel" maxlength="32" /></label>
    <label class="form-field field-wide">机构介绍<textarea v-model.trim="form.description" required maxlength="4000" rows="4" /></label>
  </div>
  <fieldset class="hours-fields">
    <legend>营业时间</legend>
    <HoursFields v-model="form.hours" />
  </fieldset>
</template>
