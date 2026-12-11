<script setup>
import { computed, nextTick, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput, ElRadioButton, ElRadioGroup } from 'element-plus'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/radio-button/style/css'
import { gsap } from 'gsap'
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
const title = computed(() => ({ register: '注册账号', recovery: '找回密码', login: '登录' })[mode.value])
const redirect = computed(() => resolveRedirect(router, route.query.redirect))
const supportUrl = site.email ? 'mailto:' + site.email : site.phone ? 'tel:' + site.phone : ''

const form = reactive({ role: 'CUSTOMER', identifier: '', phone: '', nickname: '', email: '',
  password: '', confirmPassword: '', recoveryCode: '' })
const illustration = computed(() => registering.value ? 'register' : form.role)
const formElement = ref()
const heading = ref()
const sheet = ref()
const stage = ref()
const feed = ref()
const formError = ref()
const pending = ref(false)
const switching = ref(false)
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

function clearStage() {
  if (!stage.value) return
  stage.value.style.removeProperty('height')
  stage.value.style.removeProperty('overflow')
}

function finishSwitch() {
  switching.value = false
  motion = undefined
  clearStage()
}

function stopMotion() {
  motion?.kill()
  motion = undefined
  switching.value = false
  clearStage()
}

async function requestMode(name, event) {
  if (event?.metaKey || event?.ctrlKey || event?.shiftKey || event?.altKey || event.button > 0) return
  event?.preventDefault()
  if (switching.value || pending.value || (mode.value === name && !recovery.value)) return
  clearRequest()

  if (reduced.matches || !sheet.value || !stage.value) {
    recovery.value = false
    await router.push(targetRoute(name))
    return
  }

  switching.value = true
  stage.value.style.height = stage.value.getBoundingClientRect().height + 'px'
  stage.value.style.overflow = 'hidden'
  motion = gsap.timeline({
    onComplete: async () => {
      recovery.value = false
      try {
        await router.push(targetRoute(name))
      } catch {
        finishSwitch()
      }
    },
  })
    .to(sheet.value, {
      xPercent: 7,
      scaleX: .72,
      clipPath: 'inset(0 0 0 100%)',
      opacity: .35,
      transformOrigin: '100% 50%',
      duration: .34,
      ease: 'power2.in',
    })
    .to(feed.value, {
      xPercent: 3,
      scaleX: .08,
      opacity: .1,
      transformOrigin: '100% 50%',
      duration: .2,
      ease: 'power1.in',
    }, 0)
}

watch(() => route.fullPath, () => {
  clearRequest()
  recovery.value = false
  cleanSecrets()
  const targetRole = redirect.value && router.resolve(redirect.value).meta.roles?.[0]
  form.role = [route.query.role, targetRole].find(role => Object.hasOwn(roleName, role) && (!registering.value || role !== 'ADMIN')) || 'CUSTOMER'
}, { immediate: true })

watch(mode, async () => {
  motion?.kill()
  await nextTick()
  heading.value?.focus({ preventScroll: true })
  if (reduced.matches || !switching.value || !sheet.value || !stage.value) {
    if (switching.value) finishSwitch()
    return
  }
  const startHeight = Number.parseFloat(stage.value.style.height)
  const targetHeight = Math.ceil(
    sheet.value.getBoundingClientRect().height + feed.value.getBoundingClientRect().height,
  )
  motion = gsap.timeline()
    .fromTo(sheet.value, {
      xPercent: 5,
      scaleX: .86,
      clipPath: 'inset(0 0 0 100%)',
      opacity: .4,
      transformOrigin: '0% 50%',
    }, {
      xPercent: 0,
      scaleX: 1,
      clipPath: 'inset(0 0 0 0%)',
      opacity: 1,
      duration: .62,
      ease: 'expo.out',
      clearProps: 'transform,opacity,clipPath',
    })
    .fromTo(feed.value, { scaleX: .12, opacity: .2, transformOrigin: '0% 50%' },
      { scaleX: 1, opacity: 1, duration: .46, ease: 'power3.out', clearProps: 'transform,opacity' }, 0)
    .fromTo(stage.value, { height: startHeight }, {
      height: targetHeight,
      duration: .52,
      ease: 'power3.out',
    }, 0)
    .eventCallback('onComplete', finishSwitch)
})
reduced.addEventListener('change', stopMotion)
onUnmounted(() => {
  submission?.abort()
  motion?.kill()
  reduced.removeEventListener('change', stopMotion)
})

const encoder = new TextEncoder()
const check = (test, message) => ({
  validator: (_rule, value, done) => done(test(value) ? undefined : new Error(message)),
  trigger: 'blur',
})
const required = message => check(value => Boolean(value?.trim()), message)
const maxBytes = value => encoder.encode(value).length <= 72
const strongPassword = value => value.trim() && [...value].length >= 8 && maxBytes(value)
const rules = computed(() => ({
  identifier: [required('请输入手机号、邮箱或昵称。')],
  phone: [check(value => /^(?:\+86|0086)?1[3-9][0-9]{9}$/.test(value.trim()), '请输入有效的中国大陆手机号。')],
  email: [check(value => !value.trim() || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()), '请输入有效的邮箱地址。')],
  password: registering.value || recovery.value
    ? [check(strongPassword, '密码至少 8 个字符，且最多 72 个 UTF-8 字节。')]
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
  <section class="auth-page">
    <AuthIllustration :scene="illustration" />
    <div class="auth-sheet" :class="{ 'is-switching': switching }" aria-labelledby="auth-heading">
      <nav class="auth-bookmarks" aria-label="账号入口">
        <a v-if="registering" class="auth-bookmark" :href="router.resolve(targetRoute('login')).href"
          @click="requestMode('login', $event)">登录</a>
        <span v-else class="auth-bookmark is-active" aria-current="page">登录</span>
        <a v-if="!registering" class="auth-bookmark" :href="router.resolve(targetRoute('register')).href"
          @click="requestMode('register', $event)">注册</a>
        <span v-else class="auth-bookmark is-active" aria-current="page">注册</span>
      </nav>
      <div ref="stage" class="auth-stage">
        <div ref="feed" class="auth-feed" aria-hidden="true"></div>
        <div :key="mode" ref="sheet" class="auth-paper">
          <header class="auth-heading">
            <h1 id="auth-heading" ref="heading" tabindex="-1">{{ title }}</h1>
            <p>{{ mode === 'register' ? '填写账号资料，创建账号。' :
              mode === 'recovery' ? '输入你保存的一次性恢复码，再设置新密码。' : '请选择身份，再填写账号和密码。' }}</p>
          </header>

          <p v-if="notice" class="auth-notice" role="status">{{ notice }}</p>
          <p v-else-if="mode === 'login' && route.query.passwordChanged === '1'" class="auth-notice" role="status">密码已更新，请使用新密码登录。</p>
          <p v-else-if="mode === 'login' && route.query.registered === '1'" class="auth-notice" role="status">账号已创建，请登录。</p>
          <p v-else-if="mode === 'login' && route.query.reason === 'expired'" class="auth-notice" role="status">会话已失效，请重新登录。</p>

          <ElForm ref="formElement" :model="form" :rules="rules" :disabled="pending"
            class="auth-form" label-position="top" novalidate :aria-busy="pending" @submit.prevent="submit">
            <ElFormItem v-if="!recovery" label="身份" prop="role" class="auth-role">
              <ElRadioGroup id="auth-role" v-model="form.role" aria-label="身份">
                <ElRadioButton v-for="(label, role) in roleName" v-show="role !== 'ADMIN' || !registering"
                  :key="role" :value="role"><span class="auth-role-mark" aria-hidden="true"></span>{{ label }}</ElRadioButton>
              </ElRadioGroup>
            </ElFormItem>

            <template v-if="registering">
              <ElFormItem label="手机号" prop="phone" for="auth-phone" required>
                <ElInput id="auth-phone" v-model="form.phone" type="tel" inputmode="tel" autocomplete="username" maxlength="32" />
              </ElFormItem>
              <div class="auth-pair">
                <ElFormItem label="昵称（选填）" prop="nickname" for="auth-nickname">
                  <ElInput id="auth-nickname" v-model="form.nickname" autocomplete="nickname" maxlength="80" />
                </ElFormItem>
                <ElFormItem label="邮箱（选填）" prop="email" for="auth-email">
                  <ElInput id="auth-email" v-model="form.email" type="email" autocomplete="email" maxlength="254" />
                </ElFormItem>
              </div>
            </template>
            <ElFormItem v-else-if="!recovery" label="账号（手机号、邮箱或昵称）" prop="identifier" for="auth-identifier" required>
              <ElInput id="auth-identifier" v-model="form.identifier" autocomplete="username" maxlength="254"
                :aria-describedby="form.role === 'INSTITUTION' ? 'staff-sign-in-hint' : undefined" />
              <small v-if="form.role === 'INSTITUTION'" id="staff-sign-in-hint">店员请使用店长开通账号时登记的手机号。</small>
            </ElFormItem>

            <ElFormItem v-if="recovery" label="恢复码" prop="recoveryCode" for="auth-recoveryCode" required>
              <ElInput id="auth-recoveryCode" v-model="form.recoveryCode" type="password" show-password
                autocomplete="off" :spellcheck="false" maxlength="64" />
            </ElFormItem>

            <div :class="{ 'auth-pair': registering }">
              <ElFormItem :label="recovery ? '新密码' : '密码'" prop="password" for="auth-password" required>
                <ElInput id="auth-password" v-model="form.password" type="password" show-password
                  :autocomplete="registering || recovery ? 'new-password' : 'current-password'"
                  :placeholder="registering || recovery ? '至少 8 个字符' : undefined" />
              </ElFormItem>
              <ElFormItem v-if="registering || recovery" label="确认密码" prop="confirmPassword" for="auth-confirmPassword" required>
                <ElInput id="auth-confirmPassword" v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" />
              </ElFormItem>
            </div>

            <div v-if="error" ref="formError" class="form-error" role="alert" tabindex="-1">
              <p>{{ error.message }}</p>
              <p v-if="error.requestId" class="status-reference">请求编号 {{ error.requestId }}</p>
            </div>
            <div class="auth-actions">
              <ElButton type="primary" native-type="submit" :loading="pending">
                {{ registering ? '创建账号' : recovery ? '设置新密码' : '登录' }}
              </ElButton>
              <button v-if="mode === 'login'" class="auth-link" type="button" @click="startRecovery">忘记密码？</button>
            </div>
          </ElForm>
          <p v-if="recovery" class="auth-recovery-help">
            <template v-if="supportUrl">没有恢复码时，请<a :href="supportUrl">联系平台客服</a>核验身份。</template>
            <template v-else>自助找回需要使用事先保存的恢复码。</template>
          </p>
          <button v-if="recovery" class="auth-link auth-back" type="button" @click="returnToLogin">返回登录</button>
        </div>
      </div>
    </div>
  </section>
</template>
