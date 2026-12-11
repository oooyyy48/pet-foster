<script setup>
import { computed, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { KeyRound } from 'lucide-vue-next'
import { useSessionStore } from '@/features/auth/session.store'
import { changeStaffPassword } from '@/features/auth/api'
import { useWrite } from '@/shared/composables/request'
import './staff.css'

const session = useSessionStore()
const router = useRouter()
const write = useWrite()
const firstLogin = computed(() => session.account?.mustChangePassword)
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const localError = computed(() => form.confirmPassword && form.confirmPassword !== form.newPassword ? '两次输入的新密码不一致。' : '')

async function submit() {
  if (localError.value) return
  const result = await write.run(async (signal) => {
    await changeStaffPassword({ ...form }, signal)
    return true
  })
  if (!result) return
  Object.assign(form, { currentPassword: '', newPassword: '', confirmPassword: '' })
  session.clear()
  await router.replace({ name: 'login', query: { role: 'INSTITUTION', passwordChanged: '1' } })
}
</script>

<template>
  <div class="staff-surface staff-account">
    <header class="staff-page-head" data-page-enter="header">
      <div>
        <h1>{{ firstLogin ? '设置新密码' : '账号安全' }}</h1>
        <p>{{ firstLogin ? '请先更换临时密码，再重新登录进入寄养工作台。' : '更新门店账号密码。提交成功后，请使用新密码重新登录。' }}</p>
      </div>
    </header>
    <form class="staff-create staff-password-form" @submit.prevent="submit">
      <div class="staff-roster-title"><KeyRound aria-hidden="true" :size="21" /><h2>修改登录密码</h2></div>
      <p>登录手机号：<strong class="tabular">{{ session.account?.phone }}</strong></p>
      <fieldset :disabled="write.pending.value" class="staff-form-grid">
        <label>{{ firstLogin ? '临时密码' : '当前密码' }}
          <input v-model="form.currentPassword" type="password" autocomplete="current-password" required maxlength="72" />
        </label>
        <div class="staff-field">
          <label for="staff-new-password">新密码</label>
          <input id="staff-new-password" v-model="form.newPassword" type="password" autocomplete="new-password"
            required minlength="8" maxlength="72" aria-describedby="staff-password-hint" />
          <small id="staff-password-hint">至少 8 个字符，且不能与原密码相同。</small>
        </div>
        <label>确认新密码
          <input v-model="form.confirmPassword" type="password" autocomplete="new-password" required minlength="8" maxlength="72"
            :aria-invalid="localError ? 'true' : undefined" :aria-describedby="localError ? 'staff-password-error' : undefined" />
        </label>
      </fieldset>
      <p v-if="localError || write.error.value" id="staff-password-error" class="staff-error" role="alert">{{ localError || write.error.value.message }}</p>
      <button type="submit" class="button button-primary" :disabled="write.pending.value || Boolean(localError)">
        {{ write.pending.value ? '正在保存…' : '保存并重新登录' }}
      </button>
      <p v-if="firstLogin" class="staff-password-help">临时密码无法使用？请联系本店店长重置。</p>
    </form>
  </div>
</template>
