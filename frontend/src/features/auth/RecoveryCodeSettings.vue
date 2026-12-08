<script setup>
import { nextTick, ref } from 'vue'
import { getRecoveryCodeStatus, issueRecoveryCode } from './api'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'

defineProps({ pageEntrance: Boolean })

const { data, error, pending, reload } = useRead(() => null, (_, signal) => getRecoveryCodeStatus(signal))
const { pending: saving, error: saveError, run } = useWrite()
const editing = ref(false)
const password = ref('')
const code = ref('')
const codeField = ref()
const passwordField = ref()
const setupButton = ref()
const savedCopy = ref('')
const configuredHere = ref(false)

async function openForm() {
  editing.value = true
  await nextTick()
  passwordField.value?.focus()
}

async function closeForm() {
  password.value = ''
  code.value = ''
  savedCopy.value = ''
  saveError.value = null
  editing.value = false
  await nextTick()
  setupButton.value?.focus()
}

function issue() {
  return run(async signal => {
    const result = await issueRecoveryCode({ currentPassword: password.value }, signal)
    if (signal.aborted) return
    configuredHere.value = true
    password.value = ''
    code.value = result.recoveryCode
    await nextTick()
    codeField.value?.focus()
  })
}

async function copy() {
  try {
    await navigator.clipboard.writeText(code.value)
    savedCopy.value = '已复制恢复码。'
  } catch {
    codeField.value?.select()
    savedCopy.value = '已选中恢复码，请手动复制。'
  }
}
</script>

<template>
  <section class="work-section recovery-settings" aria-labelledby="security-heading">
    <h2 id="security-heading" :data-page-enter="pageEntrance ? 'shell' : null">密码找回设置</h2>
    <p class="recovery-description">忘记密码时，可以用一次性恢复码设置新密码。请将恢复码保存在密码管理器或其他安全位置。</p>
    <ReadState :page-entrance="pageEntrance" :pending="pending" :error="error" @retry="reload">
      <template v-if="data">
        <div class="recovery-status" :data-page-enter="pageEntrance ? 'body' : null">
          <span :class="{ 'is-configured': data.configured || configuredHere }">{{ data.configured || configuredHere ? '已设置恢复码' : '未设置恢复码' }}</span>
          <button v-if="!editing" ref="setupButton" class="button button-quiet" type="button" @click="openForm">
            {{ data.configured || configuredHere ? '重新生成' : '设置恢复码' }}
          </button>
        </div>
        <form v-if="editing && !code" class="recovery-form" @submit.prevent="issue">
          <p v-if="data.configured || configuredHere" class="recovery-description">生成后，原恢复码立即失效。</p>
          <label class="form-field">当前密码
            <input ref="passwordField" v-model="password" type="password" autocomplete="current-password"
              maxlength="72" required :disabled="saving" />
          </label>
          <WriteState :error="saveError" />
          <div class="actions">
            <button class="button button-primary" type="submit" :disabled="saving">{{ saving ? '正在验证…' : '生成恢复码' }}</button>
            <button class="button button-quiet" type="button" :disabled="saving" @click="closeForm">取消</button>
          </div>
        </form>
        <div v-if="code" class="recovery-form">
          <p class="recovery-description">恢复码只显示这一次，请保存后再关闭。</p>
          <label class="form-field">你的恢复码
            <input ref="codeField" :value="code" readonly spellcheck="false" autocomplete="off" />
          </label>
          <p v-if="savedCopy" role="status">{{ savedCopy }}</p>
          <div class="actions">
            <button class="button button-primary" type="button" @click="copy">复制恢复码</button>
            <button class="button button-quiet" type="button" @click="closeForm">已保存，关闭</button>
          </div>
        </div>
      </template>
    </ReadState>
  </section>
</template>

<style scoped>
.recovery-settings { margin-top: clamp(1.7rem, 4vw, 2.5rem); padding-top: 1.35rem; }
h2 { font-size: 1.25rem; }
.recovery-description { max-width: 58ch; color: var(--muted); }
.recovery-status { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem; margin-top: .85rem; }
.recovery-status span {
  padding: .22rem .55rem;
  border-radius: 6px;
  background: var(--tint);
  color: var(--muted);
  font-size: .88rem;
  font-weight: 650;
}
.recovery-status .is-configured { background: var(--accent-soft); color: var(--accent); }
.recovery-form { display: grid; gap: .7rem; max-width: 28rem; margin-top: 1rem; }
.recovery-form .actions { margin: 0; }
.recovery-form input[readonly] { font-family: ui-monospace, monospace; font-size: .85rem; }
</style>
