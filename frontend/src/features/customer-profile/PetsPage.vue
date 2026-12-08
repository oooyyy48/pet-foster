<script setup>
import { computed, nextTick, onScopeDispose, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { resolveRedirect } from '@/app/router/access'
import { pageNumber, species } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import { uploadMedia } from '@/shared/media/upload'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { listPets, savePet, archivePet } from './api'
import PetCard from './PetCard.vue'
import PetDetailDialog from './PetDetailDialog.vue'
import PetPhoto from './PetPhoto.vue'

const route = useRoute()
const router = useRouter()
const query = computed(() => ({ page: pageNumber(route.query.page), includeArchived: route.query.archived === '1' }))
const returnTo = computed(() => {
  const target = resolveRedirect(router, route.query.returnTo, 'CUSTOMER')
  return target && router.resolve(target).name === 'customer-booking' ? target : null
})
const { data, pending, error, reload } = useRead(query, listPets, { keepDataOnReload: true })
const { pending: saving, error: saveError, notice, run } = useWrite()
const selected = ref(null)
const draft = ref(null)
const isOpen = ref(false)
const archiving = ref(false)
const dialog = ref()
const addButton = ref()
const editButton = ref()
const photoInput = ref()
const photo = ref(null)
const preview = ref('')
const photoError = ref('')
let uploadedPhotoId
let opener
const toPage = (page) => ({ query: { ...route.query, page: page > 1 ? page : undefined } })

function clearPhoto() {
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''
  photo.value = null
  photoError.value = ''
  uploadedPhotoId = undefined
}
onScopeDispose(clearPhoto)

function discard() {
  draft.value = null
  archiving.value = false
  saveError.value = null
  clearPhoto()
}

function startEdit() {
  const pet = selected.value
  discard()
  notice.value = ''
  draft.value = {
    name: pet?.name ?? '',
    species: pet?.species ?? (typeof route.query.species === 'string' && returnTo.value ? route.query.species : ''),
    breed: pet?.breed ?? '',
    weightKg: pet?.weightKg ?? '',
    birthDate: pet?.birthDate ?? '',
    vaccinationNotes: pet?.vaccinationNotes ?? '',
    specialCareNotes: pet?.specialCareNotes ?? '',
  }
}

function openPet(pet, event) {
  discard()
  notice.value = ''
  selected.value = pet
  opener = event?.currentTarget
  isOpen.value = true
}

function openNew(event) {
  openPet(null, event)
  startEdit()
}
if (route.query.new === '1') openNew()

async function closed() {
  isOpen.value = false
  selected.value = null
  discard()
  if (route.query.new === '1') await router.replace({ query: { ...route.query, new: undefined } })
  await nextTick()
  if (opener?.isConnected) opener.focus()
  else addButton.value?.focus()
}

async function cancelEdit(close) {
  if (!selected.value) return close()
  discard()
  await nextTick()
  editButton.value?.focus()
}

function selectPhoto(event) {
  const file = event.target.files[0]
  event.target.value = ''
  if (!file) return
  photoError.value = ''
  if (!['image/jpeg', 'image/png'].includes(file.type) || !file.size || file.size > 10 * 1024 * 1024) {
    photoError.value = '请选择 10 MB 以内的 JPG 或 PNG 图片。'
    return
  }
  clearPhoto()
  photo.value = file
  preview.value = URL.createObjectURL(file)
}

function submit() {
  if (!draft.value || photoError.value) return
  const id = selected.value?.id
  return run(async (signal) => {
    if (photo.value && !uploadedPhotoId) uploadedPhotoId = (await uploadMedia(photo.value, 'PET_PHOTO', signal)).id
    const { weightKg, birthDate, ...fields } = draft.value
    let result
    try {
      result = await savePet(id, {
        ...fields, weightKg: weightKg === '' ? null : String(weightKg), birthDate: birthDate || null,
        photoFileId: uploadedPhotoId,
      }, signal)
    } catch (cause) {
      if (cause.status === 404) uploadedPhotoId = undefined
      throw cause
    }
    if (signal.aborted) return
    discard()
    selected.value = result
    if (!id && returnTo.value) {
      const booking = router.resolve(returnTo.value)
      await router.push({ name: booking.name, params: booking.params,
        query: { ...booking.query, petId: result.id } })
      return
    }
    if (id && data.value) {
      data.value = { ...data.value, items: data.value.items.map(pet => pet.id === id ? result : pet) }
    }
    if (!id && (query.value.page > 1 || route.query.new === '1')) {
      const changePage = query.value.page > 1
      await router.replace({ query: { ...toPage(1).query, new: undefined } })
      if (!changePage) reload()
    } else reload()
  }, '宠物资料已保存。')
}

async function confirmArchive() {
  const id = selected.value.id
  await run(async (signal) => {
    await archivePet(id, signal)
    if (signal.aborted) return
    if (query.value.page > 1 && data.value?.items.length === 1 && !query.value.includeArchived) {
      await router.replace(toPage(query.value.page - 1))
    } else {
      reload()
    }
  }, '宠物已归档。')
  if (!saveError.value) await dialog.value?.close()
}

watch(() => route.query.new, (value) => {
  if (value === '1' && !isOpen.value) openNew()
})
</script>

<template>
  <div class="pets-page">
    <header class="page-heading" data-page-enter="shell">
      <h1>我的宠物</h1>
      <div class="actions">
        <RouterLink v-if="returnTo" class="button button-quiet" :to="returnTo">返回预约</RouterLink>
        <button ref="addButton" type="button" class="button button-primary" @click="openNew">新增宠物</button>
      </div>
    </header>
    <div class="pets-toolbar" data-page-enter="shell">
      <p v-if="data" aria-live="polite">{{ data.total }} 只宠物</p>
      <label><input type="checkbox" :checked="query.includeArchived"
        @change="router.push({ query: { ...route.query, page: undefined, archived: $event.target.checked ? '1' : undefined } })" />
        显示已归档宠物
      </label>
    </div>
    <WriteState v-if="!isOpen" :notice="notice" />
    <ReadState page-entrance :pending="pending && !data" :error="error" @retry="reload">
      <StatusBlock v-if="!data?.items.length" title="暂无宠物资料" message="新增一份宠物资料，以便预约寄养服务。" />
      <ul v-else class="pet-cards plain-list" :aria-busy="pending">
        <li v-for="pet in data.items" :key="pet.id" data-page-enter="row"><PetCard :pet="pet" @open="openPet(pet, $event)" /></li>
      </ul>
      <PageLinks v-if="data" :result="data" :to-page="toPage" />
    </ReadState>

    <PetDetailDialog v-if="isOpen" ref="dialog" :pet="selected" :editing="!!draft" :busy="saving"
      :title="draft ? (selected ? '编辑宠物资料' : '新增宠物资料') : undefined" @close="closed">
      <template #status>
        <p v-if="notice && !draft && !archiving" class="pet-save-notice" role="status">{{ notice }}</p>
      </template>
      <form v-if="draft" id="pet-editor" @submit.prevent="submit">
        <fieldset class="form-reset" :disabled="saving">
          <div class="pet-edit-photo">
            <PetPhoto :pet="{ species: draft.species, photoFileId: selected?.photoFileId }" :preview="preview" />
            <div>
              <input ref="photoInput" type="file" hidden accept="image/jpeg,image/png" @change="selectPhoto" />
              <button class="button button-quiet" type="button" @click="photoInput.click()">
                {{ photo || selected?.photoFileId ? '更换宠物照片' : '上传宠物照片' }}
              </button>
              <p class="field-hint">支持 JPG、PNG，最大 10 MB。</p>
              <p v-if="photoError" class="field-error" role="alert">{{ photoError }}</p>
            </div>
          </div>
          <div class="field-grid">
            <label class="form-field">宠物名字<input v-model.trim="draft.name" required maxlength="80" /></label>
            <label class="form-field">宠物类型<select v-model="draft.species" required>
              <option value="" disabled>请选择</option>
              <option v-if="draft.species && !species.some(item => item.value === draft.species)" :value="draft.species">{{ draft.species }}</option>
              <option v-for="item in species" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select></label>
            <label class="form-field">品种<input v-model.trim="draft.breed" maxlength="80" /></label>
            <label class="form-field">体重（千克）<input v-model.trim="draft.weightKg" inputmode="decimal" pattern="[0-9]{1,4}(\.[0-9]{1,2})?" /></label>
            <label class="form-field">出生日期<input v-model="draft.birthDate" type="date" /></label>
            <label class="form-field field-wide">特殊照护<textarea v-model.trim="draft.specialCareNotes" rows="3" maxlength="2000" /></label>
            <label class="form-field field-wide">疫苗记录<textarea v-model.trim="draft.vaccinationNotes" rows="3" maxlength="2000" /></label>
          </div>
          <WriteState :error="saveError" />
        </fieldset>
      </form>
      <template #actions="{ close }">
        <template v-if="draft">
          <button type="button" class="button button-quiet" :disabled="saving" @click="cancelEdit(close)">取消</button>
          <button form="pet-editor" type="submit" class="button button-primary" :disabled="saving">
            {{ saving ? '正在保存…' : '保存宠物资料' }}
          </button>
        </template>
        <template v-else-if="selected && !selected.archivedAt">
          <template v-if="archiving">
            <p class="archive-hint">归档后，这只宠物将无法用于新的预约。</p>
            <WriteState :error="saveError" />
            <button type="button" class="button button-quiet" :disabled="saving" @click="discard">取消</button>
            <button type="button" class="button button-primary" :disabled="saving" @click="confirmArchive">确认归档</button>
          </template>
          <template v-else>
            <button type="button" class="button button-quiet" :disabled="saving" @click="archiving = true">归档</button>
            <button ref="editButton" type="button" class="button button-primary" @click="startEdit">编辑资料</button>
          </template>
        </template>
      </template>
    </PetDetailDialog>
  </div>
</template>

<style scoped>
.pets-page .page-heading { gap: .85rem 1rem; }
.pets-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: .5rem 1rem;
  margin-block: 1.1rem .8rem;
  color: var(--muted);
  font-size: .9rem;
}
.pets-toolbar label { margin-inline-start: auto; display: inline-flex; align-items: center; gap: .4rem; min-height: 40px; }
.pet-cards { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1.15rem; margin: 0 0 1.4rem; }
.pet-cards > li { min-width: 0; }
.pet-edit-photo { display: flex; align-items: center; flex-wrap: wrap; gap: .85rem 1rem; margin-bottom: 1.1rem; }
.pet-edit-photo .pet-photo { width: 8.5rem; aspect-ratio: 8 / 5; border-radius: 8px; }
.pet-edit-photo .field-hint { margin-top: .35rem; }
.pet-save-notice { padding: .55rem clamp(.9rem, 3vw, 1.5rem); background: var(--accent-soft); color: var(--accent); }
.archive-hint { flex: 1 0 100%; font-size: .9rem; }
@media (max-width: 820px) { .pet-cards { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 520px) { .pet-cards { grid-template-columns: minmax(0, 1fr); } }
</style>
