<script setup>
import { ref, watch } from 'vue'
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
watch(() => institution.profile, (profile) => {
  if (profile) Object.assign(form.value, locationForm(profile, true))
})

function refreshProfile() {
  return institution.load({ force: true })
}

function addPhotos(event) {
  const room = Math.max(0, 100 - photos.value.length)
  photos.value.push(...Array.from(event.target.files).slice(0, room).map((file) => ({ file, id: null })))
  event.target.value = ''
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
    photos.value = result.environmentImages.map(mediaId).filter(Boolean).map((id) => ({ id }))
    await refreshProfile()
  }, '环境照片已保存。')
}
</script>

<template>
  <h1 data-page-enter="shell">机构资料</h1>
  <form class="work-form work-section" data-page-enter="body" @submit.prevent="save">
    <fieldset class="form-reset" :disabled="profileWrite.pending.value || photoWrite.pending.value">
      <ProfileFields v-model="form" approved />
      <WriteState :error="profileWrite.error.value" :notice="profileWrite.notice.value" />
      <button class="button button-primary" type="submit">保存资料</button>
    </fieldset>
  </form>
  <LocationChangeSection v-if="institution.profile" :profile="institution.profile"
    @refresh-profile="profileWrite.run(refreshProfile)" />
  <section class="work-section" data-page-enter="body">
    <h2>环境照片</h2>
    <form class="work-form" @submit.prevent="savePhotos">
      <fieldset class="form-reset" :disabled="photoWrite.pending.value || profileWrite.pending.value">
        <label class="form-field">添加环境照片<input type="file" accept="image/jpeg,image/png,image/webp" multiple @change="addPhotos" /></label>
        <ul class="photo-list plain-list" v-if="photos.length">
          <li v-for="(photo, index) in photos" :key="photo.id || photo.file.name + index">
            <PrivateMedia v-if="photo.id" :id="photo.id" :label="'环境照片 ' + (index + 1)" eager />
            <p v-else>{{ photo.file.name }}</p>
            <button type="button" class="button button-quiet" @click="photos.splice(index, 1)">移除</button>
          </li>
        </ul>
        <WriteState :error="photoWrite.error.value" :notice="photoWrite.notice.value" />
        <button class="button button-primary" type="submit">保存环境照片</button>
      </fieldset>
    </form>
  </section>
  <RecoveryCodeSettings />
</template>
