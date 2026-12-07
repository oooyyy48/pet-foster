<script setup>
import { computed, nextTick, onMounted, ref, useId, watch } from 'vue'
import { Clock3, MapPin, Star, X } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { useRead } from '@/shared/composables/request'
import { speciesName } from '@/shared/lib/fields'
import { days } from '@/features/institution/fields'
import FavoriteToggle from '@/features/community/FavoriteToggle.vue'
import AvailabilityPanel from './AvailabilityPanel.vue'
import { institutionDetail, publicImage } from './api'

const props = defineProps({
  item: { type: Object, required: true },
  dates: { type: Object, required: true },
})
const emit = defineEmits(['close'])
const dialog = ref()
const heading = ref()
const closing = ref(false)
const active = ref(0)
const headingId = useId()
const id = computed(() => props.item.id)
const { data, pending, error, reload } = useRead(id, institutionDetail)
const photos = computed(() => (data.value?.environmentImages || []).map(publicImage).filter(Boolean))
const stay = computed(() => props.dates.checkIn && props.dates.checkOut ? props.dates : {})
const hasStay = computed(() => !!(props.dates.checkIn && props.dates.checkOut))
watch(id, () => { active.value = 0 })

onMounted(() => {
  dialog.value.showModal()
  heading.value.focus({ preventScroll: true })
})

async function close() {
  if (closing.value) return
  const modal = dialog.value
  closing.value = true
  await nextTick()
  // Background tabs may never advance the exit animation, so cap the wait.
  await Promise.race([
    Promise.allSettled(modal.getAnimations().map((animation) => animation.finished)),
    new Promise((resolve) => setTimeout(resolve, 300)),
  ])
  if (modal.open) modal.close()
  emit('close')
}

function backdropClose(event) {
  if (event.target === dialog.value) close()
}

function hours(key) {
  const value = data.value?.openingHours?.[key]
  return !value || value === 'CLOSED' ? '休息' : value
}
</script>

<template>
  <dialog ref="dialog" class="quick-view" :class="{ 'is-closing': closing }" :aria-labelledby="headingId"
    @cancel.prevent="close" @click="backdropClose">
    <header class="quick-header">
      <div class="quick-title">
        <h2 :id="headingId" ref="heading" tabindex="-1">{{ data?.name || item.name }}</h2>
        <p>
          <span class="quick-rating"><Star :size="15" aria-hidden="true" />{{ item.ratingCount ? Number(item.ratingAvg).toFixed(1) + ' 分 · ' + item.ratingCount + ' 条评价' : '暂无评分' }}</span>
          <span v-if="item.minNightlyPrice != null"><MoneyAmount :value="item.minNightlyPrice" /> 起 / 晚</span>
        </p>
      </div>
      <button type="button" class="quick-close" aria-label="关闭" :disabled="closing" @click="close"><X :size="20" aria-hidden="true" /></button>
    </header>

    <div class="quick-content" :inert="closing">
      <ReadState :pending="pending" :error="error" @retry="reload">
        <template v-if="data">
          <section class="quick-gallery" :class="{ 'quick-gallery-empty': !photos.length }" aria-label="寄养环境">
            <template v-if="photos.length">
              <img class="quick-photo" :src="photos[active]" :alt="data.name + ' 环境照片 ' + (active + 1)" />
              <div v-if="photos.length > 1" class="quick-thumbs" role="group" aria-label="选择环境照片">
                <button v-for="(url, index) in photos" :key="url" type="button" :aria-pressed="index === active"
                  :aria-label="'查看环境照片 ' + (index + 1)" @click="active = index">
                  <img :src="url" alt="" loading="lazy" />
                </button>
              </div>
            </template>
            <div v-else class="quick-placeholder"><span aria-hidden="true">{{ data.name.slice(0, 1) }}</span><p>机构暂未上传环境照片</p></div>
          </section>

          <div class="quick-main">
            <div class="quick-meta">
              <p class="quick-address"><MapPin :size="16" aria-hidden="true" />{{ data.address }}<template v-if="item.distanceKm != null"> · 距你 {{ Number(item.distanceKm).toFixed(1) }} 公里</template></p>
              <FavoriteToggle :key="data.id" :id="data.id" />
            </div>

            <section class="quick-section">
              <h3>机构介绍</h3>
              <p class="preserve-lines">{{ data.description }}</p>
            </section>

            <section class="quick-section">
              <h3>寄养服务</h3>
              <p v-if="!hasStay" class="quick-hint">在搜索中选择入住和离店日期后，可在这里直接查看各套餐的剩余名额。</p>
              <StatusBlock v-if="!data.services.length" title="暂无公开寄养服务" />
              <ul v-else class="quick-services">
                <li v-for="service in data.services" :key="service.id">
                  <div class="service-head">
                    <h4>{{ service.name }}</h4>
                    <span class="service-species">{{ speciesName(service.petSpecies) }}</span>
                  </div>
                  <p class="service-price"><MoneyAmount :value="service.nightlyPrice" /> / 晚</p>
                  <p v-if="service.description" class="preserve-lines">{{ service.description }}</p>
                  <AvailabilityPanel v-if="hasStay" :id="service.id" :dates="dates" />
                  <RouterLink class="button button-primary" :to="{ name: 'customer-booking', params: { serviceId: service.id }, query: stay }">预约准备</RouterLink>
                </li>
              </ul>
            </section>

            <section class="quick-section">
              <h3><Clock3 :size="17" aria-hidden="true" />营业时间</h3>
              <dl class="quick-hours">
                <div v-for="([key, label]) in days" :key="key" :class="{ closed: hours(key) === '休息' }"><dt>{{ label }}</dt><dd>{{ hours(key) }}</dd></div>
              </dl>
              <p class="quick-hint">机构时区 {{ data.timeZone }}</p>
            </section>
          </div>
        </template>
      </ReadState>
    </div>

    <footer class="quick-footer" :inert="closing">
      <RouterLink class="button button-quiet" :to="{ name: 'institution-detail', params: { id: item.id }, query: stay }">查看完整主页与评价</RouterLink>
    </footer>
  </dialog>
</template>

<style scoped>
.quick-view {
  position: fixed;
  width: min(54rem, calc(100% - 2rem));
  max-height: min(56rem, calc(100dvh - 2rem));
  padding: 0;
  margin: auto;
  overflow: hidden;
  color: var(--ink);
  background: var(--paper);
  border: 1px solid rgb(89 74 53 / .18);
  border-radius: 20px;
  box-shadow: 0 30px 80px -20px rgb(28 34 25 / .45);
}
.quick-view[open] { display: flex; flex-direction: column; animation: quick-in 280ms cubic-bezier(.16, 1, .3, 1) both; }
.quick-view[open]::backdrop { background: rgb(28 34 25 / .5); backdrop-filter: blur(3px); animation: quick-fade 220ms ease-out both; }
.quick-view[open].is-closing { animation: quick-out 150ms ease-in both; }
.quick-view[open].is-closing::backdrop { animation: quick-fade 150ms ease-in reverse both; }
.quick-header, .quick-footer {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: .9rem clamp(1rem, 3vw, 1.6rem);
  background: var(--surface);
}
.quick-header { border-bottom: 1px solid var(--line); }
.quick-footer { justify-content: flex-end; border-top: 1px solid var(--line); }
.quick-title { min-width: 0; }
.quick-title h2 { font-size: clamp(1.25rem, 3vw, 1.6rem); overflow-wrap: anywhere; }
.quick-title h2:focus { outline: none; }
.quick-title p { display: flex; flex-wrap: wrap; gap: .25rem 1rem; margin-top: .2rem; font-size: .9rem; }
.quick-rating { display: inline-flex; align-items: center; gap: .3rem; }
.quick-rating svg { color: #c98a14; fill: currentColor; }
.quick-title .money-amount { color: var(--accent); font-weight: 700; }
.quick-close {
  display: grid;
  flex: none;
  place-items: center;
  width: 44px;
  height: 44px;
  padding: 0;
  color: var(--ink);
  background: transparent;
  border: 1px solid var(--line);
  border-radius: 50%;
  cursor: pointer;
}
.quick-close:hover { background: var(--accent-soft); border-color: var(--accent); }
.quick-content { overflow: auto; overscroll-behavior: contain; scrollbar-color: var(--line) transparent; }
.quick-content > .status-block { margin: 1.25rem; }
.quick-gallery { padding: clamp(1rem, 3vw, 1.6rem) clamp(1rem, 3vw, 1.6rem) 0; }
.quick-photo { width: 100%; aspect-ratio: 16 / 9; object-fit: cover; border-radius: 14px; background: var(--tint); }
.quick-thumbs { display: flex; gap: .5rem; margin-top: .6rem; overflow-x: auto; padding-bottom: .2rem; }
.quick-thumbs button {
  flex: none;
  width: 5.2rem;
  aspect-ratio: 4 / 3;
  padding: 0;
  overflow: hidden;
  border: 2px solid transparent;
  border-radius: 9px;
  background: var(--tint);
  cursor: pointer;
  opacity: .7;
  transition: opacity .2s ease, border-color .2s ease;
}
.quick-thumbs button:hover { opacity: 1; }
.quick-thumbs button[aria-pressed="true"] { opacity: 1; border-color: var(--accent); }
.quick-thumbs img { width: 100%; height: 100%; object-fit: cover; }
.quick-placeholder {
  display: grid;
  place-content: center;
  justify-items: center;
  gap: .3rem;
  aspect-ratio: 16 / 6;
  border-radius: 14px;
  background: linear-gradient(140deg, #e7eedd, #f3e6d2 70%);
}
.quick-placeholder span { font-size: 3rem; font-weight: 750; line-height: 1; color: #56704c; font-family: "Noto Serif SC", "Songti SC", serif; }
.quick-placeholder p { font-size: .86rem; }
.quick-main { display: grid; gap: 1.4rem; padding: 1.1rem clamp(1rem, 3vw, 1.6rem) 1.6rem; }
.quick-meta { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; }
.quick-address { display: flex; align-items: center; gap: .35rem; color: var(--ink); overflow-wrap: anywhere; }
.quick-address svg { flex: none; color: var(--accent); }
.quick-section h3 { display: flex; align-items: center; gap: .4rem; margin: 0 0 .55rem; font-size: 1.08rem; }
.quick-section h3 svg { color: var(--accent); }
.quick-section > p.preserve-lines { color: var(--ink); line-height: 1.75; }
.quick-hint { font-size: .86rem; margin-bottom: .6rem; }
.quick-services { display: grid; gap: .8rem; padding: 0; margin: 0; list-style: none; }
.quick-services li { padding: 1rem 1.1rem; background: var(--surface); border: 1px solid rgb(89 74 53 / .15); border-radius: 12px; }
.quick-services li > p { margin-top: .3rem; font-size: .92rem; }
.quick-services .button { margin-top: .75rem; }
.service-head { display: flex; align-items: center; justify-content: space-between; gap: .75rem; }
.service-head h4 { margin: 0; font-size: 1rem; overflow-wrap: anywhere; }
.service-species { flex: none; padding: .1rem .55rem; border-radius: 999px; background: var(--accent-soft); color: var(--accent); font-size: .8rem; font-weight: 650; }
.service-price { color: var(--ink); }
.service-price .money-amount { font-weight: 700; color: var(--accent); }
.quick-hours { display: grid; grid-template-columns: repeat(auto-fill, minmax(8.5rem, 1fr)); gap: .45rem; margin: 0; }
.quick-hours div { padding: .45rem .7rem; border-radius: 9px; background: var(--surface); border: 1px solid rgb(89 74 53 / .12); }
.quick-hours dt { font-size: .8rem; color: var(--muted); }
.quick-hours dd { margin: 0; font-weight: 650; font-variant-numeric: tabular-nums; }
.quick-hours .closed dd { color: var(--muted); font-weight: 500; }
@keyframes quick-in { from { opacity: 0; transform: translateY(14px) scale(.975); } }
@keyframes quick-out { to { opacity: 0; transform: translateY(8px) scale(.985); } }
@keyframes quick-fade { from { opacity: 0; } }
@media (max-width: 600px) {
  .quick-view { width: calc(100% - 1rem); max-height: calc(100dvh - 1rem); border-radius: 16px; }
}
@media (prefers-reduced-motion: reduce) {
  .quick-view[open], .quick-view[open]::backdrop, .quick-view[open].is-closing, .quick-view[open].is-closing::backdrop { animation-duration: 1ms; }
}
</style>
