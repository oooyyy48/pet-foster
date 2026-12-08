<script setup>
import { computed, defineAsyncComponent, reactive, ref } from 'vue'
import { MapPin } from 'lucide-vue-next'
import { addressAt, locationPoint } from '@/shared/maps/amap'

const props = defineProps({ current: { type: Object, required: true }, previous: Object, change: Boolean })
const ReviewLocationMap = defineAsyncComponent(() => import('./ReviewLocationMap.vue'))
const mapOpen = ref(false)
const lookups = reactive({})
const locations = computed(() => [
  ...(props.previous ? [{ label: props.change ? '原公开位置' : '上一批位置', location: props.previous, previous: true }] : []),
  { label: props.change ? '拟变更位置' : '本次送审位置', location: props.current, previous: false },
])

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
  <section class="work-section" aria-label="地点核对" data-page-enter="body">
    <div class="location-review-heading">
      <div><h2>地点核对</h2><p>地图和反查仅供参考，以本次送审快照为准。</p></div>
      <button v-if="locations.some(({ location }) => locationPoint(location))" type="button" class="button button-quiet"
        :aria-expanded="mapOpen" @click="mapOpen = !mapOpen">
        <MapPin :size="16" aria-hidden="true" /> {{ mapOpen ? '隐藏审核地图' : '查看审核地图' }}
      </button>
    </div>
    <ReviewLocationMap v-if="mapOpen" :locations="locations" />
    <div class="location-comparison">
      <article v-for="entry in locations" :key="entry.label">
        <h3>{{ entry.label }}</h3>
        <dl class="data-list">
          <dt>申报地址</dt><dd>{{ entry.location.address || '未记录' }}</dd>
          <dt>行政区编码</dt><dd>{{ entry.location.cityCode || '未记录' }}</dd>
          <dt>经度 / 纬度</dt><dd>{{ entry.location.longitude ?? '—' }} / {{ entry.location.latitude ?? '—' }}</dd>
        </dl>
        <template v-if="locationPoint(entry.location)">
          <button type="button" class="button button-quiet" :disabled="lookups[entry.label]?.pending" @click="lookup(entry)">
            {{ lookups[entry.label]?.pending ? '正在反查…' : '反查点位附近地址' }}
          </button>
          <p v-if="lookups[entry.label]?.result" class="lookup" role="status">
            高德附近地址：{{ lookups[entry.label].result.address }}（{{ lookups[entry.label].result.cityCode }}）
          </p>
          <p v-else-if="lookups[entry.label]?.failed" class="lookup" role="status">暂时无法反查，可使用送审文字资料继续审核。</p>
        </template>
        <p v-else class="lookup">历史坐标未复核，仅保留原始数值，不绘制点位。</p>
      </article>
    </div>
  </section>
</template>

<style scoped>
.location-review-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: .6rem; flex-wrap: wrap; }
.location-review-heading p, .lookup { font-size: .9rem; color: var(--muted); }
.location-review-heading .button { display: inline-flex; align-items: center; gap: .35rem; }
.location-comparison { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 17rem), 1fr)); gap: .8rem; margin-top: .8rem; }
.location-comparison article { padding: .85rem; min-width: 0; border: 1px solid var(--line); border-radius: 10px; }
.location-comparison h3 { font-size: 1rem; }
.location-comparison .data-list { margin-block: .6rem; }
.location-comparison dd { overflow-wrap: anywhere; }
.lookup { margin-top: .45rem; }
</style>
