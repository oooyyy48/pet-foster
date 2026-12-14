<script setup>
import { computed, ref } from 'vue'
import { ChevronLeft, ChevronRight, Images, Maximize2, X } from 'lucide-vue-next'
import { publicImage } from './api'

const props = defineProps({ images: Array, name: String })
const photos = computed(() => (props.images || []).map(publicImage).filter(Boolean))
const index = ref(0)
const dialog = ref(null)
const failed = ref(false)
const alt = computed(() => props.name + ' 环境照片 ' + (index.value + 1))

function move(step) {
  index.value = (index.value + step + photos.value.length) % photos.value.length
  failed.value = false
}
</script>

<template>
  <section class="gallery" aria-label="寄养环境">
    <div v-if="!photos.length" class="empty"><Images :size="32" aria-hidden="true" />暂无环境照片</div>
    <template v-else>
      <button v-if="!failed" type="button" class="cover" aria-label="放大查看环境照片" @click="dialog.showModal()">
        <img :key="index" :src="photos[index]" :alt="alt" @error="failed = true" />
        <Maximize2 :size="18" aria-hidden="true" />
      </button>
      <div v-else class="empty" role="status">照片加载失败<button type="button" class="button button-quiet" @click="failed = false">重试</button></div>
      <div class="caption">
        <h2><Images :size="17" aria-hidden="true" />寄养环境</h2>
        <span aria-live="polite">{{ index + 1 }} / {{ photos.length }}</span>
      </div>
      <div v-if="photos.length > 1" class="controls">
        <button type="button" aria-label="上一张" @click="move(-1)"><ChevronLeft /></button>
        <button type="button" aria-label="下一张" @click="move(1)"><ChevronRight /></button>
      </div>
      <dialog ref="dialog" aria-label="环境照片大图" @keydown.left.prevent="move(-1)" @keydown.right.prevent="move(1)" @click.self="dialog.close()">
        <button type="button" class="close" aria-label="关闭大图" autofocus @click="dialog.close()"><X /></button>
        <img v-if="!failed" :key="index" :src="photos[index]" :alt="alt" @error="failed = true" />
        <p v-else role="alert">照片加载失败</p>
        <div class="viewer-actions">
          <button v-if="photos.length > 1" type="button" aria-label="上一张" @click="move(-1)"><ChevronLeft /></button>
          <span aria-live="polite">{{ index + 1 }} / {{ photos.length }}</span>
          <button v-if="photos.length > 1" type="button" aria-label="下一张" @click="move(1)"><ChevronRight /></button>
        </div>
      </dialog>
    </template>
  </section>
</template>

<style scoped>
.gallery { position: relative; border-radius: 20px; overflow: hidden; background: var(--tint); min-height: 18rem; }
:global(html:has(.gallery dialog[open])) { overflow: hidden; }
button { display: grid; place-items: center; cursor: pointer; padding: 0; color: white; background: rgb(22 29 21 / 66%); border: none; border-radius: 50%; width: 44px; height: 44px; }
button:hover { background: var(--accent); }
button:focus-visible { outline-color: white; box-shadow: 0 0 0 6px var(--accent); }
.cover, .empty { position: absolute; inset: 0; width: 100%; height: 100%; background: none; border-radius: inherit; }
.cover:focus-visible { outline-offset: -5px; }
.cover img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; }
.cover svg, .close { position: absolute; right: 1rem; top: 1rem; }
.cover svg { box-sizing: content-box; background: rgb(22 29 21 / 58%); padding: .7rem; border-radius: 50%; }
.empty { display: grid; justify-items: center; align-content: center; gap: .75rem; color: var(--muted); }
.empty button { width: auto; border-radius: 8px; padding-inline: 1rem; }
.caption, .controls, .viewer-actions, h2 { display: flex; align-items: center; gap: .5rem; color: white; }
.caption, .controls { position: absolute; bottom: 1rem; }
.caption { left: 1rem; background: rgb(22 29 21 / 70%); padding: .5rem .8rem; border-radius: 24px; font-size: .82rem; pointer-events: none; }
h2 { font-size: .88rem; font-weight: 550; }
.controls { right: 1rem; }
dialog { background: transparent; border: none; width: 100%; height: 100dvh; max-width: none; max-height: none; padding: 4rem 1rem; }
dialog[open] { display: grid; place-items: center; }
dialog::backdrop { background: rgb(12 18 14 / 94%); }
dialog img { max-height: calc(100dvh - 9rem); object-fit: contain; }
dialog p { color: white; }
.viewer-actions { position: absolute; bottom: 1rem; gap: 1rem; }
@media (max-width: 760px) {
  .gallery { min-height: 14rem; aspect-ratio: 1.6; width: 100%; }
  .gallery:has(> .empty:only-child) { min-height: 8rem; aspect-ratio: auto; }
}
@media (max-width: 360px) {
  .caption { left: .4rem; }
  h2 svg { display: none; }
  .controls { right: .4rem; }
}
@media (max-width: 320px) {
  .caption:has(+ .controls) h2 { display: none; }
}
@media (prefers-reduced-motion: no-preference) {
  img, dialog[open] { animation: reveal .25s ease-out; }
  .cover img { transition: transform .45s cubic-bezier(.22,1,.36,1); }
  .cover:hover img { transform: scale(1.025); }
  @keyframes reveal { from { opacity: .35; } }
}
</style>
