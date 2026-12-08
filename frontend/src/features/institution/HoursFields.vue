<script setup>
import { days } from './fields'

const hours = defineModel({ type: Object, required: true })
const presets = [
  ['工作日营业', ['MON', 'TUE', 'WED', 'THU', 'FRI']],
  ['每天营业', days.map(([day]) => day)],
]

function applyPreset(openDays) {
  for (const [day] of days) hours.value[day].open = openDays.includes(day)
}
</script>

<template>
  <div class="hours-editor">
    <div class="hours-toolbar">
      <div class="hours-presets" role="group" aria-label="快速设置营业日">
        <button v-for="([label, openDays]) in presets" :key="label" class="hours-preset" type="button" @click="applyPreset(openDays)">{{ label }}</button>
      </div>
      <slot />
    </div>
    <ul class="hours-list plain-list">
      <li v-for="([day, label]) in days" :key="day" class="hours-day" :class="{ 'is-open': hours[day].open }">
        <label class="hours-switch">
          <input v-model="hours[day].open" type="checkbox" role="switch" :aria-label="label + '营业'" />
          <span class="hours-track" aria-hidden="true"></span>
          <span class="hours-name">{{ label }}</span>
        </label>
        <div class="hours-range">
          <Transition name="hours-swap" mode="out-in">
            <div v-if="hours[day].open" class="hours-times">
              <input v-model="hours[day].from" required type="time" :aria-label="label + '开始营业'" />
              <span aria-hidden="true">至</span>
              <input v-model="hours[day].to" required inputmode="numeric" pattern="(([01][0-9]|2[0-3]):[0-5][0-9]|24:00)" :aria-label="label + '结束营业'" placeholder="18:00" />
            </div>
            <span v-else class="hours-closed">休息</span>
          </Transition>
        </div>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.hours-editor { display: grid; gap: .75rem; }
.hours-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: .6rem 1rem; }
.hours-presets { display: flex; flex-wrap: wrap; gap: .45rem; }
.hours-preset {
  min-height: 34px; padding: .25rem .8rem; border: 1px solid var(--line); border-radius: 999px;
  background: var(--surface); color: var(--ink); font: inherit; font-size: .86rem; cursor: pointer;
  transition: background-color .16s ease, border-color .16s ease, scale .12s ease;
}
.hours-preset:hover { border-color: var(--accent); background: var(--accent-soft); }
.hours-preset:active { scale: .97; }
.hours-list { display: grid; margin: 0; border-top: 1px solid var(--line); }
.hours-day {
  display: grid; grid-template-columns: 7.5rem minmax(0, 1fr); align-items: center; gap: .75rem;
  min-height: 54px; border-bottom: 1px solid var(--line);
}
.hours-switch { position: relative; display: flex; align-items: center; gap: .65rem; min-height: 44px; cursor: pointer; }
.hours-switch input { position: absolute; inset: 0; z-index: 1; width: 100%; height: 100%; margin: 0; opacity: 0; cursor: pointer; }
.hours-track {
  position: relative; flex: none; width: 38px; height: 22px; border-radius: 999px; background: #cfc5b6;
  transition: background-color .2s ease;
}
.hours-track::after {
  content: ''; position: absolute; top: 3px; left: 3px; width: 16px; height: 16px; border-radius: 50%;
  background: #fff; box-shadow: 0 1px 2px rgb(41 44 35 / .25);
  transition: translate .24s cubic-bezier(.22, 1, .36, 1);
}
.hours-switch input:checked + .hours-track { background: var(--accent); }
.hours-switch input:checked + .hours-track::after { translate: 16px 0; }
.hours-switch input:focus-visible + .hours-track { outline: 3px solid #526c40; outline-offset: 3px; }
.hours-name { font-weight: 650; color: var(--muted); transition: color .2s ease; }
.is-open .hours-name { color: var(--ink); }
.hours-range { min-width: 0; }
.hours-times { display: flex; align-items: center; gap: .5rem; }
.hours-times span { color: var(--muted); font-size: .88rem; }
.hours-times input { width: 7.5rem; min-height: 38px; padding: .3rem .55rem; font-variant-numeric: tabular-nums; }
.hours-closed { color: var(--muted); font-size: .9rem; }
.hours-swap-enter-active { transition: opacity .18s ease, translate .22s cubic-bezier(.22, 1, .36, 1); }
.hours-swap-leave-active { transition: opacity .1s ease-in; }
.hours-swap-enter-from { opacity: 0; translate: -6px 0; }
.hours-swap-leave-to { opacity: 0; }
@media (max-width: 540px) {
  .hours-day { grid-template-columns: auto minmax(0, 1fr); gap: .6rem; }
  .hours-switch { gap: .5rem; }
  .hours-times { gap: .3rem; }
  .hours-times input { width: auto; flex: 1; min-width: 0; padding-inline: .4rem; }
}
@media (prefers-reduced-motion: reduce) {
  .hours-track::after { transition: none; }
  .hours-preset:active { scale: none; }
  .hours-swap-enter-from { translate: none; }
}
</style>
