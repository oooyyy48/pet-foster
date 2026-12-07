<script setup>
import { computed } from 'vue'
import { ArrowUpRight, Clock3, HeartOff, Loader2, MapPin, Star } from 'lucide-vue-next'
import { publicImage } from '@/features/catalog/api'
import { isBookable, ratingValue } from './favorites-presentation'

const props = defineProps({
  item: { type: Object, required: true },
  index: { type: Number, default: 0 },
  opening: Boolean,
  busy: Boolean,
})
const emit = defineEmits(['open', 'remove'])

const cover = computed(() => (props.item.coverImage ? publicImage(props.item.coverImage) : undefined))
const rating = computed(() => ratingValue(props.item))
const bookable = computed(() => isBookable(props.item))
const initial = computed(() => (props.item.name || '·').trim().slice(0, 1))
const favoritedAt = computed(() => {
  if (!props.item.favoritedAt) return ''
  const date = new Date(props.item.favoritedAt)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'numeric', day: 'numeric' }).format(date)
})

function open(event, navigate) {
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return navigate(event)
  event.preventDefault()
  emit('open', props.item)
}
</script>

<template>
  <article class="fav-card" :class="{ 'is-opening': opening }" :style="{ '--i': index }">
    <RouterLink v-slot="{ href, navigate }" custom :to="{ name: 'institution-detail', params: { id: item.institutionId } }">
      <a :href="href" class="fav-stretch" :aria-label="'查看 ' + item.name" @click="open($event, navigate)"></a>
    </RouterLink>

    <div class="fav-media">
      <img v-if="cover" :src="cover" alt="" loading="lazy" decoding="async" />
      <div v-else class="fav-placeholder" aria-hidden="true">
        <span>{{ initial }}</span>
        <small>暂无门店照片</small>
      </div>
      <span class="fav-availability" :class="{ 'is-closed': !bookable }">
        <i aria-hidden="true"></i>{{ bookable ? '可预约' : '暂不可订' }}
      </span>
      <button type="button" class="fav-remove" :disabled="busy" :aria-label="'取消收藏 ' + item.name" @click.stop="emit('remove', item)">
        <HeartOff :size="16" aria-hidden="true" />
        <span>取消收藏</span>
      </button>
      <div v-if="opening" class="fav-opening" aria-live="polite">
        <Loader2 class="fav-spin" :size="18" aria-hidden="true" />
        <span>正在打开机构主页…</span>
      </div>
    </div>

    <div class="fav-body">
      <div class="fav-title">
        <h2>{{ item.name }}</h2>
        <span v-if="rating !== null" class="fav-rating">
          <Star :size="14" aria-hidden="true" />{{ rating.toFixed(1) }}<small>{{ item.ratingCount }} 条</small>
        </span>
        <span v-else class="fav-rating is-empty">暂无评分</span>
      </div>

      <p v-if="item.summary" class="fav-summary">{{ item.summary }}</p>
      <p v-else class="fav-summary is-empty">机构尚未填写简介，可进入主页了解服务详情。</p>

      <p class="fav-address">
        <MapPin :size="15" aria-hidden="true" />
        <span>{{ item.address }}</span>
      </p>

      <div class="fav-foot">
        <p v-if="bookable" class="fav-price">
          <span class="fav-price-label">每晚</span>
          <span class="fav-price-value">¥{{ Number(item.minNightlyPrice).toFixed(0) }}</span>
          <span class="fav-price-unit">起</span>
        </p>
        <p v-else class="fav-price is-muted">暂无可订套餐</p>
        <span class="fav-enter">进入主页<ArrowUpRight :size="15" aria-hidden="true" /></span>
      </div>

      <p v-if="favoritedAt" class="fav-since">
        <Clock3 :size="13" aria-hidden="true" />收藏于 {{ favoritedAt }}
      </p>
    </div>
  </article>
</template>
