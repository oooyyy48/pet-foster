<script setup>
import { computed, ref } from 'vue'
import { ChevronLeft, ChevronRight, ImageOff, Images, UtensilsCrossed, X } from 'lucide-vue-next'
import { publicImage } from './api'

const props = defineProps({
  environmentImages: { type: Array, default: () => [] },
  foodImages: { type: Array, default: () => [] },
  name: { type: String, default: '寄养套餐' },
  compact: Boolean,
})
const groups = computed(() => [
  { key: 'environment', label: '环境照片', icon: Images, images: (props.environmentImages || []).map(publicImage).filter(Boolean) },
  { key: 'food', label: '饮食图片', icon: UtensilsCrossed, images: (props.foodImages || []).map(publicImage).filter(Boolean) },
].filter((group) => group.images.length))
const total = computed(() => groups.value.reduce((sum, group) => sum + group.images.length, 0))
const viewer = ref()
const activeKey = ref('')
const imageIndex = ref(0)
const viewerFailed = ref(false)
const broken = ref(new Set())
const activeGroup = computed(() => groups.value.find((group) => group.key === activeKey.value) || groups.value[0])
const activeImages = computed(() => activeGroup.value?.images || [])
const activeImage = computed(() => activeImages.value[imageIndex.value])
const activeLabel = computed(() => activeGroup.value?.label || '环境与饮食图片')
const activeAlt = computed(() => props.name + ' ' + activeLabel.value + ' ' + (imageIndex.value + 1))

function isBroken(url) {
  return broken.value.has(url)
}

function markBroken(url) {
  broken.value = new Set(broken.value).add(url)
}

function openViewer(group, position = 0) {
  activeKey.value = group.key
  imageIndex.value = Math.min(position, group.images.length - 1)
  viewerFailed.value = false
  if (!viewer.value.open) viewer.value.showModal()
}

function chooseGroup(group) {
  activeKey.value = group.key
  imageIndex.value = 0
  viewerFailed.value = false
}

function move(step) {
  if (activeImages.value.length < 2) return
  imageIndex.value = (imageIndex.value + step + activeImages.value.length) % activeImages.value.length
  viewerFailed.value = false
}
</script>

<template>
  <div v-if="groups.length" class="service-media" :class="{ 'is-compact': compact }">
    <button v-if="compact" type="button" class="button button-quiet service-media-trigger" @click="openViewer(groups[0])">
      <Images :size="17" aria-hidden="true" />查看环境与饮食图片<span class="service-media-total">{{ total }} 张</span>
    </button>
    <div v-else class="service-media-groups">
      <section v-for="group in groups" :key="group.key" class="service-media-group" :aria-label="name + ' ' + group.label">
        <header>
          <component :is="group.icon" :size="15" aria-hidden="true" />
          <span>{{ group.label }}</span>
          <small>{{ group.images.length }} 张</small>
        </header>
        <div class="service-media-thumbs">
          <button v-for="(src, index) in group.images.slice(0, 3)" :key="src" type="button"
            :aria-label="'查看' + name + group.label + '第 ' + (index + 1) + ' 张'" @click="openViewer(group, index)">
            <img v-if="!isBroken(src)" :src="src" :alt="name + ' ' + group.label + ' ' + (index + 1)" @error="markBroken(src)" />
            <span v-else class="service-media-unavailable"><ImageOff :size="16" aria-hidden="true" />加载失败</span>
          </button>
          <button v-if="group.images.length > 3" type="button" class="service-media-more"
            :aria-label="'查看' + name + group.label + '全部 ' + group.images.length + ' 张'" @click="openViewer(group)">
            +{{ group.images.length - 3 }}
          </button>
        </div>
      </section>
    </div>
    <dialog ref="viewer" class="service-media-dialog" :aria-label="name + ' 环境与饮食图片'"
      @keydown.left.prevent="move(-1)" @keydown.right.prevent="move(1)" @click.self="viewer.close()">
      <header class="service-media-dialog-head">
        <div><small>套餐图片</small><h2>{{ name }}</h2></div>
        <button type="button" class="service-media-close" aria-label="关闭图片" autofocus @click="viewer.close()">
          <X :size="19" aria-hidden="true" />
        </button>
      </header>
      <div v-if="groups.length > 1" class="service-media-tabs">
        <button v-for="group in groups" :key="group.key" type="button" :aria-pressed="group.key === activeGroup?.key"
          @click="chooseGroup(group)">
          <component :is="group.icon" :size="15" aria-hidden="true" />{{ group.label }}<span>{{ group.images.length }}</span>
        </button>
      </div>
      <div class="service-media-stage">
        <img v-if="activeImage && !viewerFailed" :key="activeImage" :src="activeImage" :alt="activeAlt" @error="viewerFailed = true" />
        <p v-else role="alert"><ImageOff :size="25" aria-hidden="true" />图片加载失败</p>
      </div>
      <footer class="service-media-viewer-bar">
        <span class="service-media-viewer-label">{{ activeLabel }}</span>
        <div>
          <button type="button" aria-label="上一张图片" :disabled="activeImages.length < 2" @click="move(-1)">
            <ChevronLeft :size="20" aria-hidden="true" />
          </button>
          <span aria-live="polite">{{ imageIndex + 1 }} / {{ activeImages.length }}</span>
          <button type="button" aria-label="下一张图片" :disabled="activeImages.length < 2" @click="move(1)">
            <ChevronRight :size="20" aria-hidden="true" />
          </button>
        </div>
      </footer>
    </dialog>
  </div>
</template>

<style scoped>
.service-media { margin-top: .85rem; }
.is-compact { margin-top: .75rem; }
.service-media-trigger { display: inline-flex; align-items: center; gap: .45rem; }
.service-media-total { margin-left: .15rem; color: var(--muted); font-size: .78rem; }
.service-media-groups { display: flex; flex-wrap: wrap; align-items: flex-start; gap: .65rem 1.4rem; }
.service-media-group { min-width: 0; }
.service-media-group header, .service-media-dialog-head, .service-media-tabs, .service-media-viewer-bar,
.service-media-viewer-bar div, .service-media-viewer-bar button {
  display: flex; align-items: center;
}
.service-media-group header { gap: .35rem; width: fit-content; color: var(--muted); font-size: .8rem; }
.service-media-group header svg { color: var(--accent); }
.service-media-group header span { color: var(--ink); font-weight: 600; }
.service-media-group header small { margin-left: .1rem; font-size: .72rem; }
.service-media-thumbs { display: flex; flex-wrap: wrap; gap: .35rem; margin-top: .35rem; }
.service-media-thumbs button {
  display: grid; place-items: center; width: 4.6rem; height: 3.4rem; padding: 0; overflow: hidden;
  border: 1px solid var(--line); border-radius: 8px; background: var(--tint); cursor: zoom-in;
}
.service-media-thumbs img { display: block; width: 100%; height: 100%; object-fit: cover; transition: transform .3s cubic-bezier(.22, 1, .36, 1); }
.service-media-thumbs button:hover img { transform: scale(1.04); }
.service-media-thumbs button:focus-visible, .service-media-trigger:focus-visible, .service-media-dialog button:focus-visible {
  outline: 2px solid var(--accent); outline-offset: 2px;
}
.service-media-thumbs .service-media-more { color: var(--accent); background: var(--accent-soft); font-size: .82rem; font-weight: 650; }
.service-media-unavailable { display: grid; justify-items: center; gap: .1rem; color: var(--muted); font-size: .64rem; }
dialog.service-media-dialog {
  width: min(54rem, calc(100vw - 2rem)); max-width: none; max-height: calc(100dvh - 2rem); margin: auto; padding: 1rem;
  overflow: auto; color: var(--ink); background: var(--surface); border: 1px solid var(--line); border-radius: 18px;
  box-shadow: 0 24px 70px rgb(22 29 21 / 28%);
}
dialog.service-media-dialog[open] { display: flex; flex-direction: column; gap: .8rem; }
dialog.service-media-dialog::backdrop { background: rgb(12 18 14 / 76%); }
.service-media-dialog-head { justify-content: space-between; align-items: flex-start; gap: 1rem; }
.service-media-dialog-head small { color: var(--muted); font-size: .72rem; }
.service-media-dialog-head h2 { margin-top: .15rem; font-size: 1.12rem; }
.service-media-close {
  display: grid; place-items: center; flex: none; width: 2.5rem; height: 2.5rem; padding: 0;
  color: var(--ink); background: var(--tint); border: 0; border-radius: 50%; cursor: pointer;
}
.service-media-close:hover { color: white; background: var(--accent); }
.service-media-tabs { flex-wrap: wrap; gap: .45rem; }
.service-media-tabs button {
  display: inline-flex; align-items: center; gap: .35rem; padding: .45rem .7rem; border: 1px solid var(--line);
  border-radius: 999px; color: var(--muted); background: var(--surface); font-size: .8rem; cursor: pointer;
}
.service-media-tabs button[aria-pressed="true"] { color: var(--accent); background: var(--accent-soft); border-color: var(--accent); font-weight: 600; }
.service-media-tabs button span { color: inherit; opacity: .7; font-size: .72rem; }
.service-media-stage { display: grid; place-items: center; flex: 1 1 auto; min-height: 12rem; overflow: hidden; border-radius: 12px; background: var(--tint); }
.service-media-stage img { display: block; width: 100%; max-height: calc(100dvh - 19rem); object-fit: contain; }
.service-media-stage p { display: grid; justify-items: center; gap: .5rem; padding: 2rem; color: var(--muted); text-align: center; }
.service-media-viewer-bar { justify-content: space-between; gap: .75rem; flex-wrap: wrap; }
.service-media-viewer-label { color: var(--muted); font-size: .82rem; }
.service-media-viewer-bar div { gap: .6rem; }
.service-media-viewer-bar button {
  display: grid; place-items: center; width: 2.45rem; height: 2.45rem; padding: 0; border: 1px solid var(--line);
  border-radius: 50%; color: var(--ink); background: var(--surface); cursor: pointer;
}
.service-media-viewer-bar button:not(:disabled):hover { color: white; background: var(--accent); border-color: var(--accent); }
.service-media-viewer-bar button:disabled { opacity: .4; cursor: default; }
.service-media-viewer-bar span { min-width: 3.2rem; color: var(--muted); font-size: .8rem; text-align: center; }
:global(html:has(.service-media-dialog[open])) { overflow: hidden; }
@media (max-width: 560px) {
  .service-media-thumbs button { width: 4.15rem; height: 3.1rem; }
  dialog.service-media-dialog { width: calc(100vw - 1rem); max-height: calc(100dvh - 1rem); padding: .85rem; }
  .service-media-stage img { max-height: calc(100dvh - 21rem); }
}
@media (prefers-reduced-motion: no-preference) {
  .service-media-thumbs img { transition: transform .3s cubic-bezier(.22, 1, .36, 1); }
  .service-media-stage img { animation: service-media-reveal .22s ease-out; }
  @keyframes service-media-reveal { from { opacity: .45; } }
}
@media (prefers-reduced-motion: reduce) {
  .service-media-thumbs img { transition: none; }
}
</style>
