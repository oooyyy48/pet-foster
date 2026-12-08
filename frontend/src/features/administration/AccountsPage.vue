<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import { roleName } from '@/app/router/access'
import { ApiError } from '@/shared/api/api-error'
import { useSessionStore } from '@/features/auth/session.store'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { createAdmin, listAccounts, setOperationPermission, updateAccount } from './api'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const states = { ACTIVE: '已启用', DISABLED: '已停用' }
const filters = computed(() => ({
  keyword: typeof route.query.keyword === 'string' ? route.query.keyword : '',
  role: Object.hasOwn(roleName, route.query.role) ? route.query.role : '',
  status: Object.hasOwn(states, route.query.status) ? route.query.status : '',
}))
const draft = reactive({ ...filters.value })
const page = computed(() => ({ ...filters.value, page: pageNumber(route.query.page) }))
const accounts = useRead(page, (query, signal) => listAccounts(Object.fromEntries(Object.entries(query).filter(([, value]) => value)), signal))
const write = useWrite()
const creation = useWrite()
const creating = ref(false)
const blankAdmin = () => ({ phone: '', nickname: '', password: '', reason: '' })
const adminForm = reactive(blankAdmin())
const selected = ref(null)
const reason = ref('')
const permission = useWrite()
const permissionTarget = ref(null)
const permissionForm = reactive({ code: 'ORDER_EXCEPTIONS', enabled: true, reason: '' })
const scopes = { ORDER_EXCEPTIONS: '异常订单处置', REFUND_REVIEW: '退款审核', INSTITUTION_REVIEW: '机构审核',
  COMPLAINT_RESOLUTION: '投诉仲裁', WITHDRAWAL_REVIEW: '提现审核' }
function choosePermission(account) {
  permissionTarget.value = account
  Object.assign(permissionForm, { code: 'ORDER_EXCEPTIONS', enabled: true, reason: '' })
  permission.error.value = null
  permission.notice.value = ''
  selected.value = null
}
function submitPermission() {
  return permission.run(async (signal) => {
    await setOperationPermission(permissionTarget.value.id, permissionForm.code,
      { enabled: permissionForm.enabled, reason: permissionForm.reason }, signal)
    permissionTarget.value = null
  }, '审批权限已更新。')
}
watch(filters, (value) => Object.assign(draft, value))
function toPage(page, filters = draft) {
  return { query: { keyword: filters.keyword || undefined, role: filters.role || undefined, status: filters.status || undefined, page: page > 1 ? page : undefined } }
}
function search() {
  selected.value = null
  permissionTarget.value = null
  const target = toPage(1)
  if (router.resolve(target).fullPath === route.fullPath) accounts.reload()
  else router.push(target)
}
function closeCreation() {
  creating.value = false
  Object.assign(adminForm, blankAdmin())
}
function submitAdmin() {
  return creation.run(async (signal) => {
    await createAdmin({ ...adminForm }, signal)
    closeCreation()
    accounts.reload()
  }, '管理员账号已创建。')
}
function choose(account) {
  permissionTarget.value = null
  selected.value = account
  reason.value = ''
  write.error.value = null
  write.notice.value = ''
}
function submit() {
  const account = selected.value
  const status = account.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  return write.run(async (signal) => {
    if (!reason.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写账号状态变更原因。')
    try {
      await updateAccount(account.id, { status, reason: reason.value.trim() }, signal)
      selected.value = null
    } finally {
      if (!signal.aborted) accounts.reload()
    }
  }, status === 'DISABLED' ? '账号已停用。' : '账号已启用。')
}
</script>
<template>
  <div class="page-heading" data-page-enter="shell">
    <h1>账号管理</h1>
    <button v-if="session.account?.siteOwner" class="button button-primary" type="button" :aria-expanded="creating"
      @click="creating ? closeCreation() : creating = true">创建管理员</button>
  </div>
  <WriteState :error="creation.error.value" :notice="creation.notice.value" />
  <form v-if="creating" class="work-section work-form" @submit.prevent="submitAdmin">
    <fieldset class="form-reset" :disabled="creation.pending.value">
      <legend>新管理员</legend>
      <label class="form-field">手机号<input v-model.trim="adminForm.phone" type="tel" autocomplete="off" maxlength="32" required /></label>
      <label class="form-field">昵称（选填）<input v-model.trim="adminForm.nickname" maxlength="80" /></label>
      <label class="form-field">密码<input v-model="adminForm.password" type="password" autocomplete="new-password" minlength="12" maxlength="72" required /></label>
      <label class="form-field">创建原因<textarea v-model.trim="adminForm.reason" maxlength="500" rows="2" required /></label>
      <div class="actions work-form">
        <button class="button button-primary" type="submit">创建账号</button>
        <button class="button button-quiet" type="button" @click="closeCreation">取消</button>
      </div>
    </fieldset>
  </form>
  <form class="actions work-form" data-page-enter="shell" @submit.prevent="search">
    <label class="form-field">手机号或昵称<input v-model.trim="draft.keyword" type="search" maxlength="80" /></label>
    <label class="form-field">角色<select v-model="draft.role"><option value="">全部角色</option><option v-for="(label, role) in roleName" :key="role" :value="role">{{ label }}</option></select></label>
    <label class="form-field">账号状态<select v-model="draft.status"><option value="">全部状态</option><option v-for="(label, status) in states" :key="status" :value="status">{{ label }}</option></select></label>
    <button class="button button-primary" type="submit" :disabled="write.pending.value">筛选账号</button>
  </form>
  <WriteState :error="write.error.value" :notice="write.notice.value" />
  <WriteState :error="permission.error.value" :notice="permission.notice.value" />
  <form v-if="permissionTarget" class="work-section work-form" @submit.prevent="submitPermission">
    <h2>编辑审批权限 · {{ permissionTarget.nickname || permissionTarget.phone }}</h2>
    <fieldset class="form-reset" :disabled="permission.pending.value">
      <div class="field-grid">
        <label class="form-field">权限<select v-model="permissionForm.code">
          <option v-for="(label, code) in scopes" :key="code" :value="code">{{ label }}</option>
        </select></label>
        <label class="form-field">变更<select v-model="permissionForm.enabled">
          <option :value="true">授予</option><option :value="false">撤销</option>
        </select></label>
      </div>
      <label class="form-field">原因<textarea v-model.trim="permissionForm.reason" rows="2" maxlength="1000" required /></label>
      <div class="actions work-form"><button class="button button-primary" type="submit">保存</button><button class="button button-quiet" type="button" @click="permissionTarget = null">取消</button></div>
    </fieldset>
  </form>
  <section v-if="selected" class="work-section">
    <h2>{{ selected.status === 'ACTIVE' ? '停用账号' : '启用账号' }}</h2>
    <p>{{ selected.nickname || selected.phone }} · {{ selected.phone }}</p>
    <form class="work-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value || accounts.pending.value">
        <label class="form-field">变更原因<textarea v-model="reason" maxlength="500" rows="3" required /></label>
        <div class="actions work-form">
          <button type="submit" class="button button-primary">{{ selected.status === 'ACTIVE' ? '确认停用' : '确认启用' }}</button>
          <button type="button" class="button button-quiet" @click="selected = null">返回</button>
        </div>
      </fieldset>
    </form>
  </section>
  <ReadState page-entrance :pending="accounts.pending.value" :error="accounts.error.value" @retry="accounts.reload">
    <StatusBlock v-if="!accounts.data.value?.items.length" title="暂无匹配账号" />
    <div v-else class="table-wrap work-section" tabindex="0" aria-label="账号列表">
      <table><caption>账号列表</caption><thead><tr><th scope="col">账号</th><th scope="col">角色</th><th scope="col">状态</th><th scope="col">最近登录</th><th scope="col">操作</th></tr></thead>
        <tbody><tr v-for="item in accounts.data.value.items" :key="item.id" data-page-enter="row">
          <th scope="row">{{ item.nickname || item.phone }}<p v-if="item.nickname">{{ item.phone }}</p></th>
          <td>{{ roleName[item.role] }}</td><td>{{ states[item.status] }}</td>
          <td>{{ formatTime(item.lastLoginAt, 'Asia/Shanghai') || '尚未登录' }}</td>
          <td><span v-if="item.role === 'ADMIN' && (!session.account?.siteOwner || item.id === session.account?.id)">{{ item.id === session.account?.id ? '当前账号' : '—' }}</span><button v-else type="button" class="button button-quiet" :disabled="write.pending.value" @click="choose(item)">{{ item.status === 'ACTIVE' ? '停用' : '启用' }}</button>
            <button v-if="item.role === 'ADMIN' && session.account?.siteOwner && item.id !== session.account?.id"
              type="button" class="button button-quiet" @click="choosePermission(item)">审批权限</button>
          </td>
        </tr></tbody>
      </table>
    </div>
    <PageLinks v-if="accounts.data.value" :result="accounts.data.value" :to-page="(page) => toPage(page, filters)" />
  </ReadState>
</template>
