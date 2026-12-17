<script setup>
import { computed, nextTick, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/input/style/css'
import { ArrowRight, House, Mail, PawPrint, ShieldCheck, Smartphone, UserRound } from 'lucide-vue-next'
import AuthSecretInput from './AuthSecretInput.vue'
import { isCanceled } from '@/shared/api/http'
import { resolveRedirect, roleHome, roleName } from '@/app/router/access'
import { site } from '@/shared/config/site'
import { completeRecovery, register } from './api'
import AuthIllustration from './AuthIllustration.vue'
import { useSessionStore } from './session.store'
import './auth.css'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const registering = computed(() => route.name === 'register')
const recovery = ref(false)
const mode = computed(() => registering.value ? 'register' : recovery.value ? 'recovery' : 'login')
const title = computed(() => ({ register: '加入爪爪邻居', recovery: '找回密码', login: '欢迎回来' })[mode.value])
const roleIcons = { CUSTOMER: PawPrint, INSTITUTION: House, ADMIN: ShieldCheck }
const roles = computed(() => Object.keys(roleName).filter(role => !registering.value || role !== 'ADMIN'))
const redirect = computed(() => resolveRedirect(router, route.query.redirect))
const supportUrl = site.email ? 'mailto:' + site.email : site.phone ? 'tel:' + site.phone : ''

const form = reactive({ role: 'CUSTOMER', identifier: '', phone: '', nickname: '', email: '',
  password: '', confirmPassword: '', recoveryCode: '' })
const illustration = computed(() => registering.value ? 'register' : form.role)
const subtitle = computed(() => {
  if (recovery.value) return '输入保存的一次性恢复码，设置新密码。'
  if (registering.value) return form.role === 'INSTITUTION'
    ? '创建机构账号，登录后可提交入驻资料。'
    : '创建宠物主人账号，预约宠物寄养。'
  if (form.role === 'INSTITUTION') return '店员请使用店长开通账号时登记的手机号。'
  if (form.role === 'ADMIN') return '使用管理员账号登录平台后台。'
  return '登录爪爪邻居，查看宠物的寄养动态。'
})
const formElement = ref()
const heading = ref()
const sheet = ref()
const formError = ref()
const pending = ref(false)
const error = ref(null)
const notice = ref('')
let submission
let motion
const reduced = window.matchMedia('(prefers-reduced-motion: reduce)')

function cleanSecrets() {
  Object.assign(form, { password: '', confirmPassword: '', recoveryCode: '' })
}

function clearRequest() {
  submission?.abort()
  pending.value = false
  error.value = null
  notice.value = ''
}

function targetRoute(name) {
  return {
    name,
    query: {
      redirect: redirect.value || undefined,
      role: form.role === 'INSTITUTION' ? form.role : undefined,
    },
  }
}

watch(() => route.fullPath, () => {
  clearRequest()
  recovery.value = false
  cleanSecrets()
  const targetRole = redirect.value && router.resolve(redirect.value).meta.roles?.[0]
  form.role = [route.query.role, targetRole].find(role => Object.hasOwn(roleName, role) && (!registering.value || role !== 'ADMIN')) || 'CUSTOMER'
}, { immediate: true })

// Measure before Vue replaces the form so a change of mode never delays navigation.
function stopMotion() {
  motion?.cancel()
}

watch(mode, async () => {
  const card = sheet.value
  const before = card.offsetHeight
  stopMotion()
  await nextTick()
  heading.value?.focus({ preventScroll: true })
  if (reduced.matches || !card.isConnected || before === card.offsetHeight) return
  motion = card.animate(
    [{ height: before + 'px' }, { height: card.offsetHeight + 'px' }],
    { duration: 300, easing: 'cubic-bezier(.22, 1, .36, 1)' },
  )
})
reduced.addEventListener('change', stopMotion)
onUnmounted(() => {
  submission?.abort()
  stopMotion()
  reduced.removeEventListener('change', stopMotion)
})

const encoder = new TextEncoder()
const check = (test, message) => ({
  validator: (_rule, value, done) => done(test(value) ? undefined : new Error(message)),
  trigger: 'blur',
})
const required = message => check(value => Boolean(value?.trim()), message)
const maxBytes = value => encoder.encode(value).length <= 72
const strongPassword = value => value.trim() && [...value].length >= 8
const rules = computed(() => ({
  identifier: [required('请输入手机号、邮箱或昵称。')],
  phone: [check(value => /^(?:\+86|0086)?1[3-9][0-9]{9}$/.test(value.trim()), '请输入有效的中国大陆手机号。')],
  email: [check(value => !value.trim() || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()), '请输入有效的邮箱地址。')],
  password: registering.value || recovery.value
    ? [check(strongPassword, '请至少输入 8 个字符。'), check(maxBytes, '密码最多可包含 72 个 UTF-8 字节。')]
    : [required('请输入密码。'), check(maxBytes, '密码最多可包含 72 个 UTF-8 字节。')],
  confirmPassword: [check(value => Boolean(value) && value === form.password, '两次输入的密码不一致。')],
  recoveryCode: [check(value => /^[A-Za-z0-9_-]{32}$/.test(value.trim()), '请输入保存的 32 位恢复码。')],
}))

function startRecovery() {
  clearRequest()
  cleanSecrets()
  recovery.value = true
}

function returnToLogin() {
  clearRequest()
  cleanSecrets()
  recovery.value = false
}

async function submit() {
  if (pending.value) return
  const submittedForm = formElement.value
  try {
    await submittedForm.validate()
  } catch (invalid) {
    const field = Object.keys(invalid)[0]
    submittedForm.$el.querySelector('#auth-' + field)?.focus()
    return
  }
  if (submittedForm !== formElement.value || pending.value) return
  const controller = new AbortController()
  submission = controller
  pending.value = true
  error.value = null
  notice.value = ''
  const account = { identifier: form.identifier.trim(), role: form.role }
  try {
    if (registering.value) {
      const phone = form.phone.trim()
      await register({ phone, role: form.role, password: form.password, confirmPassword: form.confirmPassword,
        nickname: form.nickname.trim() || undefined, email: form.email.trim() || undefined }, controller.signal)
      if (controller.signal.aborted) return
      form.identifier = phone
      await router.replace({ name: 'login', query: { registered: '1', role: form.role, redirect: redirect.value || undefined } })
    } else if (recovery.value) {
      await completeRecovery({ recoveryCode: form.recoveryCode.trim(), newPassword: form.password,
        confirmPassword: form.confirmPassword }, controller.signal)
      if (controller.signal.aborted) return
      returnToLogin()
      notice.value = '新密码已设置。重新登录后，可以生成新的恢复码。'
    } else {
      await session.signIn({ ...account, password: form.password }, controller.signal)
      if (!controller.signal.aborted && session.account) {
        const role = session.account.role
        await router.replace(resolveRedirect(router, redirect.value, role) || roleHome[role])
      }
    }
  } catch (cause) {
    if (controller.signal.aborted || isCanceled(cause)) return
    error.value = cause
    await nextTick()
    formError.value?.focus()
  } finally {
    if (submission === controller) pending.value = false
  }
}
</script>

<template>
  <section class="auth-page" :data-mode="mode" aria-labelledby="auth-heading">
    <div class="auth-art" aria-hidden="true">
      <p class="auth-slogan">你安心出发，<span>它自在住下</span></p>
      <AuthIllustration :scene="illustration" />
    </div>

    <div ref="sheet" class="auth-sheet">
      <div :key="mode" class="auth-content">
        <header class="auth-heading">
          <h1 id="auth-heading" ref="heading" tabindex="-1">
            {{ title }}<PawPrint aria-hidden="true" />
          </h1>
          <p id="auth-description">{{ subtitle }}</p>
        </header>

        <p v-if="notice" class="auth-notice" role="status">{{ notice }}</p>
        <p v-else-if="mode === 'login' && route.query.passwordChanged === '1'" class="auth-notice" role="status">密码已更新，请使用新密码登录。</p>
        <p v-else-if="mode === 'login' && route.query.registered === '1'" class="auth-notice" role="status">账号已创建，请登录。</p>
        <p v-else-if="mode === 'login' && route.query.reason === 'expired'" class="auth-notice" role="status">会话已失效，请重新登录。</p>

        <ElForm ref="formElement" :model="form" :rules="rules" :disabled="pending"
          class="auth-form" label-position="top" novalidate hide-required-asterisk
          :aria-busy="pending" @submit.prevent="submit">
          <div v-if="!recovery" class="auth-roles" role="radiogroup" aria-label="身份"
            :style="{ '--count': roles.length, '--index': roles.indexOf(form.role) }">
            <label v-for="role in roles" :key="role">
              <input v-model="form.role" type="radio" name="role" :value="role" :disabled="pending" @change="error = null" />
              <component :is="roleIcons[role]" :size="17" aria-hidden="true" />
              <span>{{ roleName[role] }}</span>
            </label>
          </div>

          <ElFormItem v-if="registering" label="手机号" prop="phone" for="auth-phone" required>
            <ElInput id="auth-phone" v-model="form.phone" type="tel" inputmode="tel" autocomplete="username"
              :prefix-icon="Smartphone" placeholder="请输入手机号" maxlength="32" />
          </ElFormItem>
          <ElFormItem v-else-if="recovery" label="恢复码" prop="recoveryCode" for="auth-recoveryCode" required>
            <AuthSecretInput id="auth-recoveryCode" v-model="form.recoveryCode" label="恢复码" :disabled="pending"
              autocomplete="off" placeholder="输入 32 位恢复码" maxlength="64" />
          </ElFormItem>
          <ElFormItem v-else prop="identifier" for="auth-identifier" required>
            <template #label>账号<span class="auth-sr-only">（手机号、邮箱或昵称）</span></template>
            <ElInput id="auth-identifier" v-model="form.identifier" autocomplete="username" maxlength="254"
              :prefix-icon="UserRound" placeholder="手机号、邮箱或昵称"
              :aria-describedby="form.role === 'INSTITUTION' ? 'auth-description' : undefined" />
          </ElFormItem>

          <div :class="{ 'auth-pair': registering }">
            <ElFormItem :label="recovery ? '新密码' : '密码'" prop="password" for="auth-password" required>
              <AuthSecretInput id="auth-password" v-model="form.password" :label="recovery ? '新密码' : '密码'" :disabled="pending"
                :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
                :placeholder="mode === 'login' ? '请输入密码' : '至少 8 个字符'" />
              <button v-if="mode === 'login'" class="auth-link auth-forgot" type="button" :disabled="pending" @click="startRecovery">忘记密码？</button>
            </ElFormItem>
            <ElFormItem v-if="registering || recovery" label="确认密码" prop="confirmPassword" for="auth-confirmPassword" required>
              <AuthSecretInput id="auth-confirmPassword" v-model="form.confirmPassword" label="确认密码" :disabled="pending"
                autocomplete="new-password" placeholder="再次输入密码" />
            </ElFormItem>
          </div>

          <div v-if="registering" class="auth-pair">
            <ElFormItem prop="nickname" for="auth-nickname">
              <template #label>昵称<span class="auth-optional">选填</span></template>
              <ElInput id="auth-nickname" v-model="form.nickname" autocomplete="nickname" :prefix-icon="UserRound"
                placeholder="怎么称呼你" maxlength="80" />
            </ElFormItem>
            <ElFormItem prop="email" for="auth-email">
              <template #label>邮箱<span class="auth-optional">选填</span></template>
              <ElInput id="auth-email" v-model="form.email" type="email" autocomplete="email" :prefix-icon="Mail"
                placeholder="请输入邮箱" maxlength="254" />
            </ElFormItem>
          </div>

          <div v-if="error" ref="formError" class="form-error" role="alert" tabindex="-1">
            <p>{{ error.message }}</p>
            <p v-if="error.requestId" class="status-reference">请求编号 {{ error.requestId }}</p>
          </div>
          <ElButton class="auth-submit" type="primary" native-type="submit" :loading="pending">
            {{ registering ? '创建账号' : recovery ? '设置新密码' : '登录' }}
            <ArrowRight v-if="!pending" :size="19" aria-hidden="true" />
          </ElButton>
        </ElForm>
        <p v-if="recovery" class="auth-recovery-help">
          <template v-if="supportUrl">没有恢复码时，请<a :href="supportUrl">联系平台客服</a>核验身份。</template>
          <template v-else>自助找回需要使用事先保存的恢复码。</template>
        </p>
        <div class="auth-switch">
          <button v-if="recovery" class="auth-link" type="button" :disabled="pending" @click="returnToLogin">返回登录</button>
          <template v-else>
            {{ registering ? '已有账号？' : '还没有账号？' }}
            <RouterLink class="auth-link" :to="targetRoute(registering ? 'login' : 'register')">
              {{ registering ? '立即登录' : '立即注册' }}
            </RouterLink>
          </template>
        </div>
      </div>
    </div>
  </section>
</template>
