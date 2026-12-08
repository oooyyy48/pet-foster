<script setup>
import { computed } from 'vue'
import { MapPin, Star } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { publicImage } from './api'

const props = defineProps({
  item: { type: Object, required: true },
  to: { type: Object, required: true },
})
const emit = defineEmits(['open'])
const cover = computed(() => props.item.coverImage ? publicImage(props.item.coverImage) : undefined)
const rated = computed(() => props.item.ratingCount > 0)

// Plain clicks open the centered quick view; modified clicks keep the link's new-tab behaviour.
function open(event, navigate) {
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return navigate(event)
  event.preventDefault()
  emit('open', props.item, event.currentTarget)
}
</script>

<template>
  <article class="institution-card">
    <div class="card-media">
      <img v-if="cover" :src="cover" alt="" loading="lazy" decoding="async" />
      <div v-else class="card-placeholder" aria-hidden="true">
        <span>{{ item.name.slice(0, 1) }}</span>
        <small>暂无门店照片</small>
      </div>
      <span class="card-badge" :class="{ 'card-badge-new': !rated }">
        <template v-if="rated"><Star :size="14" aria-hidden="true" />{{ Number(item.ratingAvg).toFixed(1) }}<small>· {{ item.ratingCount }} 条评价</small></template>
        <template v-else>暂无评分</template>
      </span>
    </div>
    <div class="card-body">
      <h3>
        <RouterLink v-slot="{ href, navigate }" :to="to" custom>
          <a :href="href" class="card-link" @click="open($event, navigate)">{{ item.name }}</a>
        </RouterLink>
      </h3>
      <p class="card-address">
        <MapPin :size="15" aria-hidden="true" />
        <span>{{ item.address }}</span>
        <span v-if="item.distanceKm != null" class="card-distance">{{ Number(item.distanceKm).toFixed(1) }} 公里</span>
      </p>
      <p v-if="item.summary" class="card-summary">{{ item.summary }}</p>
      <div class="card-footer">
        <p v-if="item.minNightlyPrice != null" class="card-price"><MoneyAmount :value="item.minNightlyPrice" /><span> 起 / 晚</span></p>
        <span class="card-more" aria-hidden="true">查看详情</span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.institution-card {
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  background: var(--surface);
  border: 1px solid rgb(89 74 53 / .14);
  border-radius: 16px;
  box-shadow: 0 1px 2px rgb(49 38 21 / .05);
  transition: transform .28s cubic-bezier(.22, 1, .36, 1), box-shadow .28s ease, border-color .28s ease;
}
.institution-card:hover, .institution-card:focus-within {
  transform: translateY(-3px);
  border-color: rgb(56 81 57 / .35);
  box-shadow: 0 14px 32px -14px rgb(49 38 21 / .32);
}
.card-media { position: relative; aspect-ratio: 4 / 3; overflow: hidden; background: var(--tint); }
.card-media img { width: 100%; height: 100%; object-fit: cover; transition: transform .6s cubic-bezier(.22, 1, .36, 1); }
.institution-card:hover .card-media img { transform: scale(1.045); }
.card-placeholder {
  height: 100%;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: .2rem;
  color: #56704c;
  background:
    radial-gradient(circle at 22% 18%, rgb(255 255 255 / .7), transparent 42%),
    linear-gradient(140deg, #e7eedd, #f3e6d2 70%);
}
.card-placeholder span { font-size: 3.2rem; font-weight: 750; line-height: 1; font-family: "Noto Serif SC", "Songti SC", serif; }
.card-placeholder small { font-size: .78rem; color: #6f7a63; letter-spacing: .08em; }
.card-badge {
  position: absolute;
  top: .75rem;
  left: .75rem;
  display: inline-flex;
  align-items: center;
  gap: .25rem;
  padding: .22rem .6rem;
  border-radius: 999px;
  background: rgb(255 253 248 / .94);
  color: var(--ink);
  font-size: .86rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  box-shadow: 0 2px 10px rgb(49 38 21 / .14);
}
.card-badge svg { color: #c98a14; fill: currentColor; }
.card-badge small { color: var(--muted); font-weight: 500; font-size: .78rem; }
.card-badge-new { color: var(--muted); font-weight: 600; }
.card-body { display: flex; flex-direction: column; flex: 1; gap: .45rem; padding: 1rem 1.1rem 1.05rem; }
.card-body h3 { margin: 0; font-size: 1.14rem; line-height: 1.35; }
.card-link {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  color: var(--ink);
  text-decoration: none;
  overflow-wrap: anywhere;
}
.card-link::after { content: ''; position: absolute; inset: 0; z-index: 1; border-radius: inherit; }
.card-link:focus-visible { outline: none; }
.institution-card:has(.card-link:focus-visible) { outline: 3px solid #526c40; outline-offset: 3px; }
.card-address { display: flex; align-items: center; gap: .3rem; min-width: 0; font-size: .88rem; }
.card-address svg { flex: none; color: var(--accent); }
.card-address span:first-of-type { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.card-distance { flex: none; margin-left: auto; padding-left: .5rem; color: var(--accent); font-weight: 650; font-variant-numeric: tabular-nums; }
.card-summary {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: .9rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.card-footer {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: .75rem;
  margin-top: auto;
  padding-top: .7rem;
  border-top: 1px dashed rgb(89 74 53 / .2);
}
.card-price { color: var(--ink); }
.card-price .money-amount { font-size: 1.2rem; font-weight: 750; color: var(--accent); }
.card-price span { font-size: .84rem; color: var(--muted); }
.card-more { color: var(--accent); font-size: .88rem; font-weight: 650; white-space: nowrap; }
.card-more::after { content: ' →'; display: inline-block; transition: transform .25s ease; }
.institution-card:hover .card-more::after { transform: translateX(3px); }
@media (prefers-reduced-motion: reduce) {
  .institution-card, .card-media img, .card-more::after { transition: none; }
  .institution-card:hover, .institution-card:focus-within { transform: none; }
  .institution-card:hover .card-media img { transform: none; }
}
</style>
