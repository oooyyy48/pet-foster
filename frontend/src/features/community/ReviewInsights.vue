<script setup>
import { computed, ref } from 'vue'
import { ChevronDown, Star } from 'lucide-vue-next'
import cat from '@/shared/assets/intro-cat.png'
import dog from '@/shared/assets/intro-dog.png'

const props = defineProps({ admin: Boolean, summary: Object, failed: Boolean })
const expanded = ref(false)
const average = computed(() => props.summary?.averageStars == null ? null : Math.round(props.summary.averageStars * 10) / 10)
const buckets = ['fiveStars', 'fourStars', 'threeStars', 'twoStars', 'oneStar']
const rows = computed(() => buckets.map((key, index) => {
  const count = props.summary?.[key]
  const ratio = props.summary?.visible ? (count ?? 0) / props.summary.visible : 0
  return { stars: 5 - index, count, ratio }
}))
</script>

<template>
  <aside class="rv-insights" aria-labelledby="rv-score-label" :class="{ expanded }">
    <div class="rv-score">
      <div>
        <h2 id="rv-score-label">{{ admin ? '平台平均评分' : '机构评分' }}</h2>
        <div class="rv-grade">
          <strong>{{ average?.toFixed(1) ?? '—' }}</strong>
          <span class="rv-stars" aria-hidden="true">
            <span v-for="n in 5" :key="n" class="rv-star">
              <Star />
              <Star v-if="average > n - 1" class="filled" :style="{ clipPath: `inset(0 ${Math.max(0, (n - average) * 100)}% 0 0)` }" />
            </span>
          </span>
        </div>
      </div>
      <img :src="admin ? dog : cat" alt="" width="112" height="112" />
      <button v-if="!failed" type="button" class="rv-expand" aria-controls="rv-distribution" :aria-expanded="expanded" @click="expanded = !expanded">
        星级分布 <ChevronDown :size="16" aria-hidden="true" />
      </button>
    </div>
    <p v-if="failed" class="rv-unavailable">评分暂不可用，请刷新重试。</p>
    <div v-else id="rv-distribution" class="rv-distribution">
      <div>
        <h3>星级分布</h3>
        <ul>
          <li v-for="row in rows" :key="row.stars">
            <span>{{ row.stars }} 星</span>
            <span class="rv-track" aria-hidden="true"><i :style="{ transform: `scaleX(${row.ratio})` }" /></span>
            <span>{{ row.count ?? '—' }}</span>
          </li>
        </ul>
        <p>仅统计展示中的 {{ summary?.visible ?? '—' }} 条评价</p>
      </div>
    </div>
  </aside>
</template>
