<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BadgeCheck, CheckCircle2, ChevronDown, CircleAlert, CircleSlash, Clock3, KeyRound, Plus,
  RefreshCw, Search, ShieldAlert, UserRound, Users, X,
} from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import { roleName } from '@/app/router/access'
import { ApiError } from '@/shared/api/api-error'
import { useSessionStore } from '@/features/auth/session.store'
import PageLinks from '@/shared/ui/PageLinks.vue'
import AccountDialog from './AccountDialog.vue'
import { createAdmin, listAccounts, setOperationPermission, updateAccount } from './api'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()

const states = { ACTIVE: '已启用', DISABLED: '已停用' }
const statusTabs = [
  { value: '', label: '全部账号' },
  { value: 'ACTIVE', label: '已启用' },
  { value: 'DISABLED', label: '已停用' },
]
const scopes = {
  ORDER_EXCEPTIONS: '异常订单处置',
  REFUND_REVIEW: '退款审核',
  INSTITUTION_REVIEW: '机构审核',
  COMPLAINT_RESOLUTION: '投诉仲裁',
  WITHDRAWAL_REVIEW: '提现审核',
}

const filters = computed(() => ({
  keyword: typeof route.query.keyword === 'string' ? route.query.keyword : '',
  role: Object.hasOwn(roleName, route.query.role) ? route.query.role : '',
  status: Object.hasOwn(states, route.query.status) ? route.query.status : '',
}))
const draft = reactive({ keyword: filters.value.keyword, role: filters.value.role })
const page = computed(() => ({ ...filters.value, page: pageNumber(route.query.page) }))
const accounts = useRead(page, (query, signal) => listAccounts(Object.fromEntries(Object.entries(query).filter(([, value]) => value)), signal))

const write = useWrite()
const creation = useWrite()
const permission = useWrite()

const creating = ref(false)
const blankAdmin = () => ({ phone: '', nickname: '', password: '', reason: '' })
const adminForm = reactive(blankAdmin())

const selected = ref(null)
const reason = ref('')
const statusDialog = ref()

const permissionTarget = ref(null)
const permissionDialog = ref()
const permissionForm = reactive({ code: 'ORDER_EXCEPTIONS', enabled: true, reason: '' })

const expandedId = ref(null)
const flash = ref('')
let flashTimer

const hasFilters = computed(() => Boolean(filters.value.keyword || filters.value.role || filters.value.status))
const items = computed(() => accounts.data.value?.items || [])

function announce(text) {
  if (!text) return
  flash.value = text
  clearTimeout(flashTimer)
  flashTimer = setTimeout(() => { flash.value = '' }, 8000)
}

onBeforeUnmount(() => clearTimeout(flashTimer))

function accountName(account) {
  return account?.nickname || account?.phone || ''
}

function initialOf(account) {
  return (account?.nickname || account?.phone || '?').trim().slice(0, 1).toUpperCase()
}

function loginLabel(account) {
  const time = formatTime(account.lastLoginAt, 'Asia/Shanghai')
  return time ? '最近登录 ' + time : '尚未登录'
}

function detailId(account) {
  return 'account-detail-' + account.id
}

function isSelf(account) {
  return account.id === session.account?.id
}

function canToggle(account) {
  return !(account.role === 'ADMIN' && (!session.account?.siteOwner || isSelf(account)))
}

function canPermission(account) {
  return account.role === 'ADMIN' && session.account?.siteOwner && !isSelf(account)
}

function toggleDetails(account) {
  expandedId.value = expandedId.value === account.id ? null : account.id
}

function toPage(target, source = filters.value) {
  return {
    query: {
      keyword: source.keyword || undefined,
      role: source.role || undefined,
      status: source.status || undefined,
      page: target > 1 ? target : undefined,
    },
  }
}

function search() {
  expandedId.value = null
  const target = toPage(1, { ...draft, status: filters.value.status })
  if (router.resolve(target).fullPath === route.fullPath) accounts.reload()
  else router.push(target)
}

function setStatus(value) {
  if (value === filters.value.status) return
  expandedId.value = null
  router.push(toPage(1, { keyword: filters.value.keyword, role: filters.value.role, status: value }))
}

function clearFilters() {
  draft.keyword = ''
  draft.role = ''
  expandedId.value = null
  router.push({ query: {} })
}

watch(filters, (value) => {
  draft.keyword = value.keyword
  draft.role = value.role
})

function openStatus(account) {
  permissionTarget.value = null
  reason.value = ''
  write.error.value = null
  write.notice.value = ''
  selected.value = account
}

function closeStatus() {
  selected.value = null
}

async function submitStatus() {
  const account = selected.value
  if (!account) return
  const status = account.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  await write.run(async (signal) => {
    if (!reason.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写账号状态变更原因。')
    await updateAccount(account.id, { status, reason: reason.value.trim() }, signal)
    if (!signal.aborted) accounts.reload()
  }, status === 'DISABLED' ? '账号已停用。' : '账号已启用。')
  if (!write.error.value) {
    await statusDialog.value?.close()
    announce(write.notice.value)
  }
}

function choosePermission(account) {
  selected.value = null
  Object.assign(permissionForm, { code: 'ORDER_EXCEPTIONS', enabled: true, reason: '' })
  permission.error.value = null
  permission.notice.value = ''
  permissionTarget.value = account
}

function closePermission() {
  permissionTarget.value = null
}

async function submitPermission() {
  const target = permissionTarget.value
  if (!target) return
  await permission.run(async (signal) => {
    await setOperationPermission(target.id, permissionForm.code,
      { enabled: permissionForm.enabled, reason: permissionForm.reason }, signal)
  }, '审批权限已更新。')
  if (!permission.error.value) {
    await permissionDialog.value?.close()
    announce(permission.notice.value)
  }
}

function toggleCreating() {
  creating.value = !creating.value
  if (!creating.value) Object.assign(adminForm, blankAdmin())
  creation.error.value = null
  creation.notice.value = ''
}

function closeCreation() {
  creating.value = false
  Object.assign(adminForm, blankAdmin())
}

async function submitAdmin() {
  await creation.run(async (signal) => {
    await createAdmin({ ...adminForm }, signal)
    accounts.reload()
  }, '管理员账号已创建。')
  if (!creation.error.value) {
    closeCreation()
    announce(creation.notice.value)
  }
}
</script>

<template>
  <div class="accounts-page">
    <header class="accounts-heading" data-page-enter="shell">
      <div class="accounts-title">
        <h1>账号管理</h1>
        <p>查看平台用户、机构与管理员账号，处理启用停用与审批权限。</p>
      </div>
      <div class="accounts-head-actions">
        <span v-if="accounts.data.value && !accounts.pending.value" class="accounts-total">
          <Users :size="14" aria-hidden="true" /> 共 {{ accounts.data.value.total }} 个账号
        </span>
        <button type="button" class="button button-quiet" :disabled="accounts.pending.value" @click="accounts.reload">
          <RefreshCw :size="15" :class="{ 'is-spinning': accounts.pending.value }" aria-hidden="true" />
          {{ accounts.pending.value ? '刷新中…' : '刷新' }}
        </button>
        <button v-if="session.account?.siteOwner" type="button" class="button button-primary"
          :aria-expanded="creating" aria-controls="create-admin-panel" @click="toggleCreating">
          <Plus :size="16" aria-hidden="true" /> 创建管理员
        </button>
      </div>
    </header>

    <section class="accounts-toolbar" data-page-enter="shell" aria-label="账号筛选">
      <div class="status-tabs" role="group" aria-label="账号状态"
        :style="{ '--status-index': statusTabs.findIndex(tab => tab.value === filters.status) }">
        <span class="status-tab-indicator" aria-hidden="true"></span>
        <button v-for="tab in statusTabs" :key="tab.value || 'all'" type="button" class="status-tab"
          :data-status="tab.value" :aria-pressed="filters.status === tab.value"
          @click="setStatus(tab.value)">{{ tab.label }}</button>
      </div>
      <form class="accounts-search" @submit.prevent="search">
        <label class="search-field">
          <Search :size="16" class="search-icon" aria-hidden="true" />
          <span class="visually-hidden">手机号或昵称</span>
          <input v-model.trim="draft.keyword" type="search" maxlength="80" placeholder="搜索手机号或昵称" />
          <button v-if="draft.keyword" type="button" class="search-clear" aria-label="清空关键词"
            @click="draft.keyword = ''"><X :size="14" aria-hidden="true" /></button>
        </label>
        <label class="role-select">
          <span class="visually-hidden">角色</span>
          <select v-model="draft.role">
            <option value="">全部角色</option>
            <option v-for="(label, role) in roleName" :key="role" :value="role">{{ label }}</option>
          </select>
        </label>
        <button class="button button-primary" type="submit" :disabled="accounts.pending.value">筛选账号</button>
      </form>
    </section>

    <Transition name="flash">
      <div v-if="flash" class="accounts-flash" role="status">
        <CheckCircle2 :size="18" aria-hidden="true" />
        <p>{{ flash }}</p>
        <button type="button" class="flash-close" aria-label="关闭提示" @click="flash = ''"><X :size="15" aria-hidden="true" /></button>
      </div>
    </Transition>

    <Transition name="panel">
      <form v-if="creating" id="create-admin-panel" class="create-panel" data-page-enter="body" @submit.prevent="submitAdmin">
        <header class="create-panel-head">
          <div>
            <h2>创建管理员</h2>
            <p>新管理员默认可以处置异常订单，其他审批权限可在列表中继续授予。</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭创建管理员" @click="closeCreation"><X :size="18" aria-hidden="true" /></button>
        </header>
        <fieldset class="form-reset create-fields" :disabled="creation.pending.value">
          <label class="form-field">手机号<input v-model.trim="adminForm.phone" type="tel" autocomplete="off" maxlength="32" required /></label>
          <label class="form-field">昵称（选填）<input v-model.trim="adminForm.nickname" maxlength="80" /></label>
          <label class="form-field">密码<input v-model="adminForm.password" type="password" autocomplete="new-password" minlength="12" maxlength="72" required /></label>
          <label class="form-field field-wide">创建原因<textarea v-model.trim="adminForm.reason" maxlength="500" rows="2" required /></label>
        </fieldset>
        <p v-if="creation.error.value" class="inline-error" role="alert">{{ creation.error.value.message }}</p>
        <div class="create-actions">
          <button class="button button-primary" type="submit" :disabled="creation.pending.value">
            {{ creation.pending.value ? '正在创建…' : '创建账号' }}
          </button>
          <button class="button button-quiet" type="button" :disabled="creation.pending.value" @click="closeCreation">取消</button>
        </div>
      </form>
    </Transition>

    <p v-if="hasFilters && items.length && !accounts.pending.value && !accounts.error.value" class="filter-note" role="status">
      已应用筛选，当前显示 {{ accounts.data.value?.total ?? 0 }} 个账号
      <button type="button" class="inline-reset" @click="clearFilters">清除筛选</button>
    </p>

    <section v-if="accounts.pending.value" class="accounts-skeletons" role="status" aria-busy="true" aria-label="正在读取账号">
      <p class="visually-hidden">正在读取…</p>
      <div v-for="n in 4" :key="n" class="account-skeleton" aria-hidden="true">
        <span class="skeleton-avatar" />
        <span class="skeleton-line" />
        <span class="skeleton-pill" />
      </div>
    </section>

    <section v-else-if="accounts.error.value" class="accounts-state" data-tone="error" role="alert">
      <span class="state-icon" aria-hidden="true"><ShieldAlert :size="20" /></span>
      <div class="state-copy">
        <h2>{{ accounts.error.value.status === 403 ? '没有访问权限' : '账号列表读取失败' }}</h2>
        <p>{{ accounts.error.value.message }}</p>
        <p v-if="accounts.error.value.requestId" class="state-ref">请求编号 {{ accounts.error.value.requestId }}</p>
      </div>
      <button type="button" class="button button-quiet" @click="accounts.reload">重新加载</button>
    </section>

    <section v-else-if="!items.length" class="accounts-state" data-tone="empty" role="status">
      <span class="state-icon" aria-hidden="true"><Users :size="20" /></span>
      <div class="state-copy">
        <h2>暂无匹配账号</h2>
        <p>{{ hasFilters ? '没有账号符合当前筛选条件，可以放宽条件后再试。' : '平台还没有可管理的账号。' }}</p>
      </div>
      <button v-if="hasFilters" type="button" class="button button-quiet" @click="clearFilters">清除筛选</button>
      <button v-else type="button" class="button button-quiet" @click="accounts.reload">刷新列表</button>
    </section>

    <template v-else>
      <TransitionGroup name="account-row" tag="ul" class="account-list plain-list">
        <li v-for="item in items" :key="item.id" class="account-card" :class="{ 'is-open': expandedId === item.id }"
          :data-status="item.status" data-page-enter="row">
          <div class="account-main">
            <span class="account-avatar" :data-role="item.role" aria-hidden="true">{{ initialOf(item) }}</span>
            <div class="account-identity">
              <p class="account-name">{{ accountName(item) }}<span v-if="isSelf(item)" class="self-chip">当前账号</span></p>
              <p class="account-sub">{{ item.nickname ? item.phone : roleName[item.role] }}</p>
            </div>
            <div class="account-meta">
              <span class="role-chip" :data-role="item.role">{{ roleName[item.role] }}</span>
              <span class="status-pill" :data-status="item.status">
                <CheckCircle2 v-if="item.status === 'ACTIVE'" :size="13" aria-hidden="true" />
                <CircleSlash v-else :size="13" aria-hidden="true" />
                {{ states[item.status] }}
              </span>
              <span class="account-login"><Clock3 :size="13" aria-hidden="true" />{{ loginLabel(item) }}</span>
            </div>
            <div class="account-actions">
              <span v-if="!canToggle(item)" class="account-locked">{{ isSelf(item) ? '当前账号' : '—' }}</span>
              <button v-else type="button" class="button button-quiet account-action" :disabled="write.pending.value"
                @click="openStatus(item)">{{ item.status === 'ACTIVE' ? '停用' : '启用' }}</button>
              <button v-if="canPermission(item)" type="button" class="button button-quiet account-action"
                @click="choosePermission(item)">审批权限</button>
              <button type="button" class="detail-toggle" :aria-expanded="expandedId === item.id"
                :aria-controls="detailId(item)" @click="toggleDetails(item)">
                <span>{{ expandedId === item.id ? '收起' : '详情' }}</span>
                <ChevronDown :size="15" aria-hidden="true" />
              </button>
            </div>
          </div>
          <div :id="detailId(item)" class="account-detail" :class="{ 'is-open': expandedId === item.id }">
            <div class="account-detail-clip">
              <div class="account-detail-body">
                <dl class="account-facts">
                  <div><dt>账号 ID</dt><dd class="tabular">{{ item.id }}</dd></div>
                  <div><dt>手机号</dt><dd class="tabular">{{ item.phone }}</dd></div>
                  <div><dt>邮箱</dt><dd>{{ item.email || '未填写' }}</dd></div>
                  <div><dt>创建时间</dt><dd>{{ formatTime(item.createdAt, 'Asia/Shanghai') || '—' }}</dd></div>
                  <div><dt>最近登录</dt><dd>{{ formatTime(item.lastLoginAt, 'Asia/Shanghai') || '尚未登录' }}</dd></div>
                  <div><dt>账号状态</dt><dd>{{ states[item.status] }}</dd></div>
                </dl>
                <p v-if="item.role === 'ADMIN'" class="account-detail-hint">
                  <KeyRound :size="14" aria-hidden="true" />
                  <span>{{ canPermission(item) ? '管理员可被授予异常订单、退款、机构、投诉与提现五类审批权限，点击上方「审批权限」调整。' : '仅站点所有者可调整其他管理员的审批权限。' }}</span>
                </p>
              </div>
            </div>
          </div>
        </li>
      </TransitionGroup>
      <PageLinks v-if="accounts.data.value" :result="accounts.data.value" :to-page="(target) => toPage(target)" />
    </template>

    <AccountDialog v-if="selected" ref="statusDialog" :title="selected.status === 'ACTIVE' ? '停用账号' : '启用账号'"
      :subtitle="accountName(selected) + ' · ' + selected.phone" :tone="selected.status === 'ACTIVE' ? 'danger' : 'default'"
      :busy="write.pending.value" @close="closeStatus">
      <template #icon><UserRound :size="18" /></template>
      <div class="dialog-summary">
        <span class="summary-label">账号状态</span>
        <span class="status-pill" :data-status="selected.status">{{ states[selected.status] }}</span>
        <span class="summary-arrow" aria-hidden="true">→</span>
        <span class="status-pill" :data-status="selected.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'">
          {{ states[selected.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'] }}
        </span>
      </div>
      <label class="form-field">变更原因
        <textarea v-model.trim="reason" rows="4" maxlength="500" :disabled="write.pending.value"
          placeholder="说明本次变更的原因，会写入账号审计记录。" required />
      </label>
      <p v-if="selected.status === 'ACTIVE'" class="dialog-hint" data-tone="warn">
        <CircleAlert :size="16" aria-hidden="true" />
        <span>停用后该账号会立即退出登录，无法继续访问平台，直到重新启用。</span>
      </p>
      <p v-else class="dialog-hint" data-tone="ok">
        <BadgeCheck :size="16" aria-hidden="true" />
        <span>启用后该账号将恢复登录与原有权限，历史数据保持不变。</span>
      </p>
      <p v-if="write.error.value" class="inline-error" role="alert">{{ write.error.value.message }}</p>
      <template #footer>
        <button type="button" class="button button-quiet" :disabled="write.pending.value" @click="statusDialog?.close()">取消</button>
        <button type="button" class="button"
          :class="selected.status === 'ACTIVE' ? 'button-danger' : 'button-primary'"
          :disabled="write.pending.value" @click="submitStatus">
          {{ write.pending.value ? '正在保存…' : (selected.status === 'ACTIVE' ? '确认停用' : '确认启用') }}
        </button>
      </template>
    </AccountDialog>

    <AccountDialog v-if="permissionTarget" ref="permissionDialog" title="审批权限"
      :subtitle="accountName(permissionTarget) + ' · ' + permissionTarget.phone" :busy="permission.pending.value"
      @close="closePermission">
      <template #icon><KeyRound :size="18" /></template>
      <div class="field-grid">
        <label class="form-field">权限
          <select v-model="permissionForm.code" :disabled="permission.pending.value">
            <option v-for="(label, code) in scopes" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label class="form-field">变更
          <select v-model="permissionForm.enabled" :disabled="permission.pending.value">
            <option :value="true">授予</option>
            <option :value="false">撤销</option>
          </select>
        </label>
      </div>
      <label class="form-field">原因
        <textarea v-model.trim="permissionForm.reason" rows="3" maxlength="1000" :disabled="permission.pending.value"
          placeholder="说明授权或撤销的原因，会写入审计记录。" required />
      </label>
      <p class="dialog-hint" data-tone="ok">
        <KeyRound :size="16" aria-hidden="true" />
        <span>审批权限决定该管理员可以处理哪些平台审批，保存后立即生效。</span>
      </p>
      <p v-if="permission.error.value" class="inline-error" role="alert">{{ permission.error.value.message }}</p>
      <template #footer>
        <button type="button" class="button button-quiet" :disabled="permission.pending.value" @click="permissionDialog?.close()">取消</button>
        <button type="button" class="button button-primary" :disabled="permission.pending.value" @click="submitPermission">
          {{ permission.pending.value ? '正在保存…' : '保存权限' }}
        </button>
      </template>
    </AccountDialog>
  </div>
</template>

<style scoped>
.accounts-page { display: grid; gap: 1.1rem; max-width: 74rem; }
.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.accounts-heading { display: flex; align-items: end; justify-content: space-between; flex-wrap: wrap; gap: .9rem 1.4rem; }
.accounts-title p { margin-top: .35rem; color: var(--muted); font-size: .95rem; }
.accounts-head-actions { display: flex; align-items: center; flex-wrap: wrap; gap: .55rem; }
.accounts-head-actions .button { gap: .4rem; white-space: nowrap; }
.accounts-total {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  padding: .32rem .7rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--muted);
  font-size: .82rem;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.accounts-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: .75rem;
  padding: .6rem .7rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.status-tabs {
  --status-tab-gap: .15rem;
  position: relative;
  display: inline-grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  width: fit-content;
  max-width: 100%;
  gap: var(--status-tab-gap);
  padding: .2rem;
  border-radius: 999px;
  background: var(--tint);
}
.status-tab-indicator {
  position: absolute;
  grid-area: 1 / 1 / 2 / 2;
  inset: 0;
  border-radius: 999px;
  background: var(--surface);
  box-shadow: 0 1px 3px rgb(41 44 35 / .16);
  pointer-events: none;
  transform: translateX(calc(var(--status-index) * (100% + var(--status-tab-gap))));
  transition: transform .24s cubic-bezier(.22, .75, .24, 1);
}
.status-tab {
  position: relative;
  min-height: 36px;
  padding: .25rem .85rem;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--muted);
  font-size: .86rem;
  font-weight: 650;
  cursor: pointer;
  transition: color .18s ease;
}
.status-tab:hover, .status-tab[aria-pressed="true"] { color: var(--ink); }
.status-tab[data-status="DISABLED"] { color: var(--error); }
@media (forced-colors: active) {
  .status-tab-indicator { border: 1px solid Highlight; }
}
.accounts-search { display: flex; align-items: center; flex: 1; flex-wrap: nowrap; justify-content: flex-end; gap: .5rem; min-width: 0; }
.search-field { position: relative; display: flex; align-items: center; flex: 1 1 12rem; max-width: 20rem; min-width: 0; }
.search-field input { min-height: 42px; padding-inline: 2.2rem 2rem; border-radius: 10px; }
.search-icon { position: absolute; left: .7rem; color: var(--muted); pointer-events: none; }
.search-clear {
  position: absolute;
  right: .4rem;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}
.search-clear:hover { background: var(--tint); color: var(--ink); }
.role-select select { min-height: 42px; border-radius: 10px; background: var(--surface); }
.accounts-search .button { min-height: 42px; }

.accounts-flash {
  display: flex;
  align-items: center;
  gap: .55rem;
  padding: .65rem .85rem;
  border: 1px solid rgb(56 81 57 / .18);
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.accounts-flash p { margin: 0; color: inherit; font-size: .9rem; font-weight: 650; }
.flash-close {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  margin-inline-start: auto;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: inherit;
  cursor: pointer;
}
.flash-close:hover { background: rgb(56 81 57 / .12); }

.filter-note { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; color: var(--muted); font-size: .86rem; }
.inline-reset { padding: 0; border: 0; background: none; color: var(--accent); font-weight: 650; font-size: inherit; cursor: pointer; }
.inline-reset:hover { text-decoration: underline; }

.create-panel {
  display: grid;
  gap: .9rem;
  padding: 1.05rem 1.15rem 1.15rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
  box-shadow: 0 20px 44px -38px rgb(49 38 21 / .55);
}
.create-panel-head { display: flex; align-items: start; justify-content: space-between; gap: .75rem; }
.create-panel-head h2 { margin: 0; font-size: 1.05rem; }
.create-panel-head p { margin-top: .15rem; font-size: .86rem; color: var(--muted); }
.icon-button {
  display: grid;
  place-items: center;
  flex: none;
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}
.icon-button:hover { background: var(--tint); color: var(--ink); }
.create-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(15rem, 100%), 1fr)); gap: .8rem 1rem; }
.create-actions { display: flex; flex-wrap: wrap; gap: .55rem; }

.accounts-skeletons { display: grid; gap: .7rem; }
.account-skeleton {
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 1.05rem 1.1rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.skeleton-avatar { width: 2.6rem; height: 2.6rem; border-radius: 50%; background: var(--tint); }
.skeleton-line { flex: 1; height: .9rem; border-radius: 6px; background: var(--tint); }
.skeleton-pill { width: 5rem; height: 1.5rem; border-radius: 999px; background: var(--tint); }

.accounts-state {
  display: flex;
  align-items: center;
  gap: .9rem;
  flex-wrap: wrap;
  padding: 1.1rem 1.2rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.state-icon { display: grid; flex: none; place-items: center; width: 42px; height: 42px; border-radius: 12px; background: var(--tint); color: var(--muted); }
.accounts-state[data-tone="error"] .state-icon { background: var(--error-soft); color: var(--error); }
.state-copy { min-width: 0; flex: 1; }
.state-copy h2 { margin: 0; font-size: 1.02rem; }
.state-copy p { margin-top: .2rem; font-size: .88rem; color: var(--muted); overflow-wrap: anywhere; }
.state-ref { font-variant-numeric: tabular-nums; }

.account-list { display: grid; gap: .7rem; }
.account-card {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
  transition: border-color .18s ease, box-shadow .18s ease;
}
.account-card:hover { border-color: rgb(56 81 57 / .32); }
.account-card.is-open { border-color: rgb(56 81 57 / .42); box-shadow: 0 18px 38px -34px rgb(49 38 21 / .6); }
.account-main {
  display: grid;
  grid-template-columns: 2.6rem minmax(0, 1.35fr) minmax(0, 1fr) auto;
  grid-template-areas: "avatar identity meta actions";
  align-items: center;
  gap: .55rem 1rem;
  padding: .95rem 1.05rem;
}
.account-avatar {
  grid-area: avatar;
  display: grid;
  place-items: center;
  width: 2.6rem;
  height: 2.6rem;
  border-radius: 50%;
  background: var(--tint);
  color: var(--muted);
  font-size: 1rem;
  font-weight: 750;
}
.account-avatar[data-role="ADMIN"] { background: var(--accent-soft); color: var(--accent); }
.account-avatar[data-role="INSTITUTION"] { background: #f7ecd8; color: #6d4b17; }
.account-identity { grid-area: identity; min-width: 0; }
.account-name {
  display: flex;
  align-items: center;
  gap: .45rem;
  flex-wrap: wrap;
  margin: 0;
  color: var(--ink);
  font-size: 1rem;
  font-weight: 700;
  overflow-wrap: anywhere;
}
.account-sub { margin: .15rem 0 0; color: var(--muted); font-size: .84rem; font-variant-numeric: tabular-nums; }
.self-chip {
  padding: .05rem .45rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .72rem;
  font-weight: 650;
}
.account-meta { grid-area: meta; display: flex; align-items: center; flex-wrap: wrap; gap: .4rem .65rem; }
.role-chip {
  padding: .14rem .5rem;
  border-radius: 6px;
  background: var(--tint);
  color: var(--muted);
  font-size: .76rem;
  font-weight: 650;
  white-space: nowrap;
}
.role-chip[data-role="ADMIN"] { background: var(--accent-soft); color: var(--accent); }
.role-chip[data-role="INSTITUTION"] { background: #f7ecd8; color: #6d4b17; }
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: .28rem;
  padding: .18rem .55rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .78rem;
  font-weight: 650;
  white-space: nowrap;
  transition: background-color .2s ease, color .2s ease;
}
.status-pill[data-status="DISABLED"] { background: var(--error-soft); color: var(--error); }
.account-login {
  display: inline-flex;
  align-items: center;
  gap: .3rem;
  color: var(--muted);
  font-size: .8rem;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.account-actions { grid-area: actions; display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: .4rem; }
.account-action { min-height: 38px; padding: .3rem .75rem; font-size: .85rem; }
.account-locked { color: var(--muted); font-size: .82rem; }
.detail-toggle {
  display: inline-flex;
  align-items: center;
  gap: .25rem;
  min-height: 38px;
  padding: .3rem .55rem;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  font-size: .82rem;
  font-weight: 650;
  cursor: pointer;
  transition: background-color .15s ease, color .15s ease;
}
.detail-toggle:hover { background: var(--tint); color: var(--ink); }
.detail-toggle svg { transition: rotate .22s cubic-bezier(.22, .75, .24, 1); }
.account-card.is-open .detail-toggle svg { rotate: 180deg; }

.account-detail {
  display: grid;
  grid-template-rows: 0fr;
  visibility: hidden;
  transition: grid-template-rows .26s cubic-bezier(.22, .75, .24, 1), visibility 0s linear .26s;
}
.account-detail.is-open {
  grid-template-rows: 1fr;
  visibility: visible;
  transition: grid-template-rows .26s cubic-bezier(.22, .75, .24, 1), visibility 0s;
}
.account-detail-clip { min-height: 0; overflow: hidden; }
.account-detail-body { display: grid; gap: .75rem; padding: .85rem 1.05rem 1.05rem; border-top: 1px dashed var(--line); }
.account-facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(11rem, 100%), 1fr)); gap: .7rem 1rem; margin: 0; }
.account-facts dt { color: var(--muted); font-size: .76rem; }
.account-facts dd { margin: .1rem 0 0; color: var(--ink); font-size: .9rem; overflow-wrap: anywhere; }
.account-detail-hint {
  display: flex;
  align-items: start;
  gap: .45rem;
  margin: 0;
  padding: .55rem .7rem;
  border-radius: 9px;
  background: var(--paper);
  color: var(--muted);
  font-size: .82rem;
  line-height: 1.5;
}
.account-detail-hint svg { flex: none; margin-top: .15rem; }
.tabular { font-variant-numeric: tabular-nums; }

.dialog-summary { display: flex; align-items: center; gap: .6rem; flex-wrap: wrap; padding: .7rem .85rem; border: 1px solid var(--line); border-radius: 11px; background: var(--paper); }
.summary-label { color: var(--muted); font-size: .82rem; font-weight: 650; }
.summary-arrow { color: var(--muted); }
.dialog-hint { display: flex; align-items: start; gap: .45rem; margin: 0; padding: .6rem .7rem; border-radius: 9px; background: var(--accent-soft); color: var(--accent); font-size: .84rem; line-height: 1.5; }
.dialog-hint[data-tone="warn"] { background: #fbeed6; color: #71420d; }
.dialog-hint svg { flex: none; margin-top: .15rem; }
.inline-error { margin: 0; padding: .55rem .7rem; border-radius: 9px; background: var(--error-soft); color: var(--error); font-size: .85rem; }
.button-danger { background: var(--error); color: #fff; }
.button-danger:hover:not(:disabled) { background: #76251d; }

.flash-enter-active, .flash-leave-active { transition: opacity .2s ease, transform .2s ease; }
.flash-enter-from, .flash-leave-to { opacity: 0; transform: translateY(-5px); }
.panel-enter-active, .panel-leave-active { transition: opacity .2s ease, transform .2s ease; }
.panel-enter-from, .panel-leave-to { opacity: 0; transform: translateY(-6px); }
.account-row-enter-active { transition: opacity .24s ease, transform .24s ease; }
.account-row-enter-from { opacity: 0; transform: translateY(6px); }
.account-row-leave-active { transition: opacity .16s ease; }
.account-row-leave-to { opacity: 0; }

.is-spinning { animation: account-spin .9s linear infinite; }
@keyframes account-spin { to { rotate: 360deg; } }
@media (prefers-reduced-motion: no-preference) {
  .account-skeleton { animation: account-pulse 1.6s ease-in-out infinite; }
  .account-skeleton:nth-child(2) { animation-delay: .1s; }
  .account-skeleton:nth-child(3) { animation-delay: .2s; }
  .account-skeleton:nth-child(4) { animation-delay: .3s; }
}
@keyframes account-pulse { 50% { opacity: .62; } }

@media (max-width: 62rem) {
  .accounts-toolbar { align-items: stretch; }
  .accounts-search { flex-basis: 100%; justify-content: flex-start; }
  .account-main {
    grid-template-columns: 2.6rem minmax(0, 1fr) auto;
    grid-template-areas:
      "avatar identity actions"
      "avatar meta meta";
    align-items: start;
  }
  .account-actions { justify-content: flex-end; }
}
@media (max-width: 46rem) {
  .accounts-heading { align-items: start; }
  .accounts-search { flex-wrap: wrap; }
  .search-field { flex-basis: 100%; max-width: none; }
  .role-select { flex: 1; min-width: 0; }
  .role-select select { width: 100%; }
  .accounts-search .button { flex: none; }
  .account-main {
    grid-template-columns: 2.4rem minmax(0, 1fr);
    grid-template-areas:
      "avatar identity"
      "meta meta"
      "actions actions";
    gap: .55rem .75rem;
  }
  .account-actions { justify-content: flex-start; }
  .account-facts { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .account-detail-body { padding-inline: .9rem; }
  .accounts-state > .button { margin-inline-start: 0; }
}
@media (prefers-reduced-motion: reduce) {
  .account-card, .account-detail, .detail-toggle svg, .status-tab, .status-tab-indicator { transition: none; }
  .flash-enter-active, .flash-leave-active, .panel-enter-active, .panel-leave-active,
  .account-row-enter-active, .account-row-leave-active { transition: none; }
  .is-spinning { animation: none; }
}
</style>
