<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { TriangleAlert } from 'lucide-vue-next'
import { pageNumber, speciesName } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { archiveService, listServices, restoreService, setServiceStatus } from './api'

const route = useRoute()
const page = computed(() => pageNumber(route.query.page))
const archived = computed(() => route.query.archived === '1')
const query = computed(() => ({ page: page.value, archived: archived.value }))
const { data, pending, error, reload } = useRead(query, ({ page, archived }, signal) => listServices(page, archived, signal))
const { pending: saving, error: updateError, notice, run } = useWrite()
const warning = ref(null)
const archiveWarning = ref(null)
const toPage = (page) => ({ name: 'institution-services', query: archived.value ? { page, archived: 1 } : { page } })
const uncoveredItems = computed(() => (data.value?.items || []).filter((item) => item.status === 'ACTIVE' && !item.bookableDays))
const firstUncovered = computed(() => uncoveredItems.value[0])
watch(archived, () => {
  warning.value = null
  archiveWarning.value = null
})

function coveragePercent(item) {
  return Math.max(0, Math.min(100, Math.round(((item.bookableDays || 0) / 30) * 100)))
}

function statusLabel(item) {
  if (archived.value) return '已归档'
  return item.status === 'ACTIVE' ? '已启用' : '已停用'
}

function changeStatus(item) {
  return run(async (signal) => {
    await setServiceStatus(item.id, item.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE', signal)
    warning.value = null
    reload()
  }, item.status === 'ACTIVE' ? '套餐已停用。' : '套餐已启用。')
}

function archive(item) {
  return run(async (signal) => {
    await archiveService(item.id, signal)
    archiveWarning.value = null
    reload()
  }, '套餐已归档。')
}

function restore(item) {
  return run(async (signal) => {
    await restoreService(item.id, signal)
    reload()
  }, '套餐已恢复，可重新启用。')
}
</script>

<template>
  <div class="services-page">
    <header class="services-heading" data-page-enter="shell">
      <div>
        <h1>{{ archived ? '已归档套餐' : '寄养套餐' }}</h1>
        <p>{{ archived ? '归档套餐不会对外展示，可随时恢复' : '管理价格、容量和未来 30 天的可售档期' }}<template v-if="data"> · 共 {{ data.total }} 个</template></p>
      </div>
      <div class="actions">
        <RouterLink v-if="!archived" class="button button-primary" :to="{ name: 'institution-service-new' }">新建套餐</RouterLink>
        <RouterLink class="button button-quiet"
          :to="{ name: 'institution-services', query: archived ? {} : { archived: 1 } }">{{ archived ? '返回套餐列表' : '查看已归档' }}</RouterLink>
      </div>
    </header>
    <WriteState :error="updateError" :notice="notice" />
    <div v-if="firstUncovered" class="services-alert" role="status" data-page-enter="body">
      <TriangleAlert aria-hidden="true" :size="19" />
      <p>有 {{ uncoveredItems.length }} 个已启用套餐未来 30 天没有可售档期，客户暂时无法预约。</p>
      <RouterLink :to="{ name: 'institution-capacity', params: { id: firstUncovered.id } }">去开放档期</RouterLink>
    </div>
    <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
      <StatusBlock v-if="!data?.items.length" :title="archived ? '暂无已归档套餐' : '暂无套餐'"
        :message="archived ? '归档的套餐会出现在这里，可随时恢复。' : '创建套餐后即可设置价格、容量和开放日期。'">
        <RouterLink v-if="!archived" class="button button-primary" :to="{ name: 'institution-service-new' }">新建套餐</RouterLink>
        <RouterLink v-else class="button button-quiet" :to="{ name: 'institution-services' }">返回套餐列表</RouterLink>
      </StatusBlock>
      <section v-else class="service-board" aria-label="套餐列表" data-page-enter="body">
        <ul class="service-list">
          <li v-for="item in data.items" :key="item.id" class="service-row" :class="{ 'is-archived': archived }" :data-status="item.status" data-page-enter="row">
            <div class="service-copy">
              <div class="service-title-row">
                <h2>{{ item.name }}</h2>
                <span class="service-pill" :data-status="archived ? 'ARCHIVED' : item.status">{{ statusLabel(item) }}</span>
              </div>
              <p class="service-meta">{{ speciesName(item.petSpecies) }} · <MoneyAmount :value="item.nightlyPrice" /> / 晚 · 默认容量 {{ item.defaultCapacity }}</p>
              <p v-if="item.description" class="service-description">{{ item.description }}</p>
            </div>

            <div v-if="!archived" class="service-coverage">
              <div class="service-coverage-head">
                <span>未来 30 天可售</span>
                <strong>{{ item.bookableDays ?? 0 }}<small>/30 天</small></strong>
              </div>
              <div class="service-meter" role="progressbar" :aria-valuenow="coveragePercent(item)" aria-valuemin="0" aria-valuemax="100" :aria-label="item.name + '未来 30 天可售 ' + (item.bookableDays ?? 0) + ' 天'">
                <span :style="{ width: coveragePercent(item) + '%' }"></span>
              </div>
              <p v-if="item.status === 'ACTIVE' && !item.bookableDays" class="service-coverage-note is-warning">没有可售档期，客户无法预约</p>
              <p v-else-if="(item.bookableDays ?? 0) < 7" class="service-coverage-note">档期偏少，建议补开</p>
              <p v-else class="service-coverage-note">档期充足</p>
            </div>

            <div class="service-actions">
              <template v-if="!archived">
                <RouterLink class="button button-primary service-primary" :to="{ name: 'institution-capacity', params: { id: item.id } }">管理日容量</RouterLink>
                <div v-if="warning === item.id" class="service-confirm" role="group" :aria-label="item.status === 'ACTIVE' ? '确认停用' : '确认启用'">
                  <p>{{ item.status === 'ACTIVE' ? '停用后不再接收新预约，已有预约不受影响。' : '启用后客户即可预约，系统会检查未来 30 天是否有可售档期。' }}</p>
                  <div class="actions">
                    <button class="button button-primary" type="button" :disabled="saving" @click="changeStatus(item)">{{ item.status === 'ACTIVE' ? '确认停用' : '确认启用' }}</button>
                    <button class="button button-quiet" type="button" :disabled="saving" @click="warning = null">取消</button>
                  </div>
                </div>
                <div v-else-if="archiveWarning === item.id" class="service-confirm" role="group" aria-label="确认归档">
                  <p>归档后从列表移除，可在“已归档”中恢复；有未结束预约时无法归档。</p>
                  <div class="actions">
                    <button class="button button-primary" type="button" :disabled="saving" @click="archive(item)">确认归档</button>
                    <button class="button button-quiet" type="button" :disabled="saving" @click="archiveWarning = null">取消</button>
                  </div>
                </div>
                <div v-else class="service-links">
                  <RouterLink :to="{ name: 'institution-service-edit', params: { id: item.id } }">编辑套餐</RouterLink>
                  <button type="button" :disabled="saving" @click="warning = item.id; archiveWarning = null">{{ item.status === 'ACTIVE' ? '停用' : '启用' }}</button>
                  <button type="button" :disabled="saving" @click="archiveWarning = item.id; warning = null">归档</button>
                </div>
              </template>
              <template v-else>
                <button class="button button-primary service-primary" type="button" :disabled="saving" @click="restore(item)">恢复套餐</button>
                <p class="service-coverage-note">恢复后需重新启用。</p>
              </template>
            </div>
          </li>
        </ul>
      </section>
      <PageLinks v-if="data" :result="data" :to-page="toPage" />
    </ReadState>
  </div>
</template>

<style scoped>
.services-page { max-width: 72rem; }
.services-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1rem 2rem;
  flex-wrap: wrap;
}
.services-heading h1 { font-size: 1.85rem; letter-spacing: -.02em; }
.services-heading p { margin-top: .35rem; font-size: .88rem; }
.services-heading .actions { align-items: center; }

.services-alert {
  display: flex;
  align-items: center;
  gap: .7rem;
  margin-top: 1.25rem;
  padding: .65rem .85rem;
  border-radius: 8px;
  background: #f8e6c8;
  color: #71420d;
}
.services-alert p { flex: 1; min-width: 12rem; margin: 0; color: inherit; font-size: .84rem; }
.services-alert a { flex: none; color: #71420d; font-size: .8rem; font-weight: 650; text-underline-offset: .22em; }

.service-board {
  margin-top: 1.25rem;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  background: var(--surface);
  box-shadow: 0 18px 48px -40px rgb(41 44 35 / .45);
}
.service-list { margin: 0; padding: 0; list-style: none; }
.service-row {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(11rem, .85fr) minmax(10.5rem, auto);
  align-items: center;
  gap: 1.5rem 2rem;
  padding: 1.15rem 1.35rem;
}
.service-row + .service-row { border-top: 1px solid var(--line); }
.service-row.is-archived { grid-template-columns: minmax(0, 1fr) auto; }
.service-copy { min-width: 0; }
.service-title-row { display: flex; align-items: center; gap: .6rem; flex-wrap: wrap; }
.service-title-row h2 { margin: 0; font-size: 1.12rem; }
.service-pill {
  display: inline-flex;
  align-items: center;
  gap: .32rem;
  padding: .08rem .5rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .75rem;
  font-weight: 700;
}
.service-pill::before { content: ''; width: .34rem; height: .34rem; border-radius: 50%; background: currentColor; }
.service-pill[data-status="INACTIVE"] { background: var(--tint); color: var(--muted); }
.service-pill[data-status="ARCHIVED"] { background: #eee7da; color: #6b6255; }
.service-meta { margin-top: .3rem; font-size: .84rem; }
.service-description {
  display: -webkit-box;
  margin-top: .3rem;
  overflow: hidden;
  color: var(--muted);
  font-size: .8rem;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.service-coverage { min-width: 0; }
.service-coverage-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: .5rem;
  color: var(--muted);
  font-size: .78rem;
}
.service-coverage-head strong {
  color: var(--ink);
  font-size: 1.05rem;
  font-variant-numeric: tabular-nums;
}
.service-coverage-head small { color: var(--muted); font-size: .72rem; font-weight: 400; }
.service-meter {
  height: .45rem;
  margin-top: .4rem;
  overflow: hidden;
  border-radius: 999px;
  background: var(--tint);
}
.service-meter span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #789567, var(--accent));
  transition: width .25s ease;
}
.service-coverage-note { margin-top: .35rem; font-size: .75rem; }
.service-coverage-note.is-warning { color: var(--error); }

.service-actions {
  display: grid;
  justify-items: stretch;
  gap: .5rem;
  min-width: 10.5rem;
}
.service-primary { min-height: 44px; padding: .4rem .85rem; font-size: .84rem; }
.service-links {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: .25rem .8rem;
}
.service-links a,
.service-links button {
  padding: .1rem 0;
  border: 0;
  background: transparent;
  color: var(--muted);
  font-size: .78rem;
  text-decoration: none;
  cursor: pointer;
}
.service-links a:hover,
.service-links button:hover { color: var(--accent); text-decoration: underline; }
.service-links button:disabled { cursor: wait; opacity: .55; }
.service-confirm {
  padding: .55rem .65rem;
  border-radius: 8px;
  background: var(--tint);
}
.service-confirm p { margin: 0 0 .45rem; font-size: .75rem; line-height: 1.45; }
.service-confirm .actions { gap: .35rem; }
.service-confirm .button { min-height: 34px; padding: .2rem .55rem; font-size: .74rem; }
.services-page :deep(.pagination) { margin-top: 1rem; }

@media (max-width: 1100px) {
  .service-row { grid-template-columns: minmax(0, 1.35fr) minmax(9rem, .8fr); }
  .service-actions { grid-column: 1 / -1; justify-items: start; grid-template-columns: auto 1fr; align-items: center; }
  .service-links { justify-content: flex-start; }
  .service-confirm { grid-column: 1 / -1; }
}
@media (max-width: 720px) {
  .services-heading h1 { font-size: 1.8rem; }
  .services-heading .actions { width: 100%; }
  .services-heading .actions .button { flex: 1; }
  .services-alert { align-items: flex-start; flex-wrap: wrap; }
  .services-alert p { flex-basis: 100%; }
  .service-row { grid-template-columns: minmax(0, 1fr); gap: .9rem; padding: 1rem; }
  .service-actions { grid-column: auto; grid-template-columns: minmax(0, 1fr); }
  .service-primary { width: 100%; min-height: 44px; }
  .service-links { justify-content: flex-start; }
  .service-links a,
  .service-links button { display: inline-flex; align-items: center; min-height: 44px; }
  .service-confirm .button { min-height: 44px; }
}
@media (prefers-reduced-motion: reduce) {
  .service-meter span { transition: none; }
}
</style>
