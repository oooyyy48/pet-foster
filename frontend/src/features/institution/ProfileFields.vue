<script setup>
import { days } from './fields'

const form = defineModel({ type: Object, required: true })
defineProps({ approved: Boolean })
</script>

<template>
  <div class="field-grid">
    <label class="form-field">机构名称<input v-model.trim="form.name" required maxlength="120" /></label>
    <label class="form-field">城市编码<input v-model.trim="form.cityCode" required pattern="[0-9]{6}" maxlength="6" inputmode="numeric" placeholder="例如 310101" /></label>
    <label class="form-field field-wide">地址<input v-model.trim="form.address" required maxlength="255" /></label>
    <label class="form-field">经度<input v-model="form.longitude" type="number" required min="-180" max="180" step="0.000001" /></label>
    <label class="form-field">纬度<input v-model="form.latitude" type="number" required min="-90" max="90" step="0.000001" /></label>
    <label class="form-field">时区<input v-model.trim="form.timeZone" :readonly="approved" required maxlength="64" placeholder="Asia/Shanghai" /></label>
    <label class="form-field">联系人<input v-model.trim="form.contactName" required maxlength="80" /></label>
    <label class="form-field">联系电话<input v-model.trim="form.contactPhone" required type="tel" maxlength="32" /></label>
    <label class="form-field field-wide">机构介绍<textarea v-model.trim="form.description" required maxlength="4000" rows="4" /></label>
  </div>
  <fieldset class="hours-fields">
    <legend>营业时间</legend>
    <div class="hours-row" v-for="([day, label]) in days" :key="day">
      <span>{{ label }}</span>
      <label><input v-model="form.hours[day].open" type="checkbox" :aria-label="label + '营业'" /> 营业</label>
      <template v-if="form.hours[day].open">
        <input v-model="form.hours[day].from" required type="time" :aria-label="label + '开始营业'" />
        <input v-model="form.hours[day].to" required inputmode="numeric" pattern="(([01][0-9]|2[0-3]):[0-5][0-9]|24:00)" :aria-label="label + '结束营业'" placeholder="18:00" />
      </template>
    </div>
  </fieldset>
</template>
