<script setup>
import RecoveryCodeSettings from '@/features/auth/RecoveryCodeSettings.vue'
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { BadgeCheck, Check, CircleAlert, ClipboardList, FileText, Hourglass, Image as ImageIcon, RefreshCw, Upload, X } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { pageNumber, formatTime } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import { uploadMedia } from '@/shared/media/upload'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { useInstitutionProfile } from './profile.store'
import { getReviews, submitReview } from './api'
import { reviewLabels, reviewTypeLabel, documentLabels, days } from './fields'
import { locationKey, profileForm, profilePayload } from './profile-form'
import LocationFields from './LocationFields.vue'
import HoursFields from './HoursFields.vue'

const route = useRoute()
const router = useRouter()
const institution = useInstitutionProfile()
const form = ref(profileForm(institution.profile))
const files = ref([])
const dragging = ref(false)
let fileSeq = 0
const page = computed(() => pageNumber(route.query.page))
const target = computed(() => typeof route.query.reviewId === 'string' && /^[1-9]\d*$/.test(route.query.reviewId) ? route.query.reviewId : '')
const toPage = (page) => ({ name: route.name, query: page > 1 ? { page } : {} })
const filter = computed(() => [page.value, target.value])
const { data: history, pending, error, reload } = useRead(filter, async ([page, id], signal) => {
  for (let cursor = page; cursor <= 100000; cursor++) {
    const result = await getReviews(cursor, signal)
    if (!id || result.items.some((item) => item.id === id)) return result
    if (!result.items.length || cursor * result.pageSize >= result.total) break
  }
  throw new ApiError('NOT_FOUND', '该送审批次不存在或无法访问。', { status: 404 })
})
const { pending: submitting, error: submitError, notice, run } = useWrite()
const status = computed(() => institution.profile?.status)
const editable = computed(() => status.value !== 'PENDING' && status.value !== 'APPROVED')
const latestReview = computed(() => page.value === 1 ? history.value?.items[0] : null)

watch(history, async (result) => {
  if (!result || !target.value) return
  await nextTick()
  const heading = document.getElementById('institution-review-' + target.value)
  heading?.scrollIntoView({ block: 'center' })
  heading?.focus({ preventScroll: true })
})
watch(() => institution.profile, (profile) => {
  if (profile) form.value = profileForm(profile)
})

const banner = computed(() => ({
  PENDING: { tone: 'pending', icon: Hourglass, title: '资料审核中', message: '入驻资料已提交，审核期间资料暂不能修改。审核完成后点击「刷新审核状态」查看结果。' },
  REJECTED: { tone: 'rejected', icon: CircleAlert, title: '审核未通过，请补充资料', message: '对照审核意见修改下方资料，补传材料后重新提交。' },
  APPROVED: { tone: 'approved', icon: BadgeCheck, title: '审核已通过', message: '机构已开放接单，可以前往工作台发布寄养套餐。' },
}[status.value] || { tone: 'draft', icon: ClipboardList, title: '开始入驻申请', message: '填写下面四部分资料并上传资质文件。平台审核通过后，即可发布寄养套餐、接收预约。' }))

const steps = computed(() => {
  const state = status.value
  return [
    { title: '填写入驻资料', note: state === 'REJECTED' ? '待修改' : state ? '已提交' : '进行中', state: state === 'PENDING' || state === 'APPROVED' ? 'done' : 'current' },
    { title: '平台审核', note: { PENDING: '审核中', REJECTED: '未通过', APPROVED: '已通过' }[state] || '提交后开始', state: state === 'APPROVED' ? 'done' : state === 'PENDING' ? 'current' : state === 'REJECTED' ? 'rejected' : 'upcoming' },
    { title: '开放接单', note: state === 'APPROVED' ? '已开放' : '审核通过后开放', state: state === 'APPROVED' ? 'done' : 'upcoming' },
  ]
})

const basicDone = computed(() => ['name', 'contactName', 'contactPhone', 'timeZone', 'description'].every((key) => Boolean(form.value[key])))
const locationDone = computed(() => Boolean(form.value.locationConfirmation) && form.value.locationConfirmation === locationKey(form.value))
const openDays = computed(() => days.filter(([day]) => form.value.hours[day].open))
const hoursDone = computed(() => openDays.value.length > 0 && openDays.value.every(([day]) => form.value.hours[day].from < form.value.hours[day].to))
const sections = computed(() => [
  { id: 'onboard-basic', title: '基本信息', hint: basicDone.value ? '名称、联系人与介绍已填写' : '名称、联系方式与机构介绍', done: basicDone.value },
  { id: 'onboard-location', title: '机构位置', hint: locationDone.value ? '位置已确认' : '选点或手填后确认', done: locationDone.value },
  { id: 'onboard-hours', title: '营业时间', hint: openDays.value.length ? '每周营业 ' + openDays.value.length + ' 天' : '至少设置一天营业', done: hoursDone.value },
  { id: 'onboard-documents', title: '资质材料', hint: files.value.length ? '已添加 ' + files.value.length + ' 份文件' : '营业执照与寄养资质', done: files.value.length > 0 },
])
const doneCount = computed(() => sections.value.filter((section) => section.done).length)
const presentTypes = computed(() => new Set(files.value.map((entry) => entry.type)))

function jump(id) {
  const section = document.getElementById(id)
  if (!section) return
  section.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start' })
  section.querySelector('h2')?.focus({ preventScroll: true })
}

function showReview(id) {
  const heading = document.getElementById('institution-review-' + id)
  heading?.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'center' })
  heading?.focus({ preventScroll: true })
}

function guessType() {
  if (!presentTypes.value.has('BUSINESS_LICENSE')) return 'BUSINESS_LICENSE'
  if (!presentTypes.value.has('QUALIFICATION')) return 'QUALIFICATION'
  return 'OTHER'
}

function selectFiles(event) {
  dragging.value = false
  const chosen = Array.from(event.target.files)
  const free = Math.max(0, 100 - files.value.length)
  for (const file of chosen.slice(0, free)) files.value.push({ key: ++fileSeq, file, type: guessType(), id: null })
  event.target.value = ''
}

function fileSize(bytes) {
  return bytes >= 1048576 ? (bytes / 1048576).toFixed(1) + ' MB' : Math.max(1, Math.round(bytes / 1024)) + ' KB'
}

function submit() {
  return run(async (signal) => {
    if (!files.value.length) throw new ApiError('DOCUMENT_REQUIRED', '请先添加资质文件。')
    const profile = profilePayload(form.value)
    for (const document of files.value) {
      document.id ||= (await uploadMedia(document.file, 'INSTITUTION_DOCUMENT', signal)).id
    }
    await submitReview({ profile, documents: files.value.map(({ id, type }) => ({ fileId: id, documentType: type })) }, signal)
    files.value = []
    await refresh()
  }, '材料已提交。')
}

async function refresh() {
  institution.reset()
  await institution.load()
  if (institution.profile?.status === 'APPROVED' && route.name === 'institution-onboarding') {
    await router.replace({ name: 'institution-dashboard' })
  } else if (page.value !== 1) {
    await router.replace(toPage(1))
  } else {
    reload()
  }
}
</script>

<template>
  <header class="page-heading onboard-heading" data-page-enter="shell">
    <div>
      <h1>{{ route.meta.title }}</h1>
      <p>{{ institution.profile?.name || '完成一次入驻申请，就能在爪爪邻居上接收寄养预约。' }}</p>
    </div>
    <button class="button button-quiet onboard-refresh" type="button" :disabled="submitting" @click="run(refresh)">
      <RefreshCw :size="16" aria-hidden="true" :class="{ 'is-spinning': submitting }" />刷新审核状态
    </button>
  </header>

  <section class="onboard-overview" :data-tone="banner.tone" data-page-enter="shell" aria-label="入驻进度">
    <ol class="onboard-steps plain-list">
      <li v-for="(step, index) in steps" :key="step.title" :data-state="step.state" :aria-current="step.state === 'current' ? 'step' : null">
        <span class="step-mark" aria-hidden="true">
          <Check v-if="step.state === 'done'" :size="15" :stroke-width="2.6" />
          <X v-else-if="step.state === 'rejected'" :size="15" :stroke-width="2.6" />
          <template v-else>{{ index + 1 }}</template>
        </span>
        <span class="step-text"><strong>{{ step.title }}</strong><small>{{ step.note }}</small></span>
      </li>
    </ol>
    <div class="onboard-banner" role="status">
      <component :is="banner.icon" class="banner-icon" :size="22" aria-hidden="true" />
      <div>
        <h2>{{ banner.title }}</h2>
        <p>{{ banner.message }}</p>
      </div>
      <button v-if="status === 'REJECTED' && latestReview" class="button button-quiet banner-action" type="button" @click="showReview(latestReview.id)">查看审核意见</button>
    </div>
  </section>
  <WriteState :error="submitError" :notice="notice" />

  <div v-if="editable" class="onboard-layout" data-page-enter="shell">
    <form class="onboard-form" :aria-busy="submitting" @submit.prevent="submit">
      <fieldset :disabled="submitting" class="form-reset onboard-cards">
        <legend class="visually-hidden">提交机构资料</legend>

        <section :id="sections[0].id" class="onboard-card" :class="{ 'is-done': sections[0].done }" aria-labelledby="onboard-basic-title">
          <header class="card-head">
            <span class="card-index" aria-hidden="true">01</span>
            <div><h2 id="onboard-basic-title" tabindex="-1">基本信息</h2><p>展示给宠物主人的机构名称与介绍，以及平台联系你的方式。</p></div>
          </header>
          <div class="field-grid">
            <label class="form-field field-wide">机构名称<input v-model.trim="form.name" required maxlength="120" placeholder="例如：爪爪邻居 · 静安店" /></label>
            <label class="form-field">联系人<input v-model.trim="form.contactName" required maxlength="80" /></label>
            <label class="form-field">联系电话<input v-model.trim="form.contactPhone" required type="tel" maxlength="32" /></label>
            <div class="form-field field-wide">
              <span class="label-row"><label for="onboard-description">机构介绍</label><span class="char-count" aria-hidden="true">{{ form.description.length }} / 4000</span></span>
              <textarea id="onboard-description" v-model.trim="form.description" required maxlength="4000" rows="4" placeholder="环境、照护方式、可接待的宠物类型……" />
            </div>
          </div>
        </section>

        <section :id="sections[1].id" class="onboard-card" :class="{ 'is-done': sections[1].done }" aria-labelledby="onboard-location-title">
          <header class="card-head">
            <span class="card-index" aria-hidden="true">02</span>
            <div><h2 id="onboard-location-title" tabindex="-1">机构位置</h2><p>宠物主人按这个位置搜索和导航到店。</p></div>
          </header>
          <LocationFields v-model="form" plain />
        </section>

        <section :id="sections[2].id" class="onboard-card" :class="{ 'is-done': sections[2].done }" aria-labelledby="onboard-hours-title">
          <header class="card-head">
            <span class="card-index" aria-hidden="true">03</span>
            <div><h2 id="onboard-hours-title" tabindex="-1">营业时间</h2><p>只能在营业时间内预约入住和接回。</p></div>
          </header>
          <HoursFields v-model="form.hours">
            <label class="hours-zone">时区<input v-model.trim="form.timeZone" required maxlength="64" placeholder="Asia/Shanghai" /></label>
          </HoursFields>
        </section>

        <section :id="sections[3].id" class="onboard-card" :class="{ 'is-done': sections[3].done }" aria-labelledby="onboard-documents-title">
          <header class="card-head">
            <span class="card-index" aria-hidden="true">04</span>
            <div><h2 id="onboard-documents-title" tabindex="-1">资质材料</h2><p>仅平台审核人员可见。</p></div>
          </header>
          <ul class="doc-expect plain-list" aria-label="建议上传">
            <li v-for="type in ['BUSINESS_LICENSE', 'QUALIFICATION']" :key="type" :class="{ 'is-met': presentTypes.has(type) }">
              <span class="doc-expect-mark" aria-hidden="true"><Check :size="12" :stroke-width="3" /></span>{{ documentLabels[type] }}
              <span class="visually-hidden">{{ presentTypes.has(type) ? '已添加' : '未添加' }}</span>
            </li>
          </ul>
          <div class="doc-drop" :class="{ 'is-over': dragging }">
            <input type="file" accept="image/jpeg,image/png,image/webp,application/pdf" multiple aria-label="选择资质文件"
              aria-describedby="doc-drop-hint" @change="selectFiles" @dragenter="dragging = true" @dragleave="dragging = false" @drop="dragging = false" />
            <span class="doc-drop-icon" aria-hidden="true"><Upload :size="20" /></span>
            <strong>{{ dragging ? '松开即可添加' : '拖入文件，或点击选择' }}</strong>
            <span id="doc-drop-hint">支持 JPG、PNG、WebP 与 PDF，可一次选择多份</span>
          </div>
          <TransitionGroup v-if="files.length" name="doc" tag="ul" class="doc-list plain-list">
            <li v-for="(entry, index) in files" :key="entry.key" class="doc-item">
              <span class="doc-icon" aria-hidden="true">
                <FileText v-if="entry.file.type === 'application/pdf'" :size="18" /><ImageIcon v-else :size="18" />
              </span>
              <span class="doc-meta"><span class="doc-name">{{ entry.file.name }}</span><small>{{ fileSize(entry.file.size) }}</small></span>
              <select v-model="entry.type" class="doc-type" :aria-label="entry.file.name + ' 的材料类型'">
                <option v-for="(label, value) in documentLabels" :key="value" :value="value">{{ label }}</option>
              </select>
              <button class="doc-remove" type="button" :aria-label="'移除 ' + entry.file.name" @click="files.splice(index, 1)"><X :size="16" aria-hidden="true" /></button>
            </li>
          </TransitionGroup>
        </section>

        <div class="onboard-submit">
          <p>
            <strong>{{ doneCount === sections.length ? '资料已齐，可以提交审核' : '还有 ' + (sections.length - doneCount) + ' 项未完成' }}</strong>
            <span>提交后进入审核，审核期间资料不可修改。</span>
          </p>
          <button class="button button-primary onboard-submit-button" type="submit">{{ submitting ? '正在提交…' : '提交审核' }}</button>
        </div>
      </fieldset>
    </form>

    <aside class="onboard-checklist" aria-labelledby="onboard-checklist-title">
      <div class="checklist-head">
        <h2 id="onboard-checklist-title">申请清单</h2>
        <span class="checklist-count">{{ doneCount }}<small> / {{ sections.length }}</small></span>
      </div>
      <div class="checklist-bar" role="progressbar" aria-label="资料完成度" :aria-valuenow="doneCount" aria-valuemin="0" :aria-valuemax="sections.length">
        <span :style="{ transform: 'scaleX(' + doneCount / sections.length + ')' }"></span>
      </div>
      <ol class="checklist plain-list">
        <li v-for="section in sections" :key="section.id" :class="{ 'is-done': section.done }">
          <button type="button" @click="jump(section.id)">
            <span class="checklist-mark" aria-hidden="true"><Check :size="13" :stroke-width="3" /></span>
            <span class="checklist-text"><strong>{{ section.title }}</strong><small>{{ section.hint }}</small></span>
            <span class="visually-hidden">{{ section.done ? '已完成' : '未完成' }}</span>
          </button>
        </li>
      </ol>
    </aside>
  </div>

  <section v-if="institution.profile" class="onboard-history" aria-labelledby="onboard-history-title">
    <h2 id="onboard-history-title">送审记录</h2>
    <ReadState page-entrance :pending="pending" :error="error" private-resource @retry="reload">
      <p v-if="!history?.items.length" class="history-empty">还没有送审记录。提交后，每次审核结果和意见都会记在这里。</p>
      <ol v-else class="history-list plain-list">
        <li v-for="review in history.items" :key="review.id" class="history-item" :data-status="review.status" data-page-enter="row">
          <div class="history-top">
            <h3 :id="'institution-review-' + review.id" tabindex="-1">第 {{ review.submissionNo }} 次送审 · {{ reviewTypeLabel(review.reviewType) }} · {{ reviewLabels[review.status] }}</h3>
            <time :datetime="review.submittedAt">{{ formatTime(review.submittedAt, institution.profile?.timeZone) }}</time>
          </div>
          <p v-if="review.reviewType === 'LOCATION_CHANGE'" class="history-move">{{ review.previousLocation?.address }} → {{ review.profileSnapshot.address }}</p>
          <div v-if="review.reviewNote" class="history-note">
            <span>审核意见</span>
            <p class="preserve-lines">{{ review.reviewNote }}</p>
          </div>
          <div v-if="review.documents?.length" class="history-docs">
            <PrivateMedia v-for="doc in review.documents" :key="doc.fileId" :id="doc.fileId" :label="documentLabels[doc.documentType] || '资质文件'" />
          </div>
        </li>
      </ol>
      <PageLinks v-if="history" :result="history" :to-page="toPage" />
    </ReadState>
  </section>
  <RecoveryCodeSettings />
</template>

<style scoped>
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.onboard-heading > div > p { max-width: 36rem; }
.onboard-refresh { gap: .45rem; }
.is-spinning { animation: onboard-spin .9s linear infinite; }

/* —— 进度概览 —— */
.onboard-overview {
  --tone: var(--accent); --tone-soft: var(--accent-soft);
  margin-top: 1.6rem; max-width: 72rem; border-radius: 16px; background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .75);
  overflow: hidden;
}
.onboard-overview[data-tone="pending"] { --tone: #8a5a14; --tone-soft: #fbeed6; }
.onboard-overview[data-tone="rejected"] { --tone: var(--error); --tone-soft: var(--error-soft); }
.onboard-steps { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); margin: 0; padding: 1.15rem 1.4rem; gap: .75rem; }
.onboard-steps li { position: relative; display: flex; align-items: center; gap: .7rem; min-width: 0; }
.onboard-steps li:not(:last-child)::after {
  content: ''; flex: 1; min-width: 1rem; height: 2px; margin-inline: .25rem .5rem; border-radius: 2px; background: var(--line);
}
.onboard-steps li[data-state="done"]:not(:last-child)::after { background: var(--accent); }
.step-mark {
  display: grid; place-items: center; flex: none; width: 30px; height: 30px; border-radius: 50%;
  font-size: .85rem; font-weight: 700; font-variant-numeric: tabular-nums;
  color: var(--muted); background: var(--tint);
  transition: background-color .3s ease, color .3s ease;
}
[data-state="current"] .step-mark { color: #fff; background: var(--tone); box-shadow: 0 0 0 4px var(--tone-soft); }
[data-state="done"] .step-mark { color: var(--accent); background: var(--accent-soft); }
[data-state="rejected"] .step-mark { color: #fff; background: var(--error); box-shadow: 0 0 0 4px var(--error-soft); }
.step-text { display: grid; min-width: 0; line-height: 1.35; }
.step-text strong { font-size: .95rem; white-space: nowrap; }
.step-text small { color: var(--muted); font-size: .8rem; }
[data-state="upcoming"] .step-text strong { color: var(--muted); font-weight: 600; }
[data-state="rejected"] .step-text small { color: var(--error); font-weight: 650; }
.onboard-banner {
  display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: .3rem 1rem;
  padding: 1rem 1.4rem 1.1rem; background: var(--tone-soft);
}
.banner-icon { color: var(--tone); align-self: start; margin-top: .1rem; }
.onboard-banner h2 { font-size: 1.05rem; color: var(--ink); }
.onboard-banner p { margin-top: .15rem; font-size: .92rem; }
.banner-action { background: var(--surface); }

/* —— 表单 + 清单 —— */
.onboard-layout {
  display: grid; grid-template-columns: minmax(0, 1fr) 17rem; align-items: start; gap: 1.75rem;
  max-width: 72rem; margin-top: 1.75rem;
}
.onboard-cards { display: grid; gap: 1.1rem; }
.onboard-card {
  scroll-margin-top: calc(var(--workspace-toolbar, 64px) + 1.25rem); padding: clamp(1.1rem, 2.4vw, 1.6rem); border-radius: 16px;
  background: var(--surface); box-shadow: inset 0 0 0 1px rgb(217 207 193 / .75);
  transition: box-shadow .25s ease;
}
.onboard-card:focus-within { box-shadow: inset 0 0 0 1px rgb(56 81 57 / .45), 0 6px 22px -14px rgb(49 38 21 / .35); }
.card-head { display: flex; align-items: start; gap: .85rem; margin-bottom: 1.15rem; }
.card-head h2 { font-size: 1.15rem; }
.card-head p { margin-top: .15rem; font-size: .88rem; }
.card-index {
  display: grid; place-items: center; flex: none; width: 2.1rem; height: 2.1rem; border-radius: 10px;
  background: var(--tint); color: var(--muted); font-size: .82rem; font-weight: 700; font-variant-numeric: tabular-nums;
  transition: background-color .3s ease, color .3s ease;
}
.is-done .card-index { background: var(--accent-soft); color: var(--accent); }
.onboard-card .field-grid { max-width: none; }
.label-row { display: flex; justify-content: space-between; gap: .5rem; }
.label-row label { font-weight: inherit; }
.char-count { color: var(--muted); font-size: .8rem; font-weight: 400; font-variant-numeric: tabular-nums; }
.onboard-card textarea { min-height: 7rem; }
.hours-zone { display: flex; align-items: center; gap: .5rem; margin-inline-start: auto; color: var(--muted); font-size: .86rem; }
.hours-zone input { width: 9.5rem; min-height: 34px; padding: .25rem .6rem; font-size: .86rem; }

/* —— 资质材料 —— */
.doc-expect { display: flex; flex-wrap: wrap; gap: .5rem 1.1rem; margin: 0 0 .85rem; font-size: .88rem; color: var(--muted); }
.doc-expect li { display: flex; align-items: center; gap: .4rem; transition: color .2s ease; }
.doc-expect-mark {
  display: grid; place-items: center; width: 18px; height: 18px; border-radius: 50%;
  border: 1.5px solid #b9ae9d; color: transparent;
  transition: background-color .2s ease, border-color .2s ease, color .2s ease;
}
.doc-expect .is-met { color: var(--ink); }
.is-met .doc-expect-mark { background: var(--accent); border-color: var(--accent); color: #fff; }
.doc-drop {
  position: relative; display: grid; justify-items: center; gap: .3rem; padding: 1.6rem 1rem;
  border: 1.5px dashed #bdb2a1; border-radius: 14px; background: var(--paper); text-align: center;
  transition: border-color .18s ease, background-color .18s ease;
}
.doc-drop:hover, .doc-drop.is-over { border-color: var(--accent); background: var(--accent-soft); }
.doc-drop:has(input:focus-visible) { outline: 3px solid #526c40; outline-offset: 3px; }
.doc-drop input { position: absolute; inset: 0; z-index: 1; width: 100%; height: 100%; margin: 0; padding: 0; opacity: 0; cursor: pointer; }
.doc-drop-icon {
  display: grid; place-items: center; width: 42px; height: 42px; margin-bottom: .2rem; border-radius: 12px;
  background: var(--surface); color: var(--accent); box-shadow: 0 2px 8px -3px rgb(49 38 21 / .3);
  transition: translate .3s cubic-bezier(.22, 1, .36, 1);
}
.doc-drop:hover .doc-drop-icon, .is-over .doc-drop-icon { translate: 0 -3px; }
.doc-drop strong { font-size: .95rem; }
.doc-drop span:last-child { color: var(--muted); font-size: .84rem; }
.doc-list { position: relative; display: grid; gap: .5rem; margin: .85rem 0 0; }
.doc-item {
  display: grid; grid-template-columns: auto minmax(0, 1fr) auto auto; align-items: center; gap: .75rem;
  padding: .55rem .55rem .55rem .7rem; border-radius: 12px; background: var(--paper);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .7);
}
.doc-icon { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 9px; background: var(--tint); color: var(--accent); }
.doc-meta { display: grid; min-width: 0; line-height: 1.35; }
.doc-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: .92rem; font-weight: 600; }
.doc-meta small { color: var(--muted); font-size: .78rem; font-variant-numeric: tabular-nums; }
.doc-type { min-height: 36px; padding: .25rem 1.9rem .25rem .6rem; font-size: .86rem; }
.doc-remove {
  display: grid; place-items: center; width: 36px; height: 36px; border: 0; border-radius: 9px;
  background: transparent; color: var(--muted); cursor: pointer;
  transition: background-color .15s ease, color .15s ease;
}
.doc-remove:hover { background: var(--error-soft); color: var(--error); }
.doc-enter-active { transition: opacity .2s ease, translate .26s cubic-bezier(.22, 1, .36, 1); }
.doc-leave-active { position: absolute; inset-inline: 0; transition: opacity .14s ease-in; }
.doc-move { transition: translate .26s cubic-bezier(.22, 1, .36, 1); }
.doc-enter-from { opacity: 0; translate: 0 6px; }
.doc-leave-to { opacity: 0; }

/* —— 提交条 —— */
.onboard-submit {
  position: sticky; bottom: 0; z-index: 1;
  display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem 1.25rem;
  margin-top: .25rem; padding: .9rem 1rem .9rem 1.4rem; border-radius: 16px;
  background: rgb(255 253 248 / .92); box-shadow: inset 0 0 0 1px rgb(217 207 193 / .75), 0 -8px 24px -18px rgb(49 38 21 / .4);
}
@supports (backdrop-filter: blur(1px)) {
  .onboard-submit { background: rgb(255 253 248 / .8); backdrop-filter: blur(10px) saturate(1.2); }
}
.onboard-submit p { display: grid; line-height: 1.4; }
.onboard-submit strong { color: var(--ink); font-size: .95rem; }
.onboard-submit span { font-size: .83rem; }
.onboard-submit-button { min-width: 9rem; transition: background-color .15s ease, scale .12s ease; }
.onboard-submit-button:active { scale: .97; }

/* —— 清单 —— */
.onboard-checklist {
  position: sticky; top: calc(var(--workspace-toolbar, 64px) + 1.25rem); padding: 1.2rem 1.1rem 1rem; border-radius: 16px;
  background: var(--surface); box-shadow: inset 0 0 0 1px rgb(217 207 193 / .75);
}
.checklist-head { display: flex; align-items: baseline; justify-content: space-between; }
.checklist-head h2 { font-size: 1rem; }
.checklist-count { font-size: 1.35rem; font-weight: 700; font-variant-numeric: tabular-nums; color: var(--accent); }
.checklist-count small { font-size: .85rem; color: var(--muted); font-weight: 600; }
.checklist-bar { height: 6px; margin: .6rem 0 .8rem; border-radius: 6px; background: var(--tint); overflow: hidden; }
.checklist-bar span {
  display: block; height: 100%; border-radius: inherit; background: var(--accent); transform-origin: left;
  transition: transform .5s cubic-bezier(.22, 1, .36, 1);
}
.checklist { display: grid; gap: .15rem; margin: 0; }
.checklist button {
  display: grid; grid-template-columns: auto minmax(0, 1fr); align-items: start; gap: .65rem; width: 100%;
  padding: .55rem .5rem; border: 0; border-radius: 10px; background: transparent; color: inherit;
  font: inherit; text-align: left; cursor: pointer; transition: background-color .15s ease;
}
.checklist button:hover { background: var(--tint); }
.checklist-mark {
  display: grid; place-items: center; width: 20px; height: 20px; margin-top: .1rem; border-radius: 50%;
  border: 1.5px solid #b9ae9d; color: transparent;
  transition: background-color .22s ease, border-color .22s ease;
}
.checklist-mark svg { scale: .4; opacity: 0; transition: scale .32s cubic-bezier(.34, 1.56, .64, 1), opacity .15s ease; }
.is-done .checklist-mark { background: var(--accent); border-color: var(--accent); color: #fff; }
.is-done .checklist-mark svg { scale: 1; opacity: 1; }
.checklist-text { display: grid; min-width: 0; line-height: 1.35; }
.checklist-text strong { font-size: .92rem; }
.checklist-text small { color: var(--muted); font-size: .8rem; }

/* —— 送审记录 —— */
.onboard-history { max-width: 72rem; margin-top: 2.5rem; }
.onboard-history > h2 { font-size: 1.25rem; margin-bottom: .9rem; }
.history-empty { padding: 1.1rem 1.25rem; border-radius: 14px; background: var(--tint); font-size: .92rem; }
.history-list { margin: 0; padding-inline-start: 1.35rem; border-inline-start: 2px solid var(--line); }
.history-item { position: relative; padding: 0 0 1.4rem; }
.history-item::before {
  content: ''; position: absolute; inset-inline-start: calc(-1.35rem - 7px); top: .45rem;
  width: 12px; height: 12px; border-radius: 50%; background: var(--paper); box-shadow: inset 0 0 0 3px var(--muted);
}
.history-item[data-status="APPROVED"]::before { box-shadow: inset 0 0 0 3px var(--accent); background: var(--accent-soft); }
.history-item[data-status="REJECTED"]::before { box-shadow: inset 0 0 0 3px var(--error); background: var(--error-soft); }
.history-item[data-status="PENDING"]::before { box-shadow: inset 0 0 0 3px #b07a1e; background: #fbeed6; }
.history-top { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: .2rem 1rem; }
.history-top h3 { font-size: 1.02rem; margin: 0; scroll-margin-top: 6rem; }
.history-top time { color: var(--muted); font-size: .84rem; font-variant-numeric: tabular-nums; }
.history-move { margin-top: .35rem; font-size: .9rem; }
.history-note { margin-top: .6rem; max-width: 46rem; padding: .7rem .9rem; border-radius: 12px; background: var(--surface); box-shadow: inset 3px 0 0 var(--line); }
[data-status="REJECTED"] .history-note { background: var(--error-soft); box-shadow: inset 3px 0 0 var(--error); }
.history-note > span { font-size: .78rem; font-weight: 700; color: var(--muted); letter-spacing: .04em; }
.history-note p { margin-top: .15rem; color: var(--ink); }
.history-docs { display: flex; flex-wrap: wrap; gap: .5rem 1rem; margin-top: .6rem; }

@keyframes onboard-spin { to { rotate: 360deg; } }

@media (max-width: 1020px) {
  .onboard-layout { grid-template-columns: minmax(0, 1fr); }
  .onboard-checklist { display: none; }
}
@media (max-width: 640px) {
  .onboard-steps { grid-template-columns: minmax(0, 1fr); gap: .55rem; padding: 1rem 1.1rem; }
  .onboard-steps li:not(:last-child)::after { display: none; }
  .onboard-banner { grid-template-columns: auto minmax(0, 1fr); padding-inline: 1.1rem; }
  .banner-action { grid-column: 2; justify-self: start; margin-top: .4rem; }
  .doc-item { grid-template-columns: auto minmax(0, 1fr) auto; }
  .doc-type { grid-column: 2 / -1; grid-row: 2; justify-self: start; }
  .onboard-submit { padding: .7rem .8rem; gap: .5rem; }
  .onboard-submit p span { display: none; }
  .onboard-submit-button { width: 100%; }
}
@media (prefers-reduced-motion: reduce) {
  .is-spinning { animation: none; }
  .checklist-bar span, .doc-drop-icon, .doc-move { transition: none; }
  .checklist-mark svg { scale: none; transition: opacity .15s ease; }
  .doc-drop:hover .doc-drop-icon, .is-over .doc-drop-icon { translate: none; }
  .doc-enter-from { translate: none; }
  .onboard-submit-button:active { scale: none; }
}
</style>
