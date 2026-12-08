<script setup>
import { nextTick, onScopeDispose, ref, shallowRef, watch } from 'vue'
import { getCustomerProfile, updateCustomerAvatar, updateCustomerProfile } from './api'
import { useRead, useWrite } from '@/shared/composables/request'
import { uploadMedia } from '@/shared/media/upload'
import { useSessionStore } from '@/features/auth/session.store'
import AccountAvatar from '@/shared/media/AccountAvatar.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import RecoveryCodeSettings from '@/features/auth/RecoveryCodeSettings.vue'
import AvatarCropDialog from './AvatarCropDialog.vue'

const session = useSessionStore()
const form = ref({})
const input = ref()
const avatarButton = ref()
const image = shallowRef(null)
const fileError = ref('')
const loadingImage = ref(false)
const avatar = useWrite()
let sourceUrl
let staged
const { data, error, pending, reload } = useRead(() => null, (_, signal) => getCustomerProfile(signal))
const { pending: saving, error: saveError, notice, run } = useWrite()
watch(data, (value) => {
  if (!value) return
  form.value = { ...value }
  if (session.account) session.account = { ...session.account, avatarFileId: value.avatarFileId }
})

function releaseSource() {
  if (sourceUrl) URL.revokeObjectURL(sourceUrl)
  sourceUrl = undefined
}

onScopeDispose(releaseSource)

async function selectImage(event) {
  const file = event.target.files[0]
  event.target.value = ''
  if (!file) return
  fileError.value = ''
  avatar.notice.value = ''
  avatar.error.value = null
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 15 * 1024 * 1024) {
    fileError.value = '请选择 15 MB 以内的 JPG、PNG 或 WebP 图片。'
    return
  }
  releaseSource()
  const url = URL.createObjectURL(file)
  sourceUrl = url
  const source = new Image()
  source.src = url
  loadingImage.value = true
  try {
    await source.decode()
    if (sourceUrl === url) image.value = source
  } catch {
    if (sourceUrl !== url) return
    fileError.value = '图片无法打开，请重新选择。'
    releaseSource()
  } finally {
    loadingImage.value = false
  }
}

function closeCrop() {
  image.value = null
  staged = null
  releaseSource()
  nextTick(() => avatarButton.value?.focus())
}

function saveAvatar(file) {
  return avatar.run(async signal => {
    if (!staged) staged = (await uploadMedia(file, 'AVATAR', signal)).id
    let result
    try {
      result = await updateCustomerAvatar(staged, signal)
    } catch (cause) {
      if (cause.status === 404) staged = null
      throw cause
    }
    if (signal.aborted) return
    const { avatarFileId } = result
    form.value.avatarFileId = avatarFileId
    if (session.account) session.account = { ...session.account, avatarFileId }
    closeCrop()
  }, '头像已更新。')
}

function submit() {
  return run(async signal => {
    const { nickname, email, avatarFileId, contactPreference } = form.value
    const result = await updateCustomerProfile({ nickname, email, avatarFileId, contactPreference }, signal)
    if (signal.aborted) return
    form.value = result
    if (session.account) session.account = { ...session.account, nickname: result.nickname, email: result.email, avatarFileId: result.avatarFileId }
  }, '个人资料已保存。')
}
</script>

<template>
  <div class="profile-page">
    <h1 data-page-enter="shell">个人资料</h1>
    <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
      <section v-if="data" class="profile-summary" aria-label="编辑个人资料" data-page-enter="body">
        <div class="profile-avatar">
          <AccountAvatar :id="form.avatarFileId" :name="form.nickname || form.phone" role="img" aria-label="当前头像" />
          <input ref="input" type="file" hidden accept="image/jpeg,image/png,image/webp" @change="selectImage" />
          <button ref="avatarButton" class="button button-quiet" type="button" :disabled="saving || loadingImage"
            @click="input.click()">{{ loadingImage ? '正在读取…' : '修改头像' }}</button>
          <p v-if="fileError" class="avatar-message" role="alert">{{ fileError }}</p>
          <p v-else-if="avatar.notice.value" class="avatar-message" role="status">{{ avatar.notice.value }}</p>
        </div>
        <form class="profile-form" @submit.prevent="submit">
          <fieldset class="form-reset" :disabled="saving || loadingImage || avatar.pending.value">
            <div class="field-grid">
              <label class="form-field">手机号<input :value="form.phone" type="tel" autocomplete="tel" readonly /></label>
              <label class="form-field">昵称<input v-model.trim="form.nickname" autocomplete="nickname" maxlength="80" /></label>
              <label class="form-field">邮箱<input v-model.trim="form.email" type="email" autocomplete="email" maxlength="254" /></label>
              <label class="form-field">联系方式偏好<input v-model.trim="form.contactPreference" maxlength="64" /></label>
            </div>
            <WriteState :error="saveError" :notice="notice" />
            <button class="button button-primary" type="submit">{{ saving ? '正在保存…' : '保存个人资料' }}</button>
          </fieldset>
        </form>
      </section>
    </ReadState>
    <RecoveryCodeSettings />
    <AvatarCropDialog v-if="image" :source="image" :saving="avatar.pending.value" :error="avatar.error.value"
      @crop-change="staged = null" @close="closeCrop" @save="saveAvatar" />
  </div>
</template>

<style scoped>
.profile-page { max-width: 59rem; margin-inline: auto; }
h1 { margin: 0 0 1.2rem; }
.profile-summary {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(9rem, 24%);
  gap: 1.5rem clamp(1.5rem, 4vw, 3rem);
  padding: clamp(1rem, 3vw, 1.75rem);
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.profile-form { grid-column: 1; grid-row: 1; min-width: 0; }
.profile-form .form-field { font-weight: 600; min-width: 0; }
.profile-form input { font-weight: 400; }
.profile-form input[readonly] { background: var(--tint); color: var(--muted); }
.profile-avatar {
  grid-column: 2;
  grid-row: 1;
  display: grid;
  align-content: start;
  justify-items: center;
  gap: .75rem;
  padding-inline-start: 1rem;
  border-inline-start: 1px solid var(--line);
  text-align: center;
}
.profile-avatar .account-avatar { --avatar-size: clamp(5.5rem, 12vw, 7.25rem); font-size: 2rem; }
.avatar-message { color: var(--accent); font-size: .85rem; }
.avatar-message[role="alert"] { color: var(--error); }
@media (max-width: 640px) {
  .profile-summary { grid-template-columns: minmax(0, 1fr); }
  .profile-avatar {
    grid-column: 1;
    padding-inline-start: 0;
    padding-bottom: 1.15rem;
    border-inline-start: 0;
    border-bottom: 1px solid var(--line);
  }
  .profile-form { grid-row: 2; }
}
</style>
