<script setup>
import { computed, useId } from 'vue'
import { speciesName } from '@/shared/lib/fields'
import PetPhoto from './PetPhoto.vue'

const props = defineProps({ pet: { type: Object, required: true } })
defineEmits(['open'])
const nameId = useId()
const notes = computed(() => props.pet.specialCareNotes?.trim().replace(/\s+/g, ' '))
</script>

<template>
  <button type="button" class="pet-card" :aria-labelledby="nameId" aria-haspopup="dialog" @click="$emit('open', $event)">
    <PetPhoto :pet="pet" class="pet-card-photo" />
    <span class="pet-card-body">
      <span class="pet-card-header">
        <span :id="nameId" class="pet-card-name">{{ pet.name }}</span>
        <svg class="pet-card-arrow" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"
          stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M4 10h11m-4-4 4 4-4 4" />
        </svg>
      </span>
      <span class="pet-card-breed">{{ speciesName(pet.species) }}{{ pet.breed ? ' · ' + pet.breed : '' }}{{ pet.archivedAt ? ' · 已归档' : '' }}</span>
      <span class="pet-card-notes">
        <span class="pet-card-note-label">特殊照护</span>
        <span class="pet-card-excerpt">{{ notes || '暂无备注' }}</span>
      </span>
    </span>
  </button>
</template>

<style scoped>
.pet-card {
  display: grid;
  grid-template-rows: auto 1fr;
  width: 100%;
  height: 100%;
  padding: 0;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 15px;
  background: var(--surface);
  color: var(--ink);
  text-align: start;
  cursor: pointer;
  transition: border-color 160ms ease;
}
.pet-card:hover { border-color: var(--accent); }
.pet-card-photo { aspect-ratio: 8 / 5; }
.pet-card-body { display: flex; flex-direction: column; gap: .2rem; padding: 1rem 1.05rem 1.1rem; min-width: 0; }
.pet-card-header { display: flex; justify-content: space-between; align-items: start; gap: .65rem; }
.pet-card-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 1.35rem;
  line-height: 1.3;
  letter-spacing: -.02em;
  font-weight: 750;
}
.pet-card-arrow {
  flex: none;
  width: 1.25rem;
  margin-top: .2rem;
  color: var(--accent);
  transition: translate 160ms ease;
}
.pet-card:hover .pet-card-arrow { translate: .18rem; }
.pet-card-breed {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--muted);
  font-size: .9rem;
}
.pet-card-notes {
  display: grid;
  gap: .25rem;
  margin-top: .65rem;
  padding-top: .65rem;
  border-top: 1px solid var(--line);
  font-size: .88rem;
}
.pet-card-note-label { color: var(--accent); font-weight: 700; }
.pet-card-excerpt {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  overflow-wrap: anywhere;
  color: var(--muted);
  min-height: 3.15em;
  line-height: 1.575;
}
@media (prefers-reduced-motion: reduce) {
  .pet-card, .pet-card-arrow { transition: none; }
  .pet-card:hover .pet-card-arrow { translate: none; }
}
</style>
