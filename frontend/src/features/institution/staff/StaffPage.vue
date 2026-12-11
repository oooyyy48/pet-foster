<script setup>
import { computed, nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Check, ChevronDown, Copy, KeyRound, Shield, UserPlus, Users } from 'lucide-vue-next'
import AccountDialog from '@/features/administration/AccountDialog.vue'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { createStaff, listStaff, resetStaffPassword, setStaffDisabled } from './api'
import './staff.css'

const route = useRoute()
const router = useRouter()
const page = computed(() => pageNumber(route.query.page))
const roster = useRead(page, listStaff)
const write = useWrite()
const form = reactive({ nickname: '', phone: '' })
const createForm = ref(false)
const nickname = ref()
const add = ref()
const expanded = ref(null)
const confirmation = ref(null)
const receipt = ref(null)
const receiptInput = ref()
const copied = ref('')
const dialog = ref()
const notice = ref('')

const toPage = page => ({ name: 'institution-staff', query: page === 1 ? {} : { page } })
const isExpired = row => row.temporaryPasswordExpiresAt && Date.parse(row.temporaryPasswordExpiresAt) <= Date.now()
function badge(row) {
  if (row.platformDisabled) return ['平台停用', 'blocked']
  if (row.storeDisabled) return ['门店停用', 'blocked']
  if (isExpired(row)) return ['临时密码已过期', 'pending']
  if (row.temporaryPasswordExpiresAt) return ['待首次改密', 'pending']
  return ['可登录', 'active']
}

async function toggleCreate() {
  createForm.value = !createForm.value
  write.error.value = null
  await nextTick()
  if (createForm.value) nickname.value?.focus()
  else add.value?.focus()
}

function confirm(kind, row) {
  write.error.value = null
  confirmation.value = { kind, row }
}

async function created() {
  const result = await write.run(signal => createStaff({ ...form }, signal))
  if (!result) return
  form.nickname = ''
  form.phone = ''
  createForm.value = false
  notice.value = `已创建 ${result.staff.nickname} 的店员账号。`
  copied.value = ''
  receipt.value = result
  if (page.value === 1) roster.reload()
  else await router.replace(toPage(1))
}

async function apply() {
  const { kind, row } = confirmation.value
  const result = await write.run(signal => kind === 'reset'
    ? resetStaffPassword(row.id, signal)
    : setStaffDisabled(row.id, kind === 'disable', signal))
  if (!result) return
  if (kind === 'reset') {
    copied.value = ''
    receipt.value = result
    notice.value = `已重置 ${row.nickname} 的密码。`
  } else {
    notice.value = kind === 'disable' ? `已停用 ${row.nickname} 的门店登录权限。`
      : row.platformDisabled ? `已解除 ${row.nickname} 的门店停用；平台停用仍然有效。`
        : `已恢复 ${row.nickname} 的门店登录权限。`
  }
  if (!receipt.value) await dialog.value?.close()
  else confirmation.value = null
  roster.reload()
}

async function copyPassword() {
  const result = receipt.value
  try {
    await navigator.clipboard.writeText(result.temporaryPassword)
    if (receipt.value === result) copied.value = '已复制临时密码。'
  } catch {
    if (receipt.value !== result) return
    receiptInput.value?.select()
    copied.value = '无法自动复制，已选中密码，请手动复制。'
  }
}

function closeDialog() {
  receipt.value = null
  confirmation.value = null
  copied.value = ''
  write.error.value = null
}

const dialogTitle = computed(() => receipt.value ? '临时密码已生成' : ({
  reset: '重置店员密码', disable: '停用店员', enable: '恢复店员',
})[confirmation.value?.kind])
</script>

<template>
  <div class="staff-surface">
    <header class="staff-page-head" data-page-enter="header">
      <div>
        <h1>员工管理</h1>
        <p>为本店员工开通独立账号。员工处理寄养日常，经营与财务仍由店长管理。</p>
      </div>
      <button ref="add" type="button" class="button button-primary staff-add" :aria-expanded="createForm"
        aria-controls="staff-create" :disabled="write.pending.value" @click="toggleCreate">
        <UserPlus :size="18" aria-hidden="true" /> {{ createForm ? '收起表单' : '新增店员' }}
      </button>
    </header>

    <Transition name="staff-reveal">
      <form v-if="createForm" id="staff-create" class="staff-create" @submit.prevent="created">
        <h2>开通店员账号</h2>
        <p>手机号用于登录，不能与其他平台账号重复。临时密码由系统生成。</p>
        <fieldset :disabled="write.pending.value" class="staff-form-grid">
          <label>店员姓名<input ref="nickname" v-model.trim="form.nickname" name="nickname" required maxlength="80" placeholder="输入店员姓名" /></label>
          <label>登录手机号<input v-model.trim="form.phone" name="phone" type="tel" autocomplete="off" inputmode="tel" required maxlength="32" placeholder="输入中国大陆手机号" /></label>
        </fieldset>
        <p v-if="write.error.value && !confirmation" class="staff-error" role="alert">{{ write.error.value.message }}</p>
        <div class="actions">
          <button type="submit" class="button button-primary" :disabled="write.pending.value">{{ write.pending.value ? '正在创建…' : '创建账号' }}</button>
          <button type="button" class="button button-quiet" :disabled="write.pending.value" @click="toggleCreate">取消</button>
        </div>
      </form>
    </Transition>

    <Transition name="staff-reveal">
      <p v-if="notice" class="staff-notice" role="status"><Check :size="17" aria-hidden="true" /> {{ notice }}</p>
    </Transition>

    <section class="staff-roster" aria-labelledby="staff-roster-title" data-page-enter="body">
      <header class="staff-roster-head">
        <div class="staff-roster-title">
          <Users :size="21" aria-hidden="true" />
          <h2 id="staff-roster-title">本店员工</h2>
          <span v-if="roster.data.value" class="staff-count">{{ roster.data.value.total }} 人</span>
        </div>
        <p>查看登录状态，按需重置密码或停用账号。</p>
      </header>
      <ReadState :pending="roster.pending.value" :error="roster.error.value" page-entrance @retry="roster.reload">
        <StatusBlock v-if="!roster.data.value?.items.length" title="暂无店员"
          message="添加第一位店员后，就能用独立账号处理本店预约。">
          <button v-if="!createForm" type="button" class="button button-quiet" @click="toggleCreate">新增第一位店员</button>
        </StatusBlock>
        <ul v-else class="staff-list plain-list">
          <li v-for="row in roster.data.value.items" :key="row.id" class="staff-row">
            <button type="button" class="staff-row-toggle" :aria-expanded="expanded === row.id"
              :aria-controls="`staff-details-${row.id}`" @click="expanded = expanded === row.id ? null : row.id">
              <span class="staff-initial" aria-hidden="true">{{ Array.from(row.nickname || '员')[0] }}</span>
              <span class="staff-row-name"><strong>{{ row.nickname }}</strong><small>{{ row.phone }}</small></span>
              <span class="staff-badge" :data-tone="badge(row)[1]">{{ badge(row)[0] }}</span>
              <ChevronDown class="staff-chevron" :size="18" aria-hidden="true" />
            </button>
            <Transition name="staff-reveal">
              <div v-if="expanded === row.id" :id="`staff-details-${row.id}`" class="staff-row-details">
                <dl>
                  <div><dt>最近登录</dt><dd>{{ formatTime(row.lastLoginAt) || '尚未登录' }}</dd></div>
                  <div v-if="row.temporaryPasswordExpiresAt"><dt>临时密码到期</dt><dd>{{ formatTime(row.temporaryPasswordExpiresAt) }}</dd></div>
                </dl>
                <p v-if="row.platformDisabled">此账号由平台停用，店长不能解除平台限制。</p>
                <div class="actions">
                  <button type="button" class="button button-quiet" :disabled="row.platformDisabled || row.storeDisabled" @click="confirm('reset', row)">重置密码</button>
                  <button type="button" class="button button-quiet" @click="confirm(row.storeDisabled ? 'enable' : 'disable', row)">{{ row.storeDisabled ? '恢复店员' : '停用店员' }}</button>
                </div>
              </div>
            </Transition>
          </li>
        </ul>
        <PageLinks v-if="roster.data.value" :result="roster.data.value" :to-page="toPage" />
      </ReadState>
    </section>

    <AccountDialog v-if="receipt || confirmation" ref="dialog" :title="dialogTitle" :busy="write.pending.value"
      :tone="!receipt && confirmation?.kind === 'disable' ? 'danger' : 'default'" @close="closeDialog">
      <template #icon><KeyRound v-if="receipt || confirmation?.kind === 'reset'" :size="20" /><Shield v-else :size="20" /></template>
      <template v-if="receipt">
        <p class="staff-dialog-message">请将手机号与临时密码通过私密渠道交给 {{ receipt.staff.nickname }}。密码仅此处展示，有效期 24 小时。</p>
        <dl class="staff-receipt"><dt>登录手机号</dt><dd>{{ receipt.staff.phone }}</dd></dl>
        <label class="staff-password-label">临时密码
          <span class="staff-secret">
            <input ref="receiptInput" :value="receipt.temporaryPassword" readonly autocomplete="off" spellcheck="false" />
            <button type="button" class="button button-quiet" aria-label="复制临时密码" @click="copyPassword"><Copy :size="17" aria-hidden="true" /></button>
          </span>
        </label>
        <p v-if="copied" class="staff-copy-feedback" role="status">{{ copied }}</p>
      </template>
      <template v-else>
        <p v-if="confirmation.kind === 'reset'" class="staff-dialog-message">为 {{ confirmation.row.nickname }} 生成新临时密码；当前密码和现有会话将失效。</p>
        <p v-else-if="confirmation.kind === 'disable'" class="staff-dialog-message">停用后，{{ confirmation.row.nickname }} 将不能登录或继续操作。已有订单与历史记录不受影响。</p>
        <p v-else class="staff-dialog-message">恢复 {{ confirmation.row.nickname }} 的门店登录权限。平台停用（若有）仍然有效，旧会话不会恢复。</p>
        <p v-if="write.error.value" class="staff-error" role="alert">{{ write.error.value.message }}</p>
      </template>
      <template #footer>
        <button v-if="receipt" type="button" class="button button-primary" @click="dialog.close()">完成</button>
        <template v-else>
          <button type="button" class="button button-quiet" :disabled="write.pending.value" @click="dialog.close()">取消</button>
          <button type="button" class="button button-primary" :disabled="write.pending.value" @click="apply">{{ write.pending.value ? '正在提交…' : `确认${confirmation.kind === 'reset' ? '重置' : confirmation.kind === 'disable' ? '停用' : '恢复'}` }}</button>
        </template>
      </template>
    </AccountDialog>
  </div>
</template>
