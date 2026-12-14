<script setup>
import './profile-workspace.css'
import { Building2, Clock3, ExternalLink, Images, MapPin, MapPinCheck, Save, ShieldCheck, Upload, X } from 'lucide-vue-next'
import SectionLinks from './SectionLinks.vue'
import { computed, onScopeDispose, ref, watch } from 'vue'
import { useWrite } from '@/shared/composables/request'
import { mediaId, uploadMedia } from '@/shared/media/upload'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import RecoveryCodeSettings from '@/features/auth/RecoveryCodeSettings.vue'
import { useInstitutionProfile } from './profile.store'
import ProfileFields from './ProfileFields.vue'
import LocationChangeSection from './LocationChangeSection.vue'
import { locationForm, profileForm, profilePayload } from './profile-form'
import { saveProfile, saveEnvironment } from './api'

const institution = useInstitutionProfile()
const form = ref(profileForm(institution.profile, { readonly: true }))
const photos = ref((institution.profile?.environmentImages || []).map(mediaId).filter(Boolean).map((id) => ({ id })))
const profileWrite = useWrite()
const photoWrite = useWrite()
const busy = computed(() => profileWrite.pending.value || photoWrite.pending.value)
const sections = [
  ['profile-basics', '基本资料', Building2], ['profile-hours', '营业时间', Clock3],
  ['profile-location', '机构位置', MapPin], ['profile-change', '申请改址', MapPinCheck],
  ['profile-photos', '环境照片', Images], ['profile-security', '密码找回', ShieldCheck],
]
const photoHint = ref('')
const photoChanges = ref(false)

function releasePhotos() {
  for (const photo of photos.value) if (photo.preview) URL.revokeObjectURL(photo.preview)
}
onScopeDispose(releasePhotos)
watch(() => [form.value.name, form.value.contactName, form.value.contactPhone, form.value.description, form.value.hours], () => {
  profileWrite.notice.value = ''
}, { deep: true })
watch(() => institution.profile, (profile) => {
  if (profile) Object.assign(form.value, locationForm(profile, true))
})

function refreshProfile() {
  return institution.load({ force: true })
}

function addPhotos(event) {
  const room = Math.max(0, 100 - photos.value.length)
  const files = Array.from(event.target.files)
  if (!files.length) return
  photoHint.value = files.length > room ? '最多保存 100 张照片，本次仅添加了 ' + room + ' 张。' : ''
  photos.value.push(...files.slice(0, room).map(file => ({ file, id: null, preview: URL.createObjectURL(file) })))
  photoChanges.value = true
  photoWrite.notice.value = ''
  event.target.value = ''
}

function removePhoto(index) {
  const [photo] = photos.value.splice(index, 1)
  if (photo.preview) URL.revokeObjectURL(photo.preview)
  photoChanges.value = true
  photoHint.value = ''
  photoWrite.notice.value = ''
}

function save() {
  return profileWrite.run(async (signal) => {
    await saveProfile(profilePayload(form.value, { readonly: true }), signal)
    await refreshProfile()
  }, '机构资料已保存。')
}

function savePhotos() {
  return photoWrite.run(async (signal) => {
    for (const photo of photos.value) {
      photo.id ||= (await uploadMedia(photo.file, 'INSTITUTION_ENVIRONMENT', signal)).id
    }
    const result = await saveEnvironment(photos.value.map((photo) => photo.id), signal)
    releasePhotos()
    photoHint.value = ''
    photoChanges.value = false
    photos.value = result.environmentImages.map(mediaId).filter(Boolean).map((id) => ({ id }))
    await refreshProfile()
  }, '环境照片已保存。')
}
</script>

<template>
  <div class="institution-profile-page">
    <header class="profile-row page-title" data-page-enter="shell">
      <h1>机构资料</h1>
      <RouterLink v-if="institution.profile?.id" class="public-link" target="_blank" rel="noopener"
        :to="{ name: 'institution-detail', params: { id: institution.profile.id } }">
        查看公开主页<ExternalLink :size="15" aria-hidden="true" />
      </RouterLink>
    </header>
    <form class="editor" @submit.prevent="save">
      <div class="editor-actions">
        <div class="profile-row">
          <SectionLinks :items="sections" />
          <button class="button button-primary" type="submit" :disabled="busy">
            <Save :size="17" aria-hidden="true" />{{ profileWrite.pending.value ? '保存中…' : '保存资料' }}
          </button>
        </div>
        <WriteState :error="profileWrite.error.value" :notice="profileWrite.notice.value" />
      </div>
      <fieldset class="form-reset editor-grid" data-page-enter="body" :disabled="busy">
        <ProfileFields v-model="form" />
      </fieldset>
    </form>
    <LocationChangeSection v-if="institution.profile" id="profile-change" tabindex="-1" :profile="institution.profile"
      @refresh-profile="profileWrite.run(refreshProfile)" />
    <section id="profile-photos" class="profile-card" data-page-enter="body" tabindex="-1">
      <div class="profile-row">
        <h2><Images :size="20" aria-hidden="true" />环境照片</h2>
        <span>{{ photos.length }} / 100 张</span>
      </div>
      <form @submit.prevent="savePhotos">
        <fieldset class="form-reset" :disabled="busy">
          <label class="photo-upload" :class="{ full: photos.length >= 100 }">
            <Upload :size="19" aria-hidden="true" />
            <strong>{{ photos.length >= 100 ? '照片已达上限' : '添加环境照片' }}</strong>
            <span>支持 JPG、PNG、WebP，可多选</span>
            <input type="file" aria-label="添加环境照片" accept="image/jpeg,image/png,image/webp" multiple
              :disabled="photos.length >= 100" @change="addPhotos" />
          </label>
          <p v-if="photoHint" role="status">{{ photoHint }}</p>
          <ul v-if="photos.length" class="profile-photos plain-list">
            <li v-for="(photo, index) in photos" :key="photo.preview || photo.id">
              <img v-if="photo.preview" :src="photo.preview" :alt="photo.file.name" />
              <PrivateMedia v-else :id="photo.id" :label="'环境照片 ' + (index + 1)" eager expandable />
              <div class="profile-row">
                <span>{{ photo.file ? photo.file.name : '环境照片 ' + (index + 1) }}</span>
                <button type="button" :aria-label="'移除环境照片 ' + (index + 1)" @click="removePhoto(index)">
                  <X :size="15" aria-hidden="true" />移除
                </button>
              </div>
            </li>
          </ul>
          <p v-else class="photo-empty">暂无环境照片，添加并保存后将在公开主页展示。</p>
          <WriteState :error="photoWrite.error.value" :notice="photoWrite.notice.value" />
          <div class="actions">
            <button class="button button-primary" type="submit">{{ photoWrite.pending.value ? '正在保存照片…' : '保存环境照片' }}</button>
            <span v-if="photoChanges" role="status">照片有未保存的更改</span>
          </div>
        </fieldset>
      </form>
    </section>
    <RecoveryCodeSettings id="profile-security" tabindex="-1" />
  </div>
</template>

<style scoped src="@/features/institution/institution-profile.css"></style>
