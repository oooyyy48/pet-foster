<script setup>
import { Upload, X } from 'lucide-vue-next'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'

defineProps({
  title: { type: String, required: true },
  hint: { type: String, required: true },
  addLabel: { type: String, required: true },
  icon: { type: [Object, Function], required: true },
  items: { type: Array, default: () => [] },
  max: { type: Number, required: true },
  disabled: Boolean,
  message: { type: String, default: '' },
})
const emit = defineEmits(['add', 'remove'])

function pick(event) {
  const files = Array.from(event.target.files)
  event.target.value = ''
  if (files.length) emit('add', files)
}
</script>

<template>
  <div class="pkg-photo-group">
    <div class="pkg-photo-heading">
      <span><component :is="icon" :size="17" aria-hidden="true" />{{ title }}</span>
      <small aria-live="polite">{{ items.length }} / {{ max }} 张</small>
    </div>
    <p class="pkg-photo-hint">{{ hint }}</p>
    <label class="pkg-photo-upload" :class="{ full: items.length >= max }">
      <Upload :size="17" aria-hidden="true" />
      <span>{{ items.length >= max ? '已达上传上限' : addLabel }}</span>
      <small>JPG、PNG、WebP，可多选</small>
      <input type="file" :aria-label="addLabel" accept="image/jpeg,image/png,image/webp" multiple
        :disabled="disabled || items.length >= max" @change="pick" />
    </label>
    <p v-if="message" class="pkg-photo-message" role="status">{{ message }}</p>
    <ul v-if="items.length" class="pkg-photo-grid plain-list">
      <li v-for="(photo, index) in items" :key="photo.key">
        <div class="pkg-photo-tile">
          <img v-if="photo.preview" :src="photo.preview" :alt="photo.name || title + ' ' + (index + 1)" />
          <PrivateMedia v-else :id="photo.id" :label="title + ' ' + (index + 1)" eager expandable />
          <button type="button" class="pkg-photo-remove" :disabled="disabled"
            :aria-label="'移除' + title + ' ' + (index + 1)" title="移除" @click="emit('remove', index)">
            <X :size="15" aria-hidden="true" />
          </button>
        </div>
      </li>
    </ul>
  </div>
</template>
