<script setup>
import { computed, defineAsyncComponent, reactive, ref } from 'vue'
import { CheckCircle2, ChevronDown, Compass, LoaderCircle, MapPin, TriangleAlert } from 'lucide-vue-next'
import { addressAt, locationPoint } from '@/shared/maps/amap'

const props = defineProps({ current: { type: Object, required: true }, previous: Object, change: Boolean })
const ReviewLocationMap = defineAsyncComponent(() => import('./ReviewLocationMap.vue'))
const mapOpen = ref(false)
const lookups = reactive({})
const locations = computed(() => [
  ...(props.previous ? [{ label: props.change ? '原公开位置' : '上一批位置', location: props.previous, previous: true }] : []),
  { label: props.change ? '拟变更位置' : '本次送审位置', location: props.current, previous: false },
])
const hasPoint = computed(() => locations.value.some(({ location }) => locationPoint(location)))

async function lookup({ label, location }) {
  const point = locationPoint(location)
  if (!point) return
  lookups[label] = { pending: true }
  try {
    const result = await addressAt(point)
    lookups[label] = result ? { result } : { failed: true }
  } catch {
    lookups[label] = { failed: true }
  }
}
</script>

<template>
  <section class="review-card" aria-label="地点核对" data-page-enter="body">
    <div class="location-review-heading">
      <div class="section-title-group">
        <span class="section-icon" aria-hidden="true"><MapPin :size="17" /></span>
        <div>
          <h2>地点核对</h2>
          <p>地图和反查仅供参考，以本次送审快照为准。</p>
        </div>
      </div>
      <button v-if="hasPoint" type="button" class="button button-quiet map-toggle" :class="{ 'is-open': mapOpen }"
        :aria-expanded="mapOpen" @click="mapOpen = !mapOpen">
        <MapPin :size="16" aria-hidden="true" />
        <span>{{ mapOpen ? '隐藏审核地图' : '查看审核地图' }}</span>
        <ChevronDown class="map-toggle-chevron" :size="15" aria-hidden="true" />
      </button>
    </div>

    <Transition name="map-panel">
      <div v-if="mapOpen" class="map-panel-wrap">
        <ReviewLocationMap :locations="locations" />
      </div>
    </Transition>

    <div class="location-comparison" :class="{ 'is-single': locations.length === 1 }">
      <article v-for="entry in locations" :key="entry.label" class="location-item" :class="{ 'is-previous': entry.previous }">
        <header class="location-item-head">
          <span class="location-dot" aria-hidden="true"></span>
          <h3>{{ entry.label }}</h3>
          <span class="location-role">{{ entry.previous ? '历史参考' : '当前核对' }}</span>
        </header>

        <dl class="location-facts">
          <div>
            <dt>申报地址</dt>
            <dd>{{ entry.location.address || '未记录' }}</dd>
          </div>
          <div>
            <dt>行政区编码</dt>
            <dd class="tabular">{{ entry.location.cityCode || '未记录' }}</dd>
          </div>
          <div>
            <dt>经度 / 纬度</dt>
            <dd class="tabular">{{ entry.location.longitude ?? '—' }} / {{ entry.location.latitude ?? '—' }}</dd>
          </div>
        </dl>

        <div class="location-lookup-area">
          <template v-if="locationPoint(entry.location)">
            <button type="button" class="button button-quiet lookup-btn" :disabled="lookups[entry.label]?.pending" @click="lookup(entry)">
              <LoaderCircle v-if="lookups[entry.label]?.pending" class="spin" :size="15" aria-hidden="true" />
              <Compass v-else :size="15" aria-hidden="true" />
              <span>{{ lookups[entry.label]?.pending ? '正在反查…' : '反查点位附近地址' }}</span>
            </button>
            <p v-if="lookups[entry.label]?.result" class="lookup-feedback" data-tone="ok" role="status">
              <CheckCircle2 :size="15" aria-hidden="true" />
              <span>高德附近地址：{{ lookups[entry.label].result.address }}（{{ lookups[entry.label].result.cityCode }}）</span>
            </p>
            <p v-else-if="lookups[entry.label]?.failed" class="lookup-feedback" data-tone="warn" role="status">
              <TriangleAlert :size="15" aria-hidden="true" />
              <span>暂时无法反查，可使用送审文字资料继续审核。</span>
            </p>
          </template>
          <p v-else class="lookup-unverified">历史坐标未复核，仅保留原始数值，不绘制点位。</p>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.review-card {
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

.location-review-heading {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: .75rem 1rem;
  flex-wrap: wrap;
}
.section-title-group {
  display: flex;
  align-items: start;
  gap: .75rem;
}
.section-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 2.15rem;
  height: 2.15rem;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.location-review-heading h2 {
  font-size: 1.12rem;
  margin: 0;
}
.location-review-heading p {
  margin-top: .15rem;
  font-size: .86rem;
  color: var(--muted);
}
.map-toggle {
  gap: .4rem;
  min-height: 40px;
  padding: .4rem .85rem;
  font-size: .9rem;
}
.map-toggle.is-open {
  background: var(--accent-soft);
  border-color: rgb(56 81 57 / .4);
}
.map-toggle-chevron {
  transition: transform .24s cubic-bezier(.22, 1, .36, 1);
}
.map-toggle.is-open .map-toggle-chevron {
  transform: rotate(180deg);
}

.map-panel-wrap {
  margin-top: .85rem;
}
.map-panel-enter-active {
  transition: opacity .24s ease, transform .26s cubic-bezier(.16, 1, .3, 1);
}
.map-panel-leave-active {
  transition: opacity .16s ease, transform .16s ease;
}
.map-panel-enter-from,
.map-panel-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

.review-card { container-type: inline-size; }
.location-comparison {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: .85rem;
  margin-top: .95rem;
}
.location-comparison.is-single {
  grid-template-columns: minmax(0, 1fr);
}
.location-item {
  display: flex;
  flex-direction: column;
  gap: .75rem;
  min-width: 0;
  padding: .9rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(56 81 57 / .22);
}
.location-item.is-previous {
  border-color: rgb(217 207 193 / .9);
}
.location-item-head {
  display: flex;
  align-items: center;
  gap: .5rem;
}
.location-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
  flex: none;
}
.is-previous .location-dot {
  background: transparent;
  border: 1.5px solid var(--muted);
}
.location-item-head h3 {
  margin: 0;
  font-size: .98rem;
}
.location-role {
  margin-inline-start: auto;
  padding: .12rem .5rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .75rem;
  font-weight: 650;
}
.is-previous .location-role {
  background: var(--tint);
  color: var(--muted);
}

.location-facts {
  display: grid;
  gap: .45rem;
  margin: 0;
}
.location-facts > div {
  display: grid;
  grid-template-columns: 5.5rem minmax(0, 1fr);
  gap: .5rem;
  font-size: .9rem;
}
.location-facts dt {
  color: var(--muted);
  font-weight: 600;
}
.location-facts dd {
  margin: 0;
  color: var(--ink);
  overflow-wrap: anywhere;
}
.tabular {
  font-variant-numeric: tabular-nums;
}

.location-lookup-area {
  margin-top: auto;
  padding-top: .25rem;
}
.lookup-btn {
  gap: .4rem;
  min-height: 38px;
  padding: .35rem .8rem;
  font-size: .86rem;
  background: var(--surface);
}
.lookup-feedback {
  display: flex;
  align-items: start;
  gap: .4rem;
  margin-top: .55rem;
  padding: .55rem .7rem;
  border-radius: 9px;
  font-size: .85rem;
  line-height: 1.45;
  animation: lookup-fade .2s ease-out both;
}
.lookup-feedback[data-tone="ok"] {
  background: var(--accent-soft);
  color: var(--accent);
}
.lookup-feedback[data-tone="warn"] {
  background: #fbeed6;
  color: #71420d;
}
.lookup-feedback svg {
  flex: none;
  margin-top: .15rem;
}
.lookup-unverified {
  font-size: .86rem;
  color: var(--muted);
}

.spin { animation: spin .9s linear infinite; }
@keyframes spin { to { rotate: 360deg; } }
@keyframes lookup-fade { from { opacity: 0; transform: translateY(-4px); } }

@container (max-width: 34rem) {
  .location-comparison { grid-template-columns: minmax(0, 1fr); }
}
@media (prefers-reduced-motion: reduce) {
  .map-toggle-chevron, .map-panel-enter-active, .map-panel-leave-active { transition: none; }
  .spin, .lookup-feedback { animation: none; }
}
</style>
