<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft, BadgeCheck, Building2, CalendarClock, CheckCircle2, ChevronDown,
  CircleAlert, Clock, FileCheck2, MapPin, Phone, RefreshCw, ShieldAlert, Sparkles, User,
} from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { formatTime } from '@/shared/lib/fields'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import ReviewConfirmDialog from './ReviewConfirmDialog.vue'
import ReviewLocations from './ReviewLocations.vue'
import { reviewDetail, decideReview } from './api'
import { days, reviewLabels, reviewTypeLabel, documentLabels } from './fields'

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const { data, pending, error, reload } = useRead(id, reviewDetail, { keepDataOnReload: true })
const { pending: saving, error: saveError, notice, run } = useWrite()

const decision = ref('')
const note = ref('')
const snapshotOpen = ref(true)
const docsOpen = ref(true)
const confirmOpen = ref(false)
const confirmDialog = ref(null)

const snapshot = computed(() => data.value?.profileSnapshot)
const locationChange = computed(() => data.value?.reviewType === 'LOCATION_CHANGE')

const statusMeta = computed(() => ({
  PENDING: { label: reviewLabels.PENDING, icon: Clock, tone: 'PENDING' },
  APPROVED: { label: reviewLabels.APPROVED, icon: BadgeCheck, tone: 'APPROVED' },
  REJECTED: { label: reviewLabels.REJECTED, icon: CircleAlert, tone: 'REJECTED' },
}[data.value?.status] || { label: '审核状态', icon: Clock, tone: 'PENDING' }))

const guidanceMessage = computed(() => {
  if (!data.value) return ''
  if (data.value.status === 'APPROVED') return '该送审批次已通过审核，对应资料已按本次快照生效。'
  if (data.value.status === 'REJECTED') return '该送审批次已驳回，机构可参照下方审核意见修改后重新送审。'
  if (locationChange.value) return '改址审核期间机构仍按原址营业；若存在未结束预约，平台会拦截通过，仍可驳回并写明原因。'
  return '请逐项核对地点定位、机构信息、营业时间与资质材料，确认无误后在右侧给出审核结论。'
})

const quickNotes = computed(() => {
  if (decision.value === 'APPROVED') {
    return locationChange.value
      ? ['新址定位与申报地址核对一致，同意变更。', '已核对坐标及周边位置，准予改址通过。']
      : ['资料齐备，定位与资质核对无误，准予通过。', '机构信息与营业时间完整清晰，同意入驻。']
  }
  if (decision.value === 'REJECTED') {
    return locationChange.value
      ? ['新址坐标与申报地址存在偏差，请重新选点确认。', '请核对门牌号及入口位置后再提交改址申请。']
      : ['请更新并完善机构介绍与照护说明。', '请补充清晰完整的营业执照或寄养资质文件。', '申报地址与定位点位不一致，请重新确认机构位置。']
  }
  return []
})

const rows = computed(() => snapshot.value ? [
  { label: '联系人', value: snapshot.value.contactName, icon: User },
  { label: '联系电话', value: snapshot.value.contactPhone, icon: Phone, tabular: true },
  { label: '服务时区', value: snapshot.value.timeZone, icon: CalendarClock },
] : [])

watch(id, () => {
  decision.value = ''
  note.value = ''
  confirmOpen.value = false
  saveError.value = null
  notice.value = ''
  snapshotOpen.value = true
  docsOpen.value = true
})

function recoverReadError(err) {
  if (err.status === 403) return router.replace({ name: 'forbidden' })
  if (err.status === 404) return router.replace({ name: 'resource-not-found' })
  reload()
}

function chooseQuickNote(text) {
  if (!note.value) note.value = text
  else if (!note.value.includes(text)) note.value = note.value.trimEnd() + '\n' + text
}

function requestSubmit() {
  saveError.value = null
  notice.value = ''
  if (!decision.value) {
    saveError.value = new ApiError('DECISION_REQUIRED', '请选择审核决定。')
    return
  }
  if (!note.value) {
    saveError.value = new ApiError('NOTE_REQUIRED', '请填写审核意见。')
    return
  }
  confirmOpen.value = true
}

async function confirmSubmit() {
  await run(async (signal) => {
    if (!note.value) throw new ApiError('NOTE_REQUIRED', '请填写审核意见。')
    try {
      await decideReview(id.value, { decision: decision.value, note: note.value }, signal)
    } catch (cause) {
      if (cause.status === 409 && cause.code !== 'LOCATION_CHANGE_HAS_OPEN_ORDERS') reload()
      throw cause
    }
    reload()
  }, '审核结果已保存。')
  await confirmDialog.value?.close()
}
</script>

<template>
  <div class="detail-topbar" data-page-enter="shell">
    <RouterLink class="back-link" :to="{ name: 'admin-institution-reviews', query: route.query }">
      <ArrowLeft :size="16" aria-hidden="true" />
      <span>返回机构审核</span>
    </RouterLink>
    <button type="button" class="button button-quiet topbar-refresh" :disabled="pending || saving" @click="reload">
      <RefreshCw :size="15" :class="{ 'is-spinning': pending }" aria-hidden="true" />
      <span>{{ pending ? '刷新中…' : '刷新详情' }}</span>
    </button>
  </div>

  <span hidden :data-page-enter-state="pending && !data ? 'pending' : error && !data ? 'settled' : 'ready'" />

  <section v-if="pending && !data" class="detail-skeletons" role="status" aria-busy="true" aria-label="正在读取审核详情">
    <p class="visually-hidden">正在读取…</p>
    <div class="skeleton-hero" aria-hidden="true">
      <div class="skeleton-line short"></div>
      <div class="skeleton-line title"></div>
      <div class="skeleton-line wide"></div>
    </div>
    <div class="skeleton-grid" aria-hidden="true">
      <div class="skeleton-panel"></div>
      <div class="skeleton-panel side"></div>
    </div>
  </section>

  <section v-else-if="error && !data" class="detail-error-card" role="alert">
    <span class="detail-error-icon" aria-hidden="true"><ShieldAlert :size="24" /></span>
    <div>
      <h1>{{ error.status === 404 ? '资源不存在或无法访问' : error.status === 403 ? '没有访问权限' : '读取失败' }}</h1>
      <p>{{ error.message }}</p>
      <p v-if="error.requestId" class="error-ref">请求编号 {{ error.requestId }}</p>
    </div>
    <button type="button" class="button button-quiet" @click="recoverReadError(error)">
      {{ [403, 404].includes(error.status) ? '查看详情' : '重试' }}
    </button>
  </section>

  <template v-else-if="data">
    <header class="review-hero" :data-status="data.status" data-page-enter="shell">
      <div class="hero-main">
        <div class="hero-badges">
          <span class="hero-status-pill" :data-status="data.status">
            <component :is="statusMeta.icon" :size="14" aria-hidden="true" />
            <span>{{ statusMeta.label }}</span>
          </span>
          <span class="hero-type-pill" :data-type="data.reviewType">
            <MapPin v-if="locationChange" :size="13" aria-hidden="true" />
            <Building2 v-else :size="13" aria-hidden="true" />
            <span>{{ reviewTypeLabel(data.reviewType) }}申请</span>
          </span>
          <span class="hero-seq">第 {{ data.submissionNo }} 次送审</span>
        </div>

        <h1>{{ snapshot?.name || '审核详情' }}</h1>

        <dl class="hero-times">
          <div>
            <dt>送审时间</dt>
            <dd class="tabular">{{ formatTime(data.submittedAt, snapshot?.timeZone) }}</dd>
          </div>
          <div v-if="data.reviewedAt">
            <dt>审核时间</dt>
            <dd class="tabular">{{ formatTime(data.reviewedAt, snapshot?.timeZone) }}</dd>
          </div>
        </dl>
      </div>

      <p class="hero-guidance" :data-status="data.status">
        <Sparkles :size="16" aria-hidden="true" />
        <span>{{ guidanceMessage }}</span>
      </p>
    </header>

    <div class="review-workbench">
      <div class="review-evidence">
        <ReviewLocations :key="data.id" :current="snapshot" :previous="data.previousLocation" :change="locationChange" />

        <section v-if="!locationChange" class="review-card" data-page-enter="body">
          <button type="button" class="card-collapse-trigger" :aria-expanded="snapshotOpen" @click="snapshotOpen = !snapshotOpen">
            <span class="section-icon" aria-hidden="true"><Building2 :size="17" /></span>
            <span class="collapse-title">
              <h2>送审快照</h2>
              <small>机构介绍、联系人与每周营业安排</small>
            </span>
            <ChevronDown class="collapse-chevron" :class="{ 'is-open': snapshotOpen }" :size="18" aria-hidden="true" />
          </button>

          <div class="collapse-region" :class="{ 'is-open': snapshotOpen }">
            <div class="collapse-inner">
              <div class="snapshot-body">
                <div class="snapshot-intro">
                  <span>机构介绍</span>
                  <p class="preserve-lines">{{ snapshot.description || '未填写机构介绍' }}</p>
                </div>

                <dl class="snapshot-contacts">
                  <div v-for="row in rows" :key="row.label" class="contact-tile">
                    <dt>
                      <component :is="row.icon" :size="14" aria-hidden="true" />
                      <span>{{ row.label }}</span>
                    </dt>
                    <dd :class="{ tabular: row.tabular }">{{ row.value || '未填写' }}</dd>
                  </div>
                </dl>

                <div class="snapshot-hours">
                  <h3>营业时间</h3>
                  <dl class="hours-grid">
                    <div v-for="([key, label]) in days" :key="key" class="hours-cell"
                      :class="{ 'is-closed': !snapshot.openingHours?.[key] || snapshot.openingHours[key] === 'CLOSED' }">
                      <dt>{{ label }}</dt>
                      <dd class="tabular">{{ !snapshot.openingHours?.[key] || snapshot.openingHours[key] === 'CLOSED' ? '休息' : snapshot.openingHours[key] }}</dd>
                    </div>
                  </dl>
                </div>
              </div>
            </div>
          </div>
        </section>

        <section v-if="!locationChange" class="review-card" data-page-enter="body">
          <button type="button" class="card-collapse-trigger" :aria-expanded="docsOpen" @click="docsOpen = !docsOpen">
            <span class="section-icon" aria-hidden="true"><FileCheck2 :size="17" /></span>
            <span class="collapse-title">
              <h2>资质材料</h2>
              <small>共 {{ data.documents?.length || 0 }} 份平台核验文件</small>
            </span>
            <ChevronDown class="collapse-chevron" :class="{ 'is-open': docsOpen }" :size="18" aria-hidden="true" />
          </button>

          <div class="collapse-region" :class="{ 'is-open': docsOpen }">
            <div class="collapse-inner">
              <p v-if="!data.documents?.length" class="docs-empty">本次送审未附带资质材料。</p>
              <div v-else class="docs-grid">
                <article v-for="doc in data.documents" :key="doc.fileId" class="doc-card">
                  <header class="doc-card-head">
                    <span class="doc-type-chip">{{ documentLabels[doc.documentType] || doc.documentType }}</span>
                  </header>
                  <PrivateMedia :id="doc.fileId" :label="documentLabels[doc.documentType] || doc.documentType" expandable />
                </article>
              </div>
            </div>
          </div>
        </section>
      </div>

      <aside class="review-decision-rail" data-page-enter="body" aria-label="审核操作区">
        <Transition name="feedback">
          <div v-if="saveError" class="feedback-banner" data-tone="error" role="alert">
            <CircleAlert :size="18" aria-hidden="true" />
            <div>
              <strong>操作未完成</strong>
              <p>{{ saveError.message }}</p>
              <p v-if="saveError.requestId" class="feedback-ref">请求编号 {{ saveError.requestId }}</p>
            </div>
          </div>
          <div v-else-if="notice" class="feedback-banner" data-tone="ok" role="status">
            <CheckCircle2 :size="18" aria-hidden="true" />
            <div>
              <strong>{{ notice }}</strong>
              <p>已同步更新审核状态并写入审核记录。</p>
            </div>
            <RouterLink class="feedback-link" :to="{ name: 'admin-institution-reviews', query: route.query }">返回列表</RouterLink>
          </div>
        </Transition>

        <section class="review-card decision-card" aria-labelledby="decision-heading">
          <header class="decision-head">
            <h2 id="decision-heading">审核意见</h2>
            <span class="hero-status-pill" :data-status="data.status">
              <component :is="statusMeta.icon" :size="13" aria-hidden="true" />
              <span>{{ statusMeta.label }}</span>
            </span>
          </header>

          <form v-if="data.status === 'PENDING'" class="decision-form" @submit.prevent="requestSubmit">
            <fieldset class="form-reset" :disabled="saving">
              <div class="decision-quick-cards" role="group" aria-label="快捷结论选择">
                <button type="button" class="decision-choice" :class="{ 'is-selected': decision === 'APPROVED' }"
                  data-decision="APPROVED" :aria-pressed="decision === 'APPROVED'" @click="decision = 'APPROVED'">
                  <BadgeCheck :size="18" aria-hidden="true" />
                  <span>
                    <strong>通过</strong>
                    <small>{{ locationChange ? '生效新地址' : '批准入驻' }}</small>
                  </span>
                </button>
                <button type="button" class="decision-choice" :class="{ 'is-selected': decision === 'REJECTED' }"
                  data-decision="REJECTED" :aria-pressed="decision === 'REJECTED'" @click="decision = 'REJECTED'">
                  <CircleAlert :size="18" aria-hidden="true" />
                  <span>
                    <strong>驳回</strong>
                    <small>退回补充资料</small>
                  </span>
                </button>
              </div>

              <label class="form-field decision-select-field">
                <span>审核决定</span>
                <select v-model="decision" required>
                  <option disabled value="">请选择</option>
                  <option value="APPROVED">通过</option>
                  <option value="REJECTED">驳回</option>
                </select>
              </label>

              <div v-if="quickNotes.length" class="quick-notes">
                <span class="quick-notes-label">常用意见模板</span>
                <div class="quick-notes-chips">
                  <button v-for="preset in quickNotes" :key="preset" type="button" class="quick-note-chip"
                    @click="chooseQuickNote(preset)">
                    {{ preset }}
                  </button>
                </div>
              </div>

              <div class="form-field">
                <div class="note-label-row">
                  <label for="review-note-input">审核说明</label>
                  <span class="note-counter tabular" aria-hidden="true">{{ note.length }} / 1000</span>
                </div>
                <textarea id="review-note-input" v-model.trim="note" required maxlength="1000" rows="4"
                  placeholder="请写明核验情况、通过结论或需要机构补充修改的具体事项…" />
              </div>

              <button class="button button-primary decision-submit" type="submit">
                {{ saving ? '正在保存…' : '保存审核结果' }}
              </button>
            </fieldset>
          </form>

          <div v-else class="reviewed-summary">
            <div class="reviewed-note-box" :data-status="data.status">
              <span>归档意见</span>
              <p class="preserve-lines">{{ data.reviewNote || '未记录说明' }}</p>
            </div>
            <p v-if="data.reviewedAt" class="reviewed-time">
              处理时间：<time class="tabular" :datetime="data.reviewedAt">{{ formatTime(data.reviewedAt, snapshot?.timeZone) }}</time>
            </p>
            <RouterLink class="button button-quiet back-list-btn" :to="{ name: 'admin-institution-reviews', query: route.query }">
              返回机构审核列表
            </RouterLink>
          </div>
        </section>
      </aside>
    </div>

    <ReviewConfirmDialog v-if="confirmOpen" ref="confirmDialog"
      :institution-name="snapshot?.name"
      :submission-no="data.submissionNo"
      :review-type-label="reviewTypeLabel(data.reviewType)"
      :location-change="locationChange"
      :decision="decision"
      :note="note"
      :busy="saving"
      @confirm="confirmSubmit"
      @close="confirmOpen = false" />
  </template>
</template>

<style scoped>
.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
.tabular { font-variant-numeric: tabular-nums; }

.detail-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .75rem;
  flex-wrap: wrap;
  max-width: 74rem;
}
.back-link {
  display: inline-flex;
  align-items: center;
  gap: .4rem;
  padding: .42rem .8rem;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--ink);
  font-size: .9rem;
  font-weight: 600;
  text-decoration: none;
  transition: border-color .16s ease, background-color .16s ease, color .16s ease;
}
.back-link:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}
.topbar-refresh {
  gap: .4rem;
  min-height: 38px;
  font-size: .88rem;
}
.is-spinning { animation: spin .9s linear infinite; }

/* —— 加载骨架 / 错误态 —— */
.detail-skeletons {
  display: grid;
  gap: 1.25rem;
  max-width: 74rem;
  margin-top: 1rem;
}
.skeleton-hero, .skeleton-panel {
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .7);
  padding: 1.35rem;
}
.skeleton-hero { display: grid; gap: .75rem; }
.skeleton-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(20rem, 1fr);
  gap: 1.25rem;
}
.skeleton-panel { height: 18rem; }
.skeleton-panel.side { height: 22rem; }
.skeleton-line {
  height: 1.1rem;
  border-radius: 8px;
  background: linear-gradient(90deg, var(--tint) 25%, #efe5d6 50%, var(--tint) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.skeleton-line.short { width: 8rem; }
.skeleton-line.title { width: min(20rem, 65%); height: 1.7rem; }
.skeleton-line.wide { width: min(34rem, 90%); }

.detail-error-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 1rem 1.2rem;
  max-width: 74rem;
  margin-top: 1.15rem;
  padding: 1.4rem;
  border-radius: 16px;
  background: var(--error-soft);
  box-shadow: inset 0 0 0 1px rgb(145 47 38 / .3);
}
.detail-error-icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: rgb(255 253 248 / .85);
  color: var(--error);
}
.detail-error-card h1 { font-size: 1.25rem; margin: 0; }
.detail-error-card p { margin-top: .25rem; font-size: .92rem; }
.error-ref { font-size: .8rem; font-variant-numeric: tabular-nums; }

/* —— 头部总览卡片 —— */
.review-hero {
  max-width: 74rem;
  margin-top: 1rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
  overflow: hidden;
}
.hero-main {
  padding: clamp(1.1rem, 2.5vw, 1.5rem);
}
.hero-badges {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: .45rem;
}
.hero-status-pill {
  display: inline-flex;
  align-items: center;
  gap: .32rem;
  padding: .2rem .65rem;
  border-radius: 999px;
  font-size: .8rem;
  font-weight: 700;
  background: var(--accent-soft);
  color: var(--accent);
}
.hero-status-pill[data-status="PENDING"] {
  background: #fbeed6;
  color: #71420d;
}
.hero-status-pill[data-status="REJECTED"] {
  background: var(--error-soft);
  color: var(--error);
}
.hero-type-pill {
  display: inline-flex;
  align-items: center;
  gap: .28rem;
  padding: .2rem .6rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--ink);
  font-size: .8rem;
  font-weight: 600;
}
.hero-type-pill[data-type="LOCATION_CHANGE"] {
  background: #eaeef4;
  color: #2c435e;
}
.hero-seq {
  padding: .18rem .55rem;
  border-radius: 999px;
  background: var(--paper);
  border: 1px solid var(--line);
  color: var(--muted);
  font-size: .78rem;
  font-weight: 600;
}

.review-hero h1 {
  margin-top: .65rem;
  font-size: clamp(1.55rem, 3vw, 2.05rem);
  overflow-wrap: anywhere;
}
.hero-times {
  display: flex;
  flex-wrap: wrap;
  gap: .45rem 1.5rem;
  margin: .65rem 0 0;
}
.hero-times > div {
  display: inline-flex;
  align-items: baseline;
  gap: .45rem;
  font-size: .88rem;
}
.hero-times dt { color: var(--muted); }
.hero-times dd { margin: 0; color: var(--ink); font-weight: 600; }

.hero-guidance {
  display: flex;
  align-items: start;
  gap: .55rem;
  padding: .85rem clamp(1.1rem, 2.5vw, 1.5rem);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .9rem;
  line-height: 1.5;
}
.hero-guidance[data-status="PENDING"] {
  background: #fdf4e4;
  color: #71420d;
}
.hero-guidance[data-status="REJECTED"] {
  background: var(--error-soft);
  color: var(--error);
}
.hero-guidance svg { flex: none; margin-top: .18rem; }

/* —— 双栏工作台 —— */
.review-workbench {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(20rem, 1fr);
  align-items: start;
  gap: 1.35rem;
  max-width: 74rem;
  margin-top: 1.35rem;
}
.review-evidence {
  display: grid;
  gap: 1.15rem;
  min-width: 0;
}

.review-card {
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

/* —— 折叠卡片 —— */
.card-collapse-trigger {
  display: flex;
  align-items: center;
  gap: .75rem;
  width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.section-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 2.15rem;
  height: 2.15rem;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.collapse-title {
  display: grid;
  flex: 1;
  min-width: 0;
}
.collapse-title h2 { font-size: 1.12rem; margin: 0; }
.collapse-title small { margin-top: .12rem; font-size: .85rem; color: var(--muted); }
.collapse-chevron {
  flex: none;
  color: var(--muted);
  transition: transform .26s cubic-bezier(.22, 1, .36, 1), color .15s ease;
}
.card-collapse-trigger:hover .collapse-chevron { color: var(--accent); }
.collapse-chevron.is-open { transform: rotate(180deg); }

.collapse-region {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows .28s cubic-bezier(.22, 1, .36, 1), opacity .2s ease;
}
.collapse-region.is-open {
  grid-template-rows: 1fr;
  opacity: 1;
}
.collapse-inner {
  overflow: hidden;
  min-height: 0;
}

/* —— 送审快照 —— */
.snapshot-body {
  display: grid;
  gap: 1.1rem;
  padding-top: 1rem;
  margin-top: .95rem;
  border-top: 1px solid rgb(217 207 193 / .65);
}
.snapshot-intro {
  padding: .85rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .75);
}
.snapshot-intro span {
  display: block;
  font-size: .8rem;
  font-weight: 700;
  color: var(--muted);
}
.snapshot-intro p {
  margin-top: .3rem;
  color: var(--ink);
  font-size: .94rem;
  line-height: 1.6;
}
.snapshot-contacts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr));
  gap: .7rem;
  margin: 0;
}
.contact-tile {
  padding: .75rem .9rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .7);
}
.contact-tile dt {
  display: flex;
  align-items: center;
  gap: .35rem;
  font-size: .8rem;
  color: var(--muted);
  font-weight: 600;
}
.contact-tile dd {
  margin: .25rem 0 0;
  color: var(--ink);
  font-size: .95rem;
  font-weight: 650;
  overflow-wrap: anywhere;
}

.snapshot-hours h3 {
  font-size: .95rem;
  margin: 0 0 .55rem;
}
.hours-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(8.5rem, 1fr));
  gap: .5rem;
  margin: 0;
}
.hours-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .5rem;
  padding: .5rem .7rem;
  border-radius: 10px;
  background: var(--accent-soft);
  font-size: .86rem;
}
.hours-cell dt { color: var(--accent); font-weight: 700; }
.hours-cell dd { margin: 0; color: var(--ink); font-weight: 600; }
.hours-cell.is-closed {
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .65);
}
.hours-cell.is-closed dt { color: var(--muted); font-weight: 600; }
.hours-cell.is-closed dd { color: var(--muted); font-weight: 500; }

/* —— 资质材料 —— */
.docs-empty {
  padding: 1rem;
  margin-top: .95rem;
  border-radius: 12px;
  background: var(--paper);
  font-size: .9rem;
}
.docs-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(14rem, 100%), 1fr));
  gap: .9rem;
  padding-top: 1rem;
  margin-top: .95rem;
  border-top: 1px solid rgb(217 207 193 / .65);
}
.doc-card {
  display: grid;
  gap: .6rem;
  padding: .85rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .8);
}
.doc-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.doc-type-chip {
  padding: .15rem .55rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--ink);
  font-size: .78rem;
  font-weight: 650;
}

/* —— 右侧审核意见栏 —— */
.review-decision-rail {
  position: sticky;
  top: calc(var(--workspace-toolbar, 64px) + 1.2rem);
  display: grid;
  gap: .9rem;
  min-width: 0;
}

.feedback-banner {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: start;
  gap: .65rem;
  padding: .9rem 1rem;
  border-radius: 14px;
  font-size: .9rem;
}
.feedback-banner[data-tone="ok"] {
  background: var(--accent-soft);
  color: var(--accent);
  border: 1px solid rgb(56 81 57 / .28);
}
.feedback-banner[data-tone="error"] {
  background: var(--error-soft);
  color: var(--error);
  border: 1px solid rgb(145 47 38 / .3);
}
.feedback-banner svg { flex: none; margin-top: .15rem; }
.feedback-banner strong { display: block; font-size: .94rem; }
.feedback-banner p { margin-top: .15rem; font-size: .86rem; color: inherit; }
.feedback-ref { font-size: .78rem; opacity: .85; font-variant-numeric: tabular-nums; }
.feedback-link {
  align-self: center;
  padding: .28rem .6rem;
  border-radius: 8px;
  background: var(--surface);
  color: var(--accent);
  font-size: .82rem;
  font-weight: 650;
  text-decoration: none;
  white-space: nowrap;
}
.feedback-link:hover { background: #fff; }

.feedback-enter-active { transition: opacity .22s ease, transform .24s cubic-bezier(.16, 1, .3, 1); }
.feedback-leave-active { transition: opacity .15s ease; }
.feedback-enter-from, .feedback-leave-to { opacity: 0; transform: translateY(-6px); }

.decision-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .6rem;
  padding-bottom: .85rem;
  border-bottom: 1px solid rgb(217 207 193 / .7);
}
.decision-head h2 { font-size: 1.12rem; margin: 0; }

.decision-form { margin-top: 1rem; }
.decision-form fieldset { display: grid; gap: .95rem; }

.decision-quick-cards {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: .6rem;
}
.decision-choice {
  display: flex;
  align-items: center;
  gap: .55rem;
  padding: .7rem .8rem;
  border-radius: 12px;
  border: 1.5px solid var(--line);
  background: var(--paper);
  color: var(--ink);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: border-color .18s ease, background-color .18s ease, color .18s ease, transform .14s ease;
}
.decision-choice:hover { border-color: var(--accent); }
.decision-choice[data-decision="REJECTED"]:hover { border-color: var(--error); }
.decision-choice:active { transform: scale(.98); }
.decision-choice span { display: grid; line-height: 1.3; }
.decision-choice strong { font-size: .92rem; }
.decision-choice small { font-size: .76rem; color: var(--muted); }
.decision-choice.is-selected[data-decision="APPROVED"] {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}
.decision-choice.is-selected[data-decision="REJECTED"] {
  border-color: var(--error);
  background: var(--error-soft);
  color: var(--error);
}
.decision-choice.is-selected small { color: inherit; opacity: .88; }

.decision-select-field span {
  font-size: .86rem;
  color: var(--muted);
}
.quick-notes {
  display: grid;
  gap: .4rem;
}
.quick-notes-label {
  font-size: .82rem;
  font-weight: 650;
  color: var(--muted);
}
.quick-notes-chips {
  display: flex;
  flex-wrap: wrap;
  gap: .38rem;
}
.quick-note-chip {
  padding: .28rem .6rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--paper);
  color: var(--ink);
  font: inherit;
  font-size: .8rem;
  text-align: left;
  cursor: pointer;
  transition: border-color .15s ease, background-color .15s ease, color .15s ease;
}
.quick-note-chip:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

.note-label-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: .5rem;
}
.note-label-row label { font-weight: inherit; }
.note-counter {
  font-size: .78rem;
  font-weight: 400;
  color: var(--muted);
}
.decision-submit {
  width: 100%;
  margin-top: .2rem;
  transition: background-color .16s ease, transform .12s ease;
}
.decision-submit:active:not(:disabled) { transform: scale(.985); }

.reviewed-summary {
  display: grid;
  gap: .85rem;
  margin-top: 1rem;
}
.reviewed-note-box {
  padding: .9rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  box-shadow: inset 3px 0 0 var(--accent);
}
.reviewed-note-box[data-status="REJECTED"] {
  background: var(--error-soft);
  box-shadow: inset 3px 0 0 var(--error);
}
.reviewed-note-box span {
  display: block;
  font-size: .78rem;
  font-weight: 700;
  color: var(--muted);
}
.reviewed-note-box p {
  margin-top: .25rem;
  color: var(--ink);
  font-size: .94rem;
  line-height: 1.6;
}
.reviewed-time {
  font-size: .86rem;
  color: var(--muted);
}
.back-list-btn {
  width: 100%;
}

@keyframes spin { to { rotate: 360deg; } }
@keyframes shimmer {
  0% { background-position: 100% 0; }
  100% { background-position: -100% 0; }
}

@media (max-width: 1020px) {
  .review-workbench { grid-template-columns: minmax(0, 1fr); }
  .review-decision-rail { position: static; }
  .skeleton-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 640px) {
  .decision-quick-cards { grid-template-columns: minmax(0, 1fr); }
  .detail-error-card { grid-template-columns: minmax(0, 1fr); }
}
@media (prefers-reduced-motion: reduce) {
  .is-spinning, .skeleton-line { animation: none; }
  .collapse-chevron, .collapse-region, .feedback-enter-active, .feedback-leave-active,
  .decision-choice, .decision-submit { transition: none; }
}
</style>
