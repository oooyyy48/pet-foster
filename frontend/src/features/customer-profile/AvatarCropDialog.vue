<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'

const props = defineProps({ source: { type: HTMLImageElement, required: true }, saving: Boolean, error: Object })
const emit = defineEmits(['close', 'save', 'crop-change'])
const dialog = ref()
const stage = ref()
const encoding = ref(false)
const encodeError = ref('')
const shortest = Math.min(props.source.naturalWidth, props.source.naturalHeight)
const width = props.source.naturalWidth / shortest
const height = props.source.naturalHeight / shortest
const crop = reactive({ size: 0.85, x: (width - 0.85) / 2, y: (height - 0.85) / 2 })
watch(crop, () => emit('crop-change'))
const busy = computed(() => props.saving || encoding.value)
const selection = computed(() => ({
  left: crop.x / width * 100 + '%',
  top: crop.y / height * 100 + '%',
  width: crop.size / width * 100 + '%',
  height: crop.size / height * 100 + '%',
}))
let drag

onMounted(() => dialog.value.showModal())

function move(x, y) {
  crop.x = Math.max(0, Math.min(x, width - crop.size))
  crop.y = Math.max(0, Math.min(y, height - crop.size))
}

function resize(event) {
  const previous = crop.size
  crop.size = Number(event.target.value) / 100
  const shift = (previous - crop.size) / 2
  move(crop.x + shift, crop.y + shift)
}

function beginDrag(event) {
  if (event.button !== 0 || drag || busy.value) return
  event.currentTarget.focus({ preventScroll: true })
  const bounds = stage.value.getBoundingClientRect()
  const scale = width / bounds.width
  if (!event.target.closest('.crop-selection')) {
    move((event.clientX - bounds.left) * scale - crop.size / 2,
      (event.clientY - bounds.top) * scale - crop.size / 2)
  }
  drag = { id: event.pointerId, x: crop.x, y: crop.y, clientX: event.clientX, clientY: event.clientY, scale }
  event.currentTarget.setPointerCapture(event.pointerId)
}

function dragCrop(event) {
  if (drag?.id !== event.pointerId) return
  move(drag.x + (event.clientX - drag.clientX) * drag.scale,
    drag.y + (event.clientY - drag.clientY) * drag.scale)
}

function endDrag(event) {
  if (drag?.id === event.pointerId) drag = null
}

function moveWithKeys(event) {
  if (busy.value) return
  const directions = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }
  const direction = directions[event.key]
  if (!Array.isArray(direction)) return
  event.preventDefault()
  const step = event.shiftKey ? .1 : .02
  move(crop.x + step * direction[0], crop.y + step * direction[1])
}

function close() {
  if (!busy.value) emit('close')
}

async function save() {
  if (busy.value) return
  encodeError.value = ''
  encoding.value = true
  try {
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = Math.min(512, Math.max(1, Math.round(crop.size * shortest)))
    const context = canvas.getContext('2d')
    context.imageSmoothingQuality = 'high'
    context.drawImage(props.source, crop.x * shortest, crop.y * shortest,
      crop.size * shortest, crop.size * shortest, 0, 0, canvas.width, canvas.height)
    const blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/png'))
    if (!blob) throw new Error('Crop encoding failed')
    emit('save', new File([blob], 'avatar.png', { type: 'image/png' }))
  } catch {
    encodeError.value = '无法裁剪这张图片，请重新选择。'
  } finally {
    encoding.value = false
  }
}
</script>

<template>
  <dialog ref="dialog" class="crop-dialog" aria-labelledby="avatar-crop-heading" @cancel.prevent="close" @keydown.esc.stop>
    <h2 id="avatar-crop-heading">裁剪头像</h2>
    <p id="avatar-crop-hint">拖动方框或用方向键移动，再调整裁剪大小。</p>
    <div ref="stage" class="crop-stage" :style="{ '--image-aspect': width / height, '--image-width': source.naturalWidth + 'px' }"
      tabindex="0" role="group" aria-label="裁剪区域"
      aria-describedby="avatar-crop-hint" @pointerdown="beginDrag" @pointermove="dragCrop"
      @lostpointercapture="endDrag" @keydown="moveWithKeys">
      <img :src="source.src" alt="" draggable="false" />
      <span class="crop-selection" :style="selection" aria-hidden="true"></span>
    </div>
    <label class="crop-size">
      <span>裁剪大小</span>
      <input type="range" min="10" max="100" step="1" :value="Math.round(crop.size * 100)"
        :aria-valuetext="Math.round(crop.size * 100) + '%'" :disabled="busy" @input="resize" />
      <span aria-hidden="true">{{ Math.round(crop.size * 100) }}%</span>
    </label>
    <p v-if="encodeError || error" class="form-error" role="alert">{{ encodeError || error.message }}</p>
    <div class="crop-actions">
      <button type="button" class="button button-quiet" :disabled="busy" @click="close">取消</button>
      <button type="button" class="button button-primary" :disabled="busy" @click="save">{{ busy ? '正在保存…' : '保存头像' }}</button>
    </div>
  </dialog>
</template>

<style scoped>
.crop-dialog {
  width: min(31rem, 100% - 1.5rem);
  max-height: calc(100dvh - 1.5rem);
  padding: clamp(1rem, 4vw, 1.5rem);
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
  color: var(--ink);
  overscroll-behavior: contain;
}
.crop-dialog::backdrop { background: rgb(32 36 28 / .58); }
h2 { margin: 0; font-size: 1.3rem; }
#avatar-crop-hint { margin: .35rem 0 1rem; color: var(--muted); }
.crop-stage {
  position: relative;
  width: min(100%, var(--image-width), calc(min(21rem, 48dvh) * var(--image-aspect)));
  overflow: hidden;
  margin-inline: auto;
  background: var(--accent-soft);
  touch-action: none;
  cursor: move;
}
.crop-stage img { display: block; width: 100%; height: auto; }
.crop-selection {
  position: absolute;
  border: 2px solid white;
  box-shadow: 0 0 0 100vmax rgb(20 24 18 / .6);
  background:
    linear-gradient(to right, transparent calc(33.33% - .5px), rgb(255 255 255 / .7) 33.33%, transparent calc(33.33% + .5px),
      transparent calc(66.67% - .5px), rgb(255 255 255 / .7) 66.67%, transparent calc(66.67% + .5px)),
    linear-gradient(to bottom, transparent calc(33.33% - .5px), rgb(255 255 255 / .7) 33.33%, transparent calc(33.33% + .5px),
      transparent calc(66.67% - .5px), rgb(255 255 255 / .7) 66.67%, transparent calc(66.67% + .5px));
}
.crop-size {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) 3.25rem;
  align-items: center;
  gap: .75rem;
  margin-top: .75rem;
  font-size: .9rem;
}
.crop-size input { width: 100%; min-height: 44px; padding: 0; accent-color: var(--accent); }
.crop-size span:last-child { text-align: right; font-variant-numeric: tabular-nums; }
.crop-actions { display: flex; justify-content: end; gap: .65rem; margin-top: .75rem; }
</style>
