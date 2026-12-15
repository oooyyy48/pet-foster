<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Archive, ArchiveRestore, ArrowDownWideNarrow, ArrowLeft, CalendarDays, CircleCheck,
  CirclePause, Layers, PawPrint, Pencil, Plus, Search, SearchX, TriangleAlert,
} from 'lucide-vue-next'
import { pageNumber, species, speciesName } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import welcome from '@/features/customer-home/art/welcome.webp'
import cat from '@/features/customer-home/art/cat.webp'
import dog from '@/features/customer-home/art/dog.webp'
import { archiveService, listServices, restoreService, setServiceStatus } from './api'
import { filterServices, listQuery, serviceStats } from './service-model'
import ServiceSelect from './ServiceSelect.vue'
import './packages.css'
import './service-list.css'

const route = useRoute()
const router = useRouter()
const archived = computed(() => route.query.archived === '1')
const { data, pending, error, reload } = useRead(archived, listServices, { keepDataOnReload: true })
const { pending: saving, error: updateError, notice, run } = useWrite()
const stats = computed(() => serviceStats(data.value ?? []))
const metrics = [
  { key: 'all', label: '全部套餐', icon: Layers },
  { key: 'active', label: '已启用', icon: CircleCheck },
  { key: 'inactive', label: '已停用', icon: CirclePause },
]
const query = computed(() => listQuery(route.query))
function filter(key) {
  return computed({
    get: () => typeof route.query[key] === 'string' ? route.query[key] : '',
    set: value => router.replace({ query: { ...route.query, [key]: value || undefined, page: undefined } }),
  })
}
const keyword = filter('q')
const pet = filter('pet')
const sort = filter('sort')
const status = filter('status')
const filtered = computed(() => filterServices(data.value ?? [], {
  q: keyword.value, pet: pet.value, sort: sort.value, status: archived.value ? '' : status.value,
}))
const pageSize = 9
const result = computed(() => {
  const total = filtered.value.length
  const page = Math.min(pageNumber(route.query.page), Math.max(1, Math.ceil(total / pageSize)))
  return { total, pageSize, page, items: filtered.value.slice((page - 1) * pageSize, page * pageSize) }
})
const toPage = page => ({ name: 'institution-services', query: { ...route.query, page }, hash: '#service-results' })
const capacityLink = item => ({ name: 'institution-capacity', params: { id: item.id }, query: query.value })
const speciesArt = { CAT: cat, DOG: dog }
const dialog = ref()
const action = ref(null)

async function confirmAction(item, type) {
  const actions = {
    archive: { label: '归档', hint: '归档后将从套餐列表移除，可随时恢复。有未结束预约时无法归档。', save: archiveService },
    restore: { label: '恢复', hint: '恢复后套餐处于停用状态，重新启用后才可接受预约。', save: restoreService },
    ACTIVE: { label: '停用', hint: '停用后不再接收新预约，已有预约不受影响。', save: (id, signal) => setServiceStatus(id, 'INACTIVE', signal) },
    INACTIVE: { label: '启用', hint: '启用后客户可预约未来已开放的档期。', save: (id, signal) => setServiceStatus(id, 'ACTIVE', signal) },
  }
  updateError.value = null
  notice.value = ''
  action.value = { ...actions[type], item, needsDays: type === 'INACTIVE' && !item.bookableDays }
  await nextTick()
  dialog.value.showModal()
}

async function apply() {
  const { item, label, save } = action.value
  await run(signal => save(item.id, signal), '套餐已' + label + '。')
  if (notice.value) {
    dialog.value.close()
    reload()
  }
}
watch(notice, (value, _, cleanup) => {
  if (!value) return
  const timer = setTimeout(() => { notice.value = '' }, 3500)
  cleanup(() => clearTimeout(timer))
})
watch(archived, () => {
  notice.value = ''
  dialog.value.close()
})
</script>

<template>
  <div class="pkg-page services-page">
    <header class="pkg-heading" data-page-enter="shell">
      <div>
        <h1>{{ archived ? '已归档套餐' : '寄养套餐' }}</h1>
        <p>{{ archived ? '归档套餐不对外展示，恢复后需要重新启用。' : '管理价格、日容量和未来 30 天的可售档期。' }}</p>
      </div>
      <div class="actions">
        <RouterLink class="button button-quiet" :to="{ name: 'institution-services', query: archived ? {} : { archived: 1 } }">
          <ArrowLeft v-if="archived" :size="17" aria-hidden="true" /><Archive v-else :size="17" aria-hidden="true" />
          {{ archived ? '返回套餐列表' : '查看已归档' }}
        </RouterLink>
        <RouterLink v-if="!archived" class="button button-primary" :to="{ name: 'institution-service-new', query }">
          <Plus :size="18" aria-hidden="true" />新建套餐
        </RouterLink>
      </div>
    </header>

    <div v-if="pending && !data" class="pkg-loading pkg-panel" role="status">正在加载套餐…</div>
    <ReadState v-else :error="error" @retry="reload">
      <div v-if="data" class="pkg-stack" :aria-busy="pending">
        <section v-if="!archived" class="pkg-stats" aria-label="套餐概览" data-page-enter="body">
          <button v-for="m in metrics" :key="m.key" type="button" class="pkg-panel pkg-stat" :data-kind="m.key"
            :aria-pressed="(status || 'all') === m.key" @click="status = m.key === 'all' ? '' : m.key">
            <span class="pkg-stat-icon"><component :is="m.icon" :size="22" aria-hidden="true" /></span>
            <span>{{ m.label }}<strong>{{ stats[m.key] }}</strong></span>
          </button>
          <div class="pkg-panel pkg-stat pkg-coverage">
            <svg viewBox="0 0 48 48" aria-hidden="true">
              <circle cx="24" cy="24" r="20" />
              <circle cx="24" cy="24" r="20" pathLength="100" :stroke-dasharray="(stats.coverage ?? 0) + ' 100'" />
            </svg>
            <span>可售覆盖率<strong>{{ stats.coverage === null ? '—' : stats.coverage + '%' }}</strong>
              <small>已启用套餐 · 30 天</small>
            </span>
          </div>
        </section>

        <Transition name="pkg-feedback">
          <div v-if="notice" class="pkg-success" role="status"><CircleCheck :size="17" aria-hidden="true" />{{ notice }}</div>
        </Transition>
        <div v-if="!archived && stats.uncovered.length" class="pkg-warning" role="status">
          <TriangleAlert :size="18" aria-hidden="true" />
          <span>{{ stats.uncovered.length }} 个已启用套餐未来 30 天没有可售档期</span>
          <RouterLink v-if="stats.uncovered.length === 1" :to="capacityLink(stats.uncovered[0])">去开放档期</RouterLink>
          <button v-else type="button" @click="router.replace({ query: status === 'uncovered' ? {} : { status: 'uncovered' } })">
            {{ status === 'uncovered' ? '查看全部' : '查看套餐' }}
          </button>
        </div>

        <section id="service-results" aria-label="套餐列表" class="pkg-stack">
          <div class="pkg-tools" data-page-enter="body">
            <h2>套餐列表 <span aria-live="polite">{{ result.total }}</span></h2>
            <div class="pkg-search">
              <Search :size="17" aria-hidden="true" />
              <input v-model="keyword" type="search" aria-label="搜索套餐" placeholder="搜索套餐名称或服务说明" maxlength="120" />
            </div>
            <ServiceSelect v-model="pet" aria-label="筛选宠物类型">
              <template #icon><PawPrint :size="16" aria-hidden="true" /></template>
              <option value="">全部宠物</option>
              <option v-for="s in species" :key="s.value" :value="s.value">{{ s.label }}</option>
            </ServiceSelect>
            <ServiceSelect v-model="sort" aria-label="套餐排序">
              <template #icon><ArrowDownWideNarrow :size="16" aria-hidden="true" /></template>
              <option value="">最新创建</option>
              <option value="low">价格从低到高</option>
              <option value="high">价格从高到低</option>
              <option v-if="!archived" value="days">可售天数最少</option>
            </ServiceSelect>
          </div>
          <div v-if="!result.total" class="pkg-panel pkg-empty" role="status">
            <template v-if="keyword || pet || status">
              <SearchX :size="44" aria-hidden="true" />
              <h2>没有匹配的套餐</h2>
              <p>换个关键词，或清除筛选条件后再试。</p>
              <button type="button" class="button button-quiet" @click="router.replace({ query: archived ? { archived: 1 } : {} })">清除筛选</button>
            </template>
            <template v-else-if="archived">
              <Archive :size="44" aria-hidden="true" /><h2>暂无已归档套餐</h2>
              <p>归档的套餐会保留在这里，随时可以恢复。</p>
            </template>
            <template v-else>
              <img :src="welcome" alt="" />
              <h2>还没有寄养套餐</h2>
              <p>先填写服务内容和每晚价格，再开放可预约的日期。</p>
              <RouterLink class="button button-primary" :to="{ name: 'institution-service-new' }">
                <Plus :size="18" aria-hidden="true" />创建第一个套餐
              </RouterLink>
            </template>
          </div>
          <ul v-else class="pkg-grid">
            <li v-for="item in result.items" :key="item.id" class="pkg-panel pkg-card" data-page-enter="row">
              <header>
                <img v-if="speciesArt[item.petSpecies]" :src="speciesArt[item.petSpecies]" alt="" />
                <PawPrint v-else :size="38" aria-hidden="true" />
                <div><h3>{{ item.name }}</h3><small>{{ speciesName(item.petSpecies) }}</small></div>
                <span class="pkg-badge" :class="{ enabled: !archived && item.status === 'ACTIVE' }">
                  {{ archived ? '已归档' : item.status === 'ACTIVE' ? '已启用' : '已停用' }}
                </span>
              </header>
              <p class="pkg-description" :title="item.description">{{ item.description }}</p>
              <div class="pkg-price"><MoneyAmount :value="item.nightlyPrice" /> / 晚<span>默认容量 {{ item.defaultCapacity }} 只 / 天</span></div>
              <div v-if="!archived" class="pkg-days" :class="{ scarce: item.bookableDays < 7 }">
                <span>{{ item.status === 'ACTIVE' ? '未来 30 天可售' : '未来 30 天有余量' }}</span><strong>{{ item.bookableDays ?? 0 }} 天</strong>
                <meter min="0" max="30" :value="item.bookableDays ?? 0" aria-label="未来 30 天可售天数" />
                <small v-if="!item.bookableDays">暂无可售档期，请检查日容量</small>
                <small v-else-if="item.bookableDays < 7">档期偏少，建议补开</small>
              </div>
              <footer v-if="archived">
                <button class="button button-quiet" type="button" :disabled="pending" @click="confirmAction(item, 'restore')">
                  <ArchiveRestore :size="16" aria-hidden="true" />恢复套餐
                </button>
              </footer>
              <footer v-else>
                <RouterLink class="button button-quiet" :to="capacityLink(item)"><CalendarDays :size="16" aria-hidden="true" />管理日容量</RouterLink>
                <RouterLink :to="{ name: 'institution-service-edit', params: { id: item.id }, query }" aria-label="编辑套餐" title="编辑套餐">
                  <Pencil :size="16" aria-hidden="true" />
                </RouterLink>
                <button type="button" :disabled="pending" @click="confirmAction(item, item.status)">{{ item.status === 'ACTIVE' ? '停用' : '启用' }}</button>
                <button type="button" aria-label="归档" title="归档" :disabled="pending" @click="confirmAction(item, 'archive')"><Archive :size="16" aria-hidden="true" /></button>
              </footer>
            </li>
          </ul>
          <PageLinks :result="result" :to-page="toPage" />
        </section>
      </div>
    </ReadState>
    <span hidden :data-page-enter-state="pending ? 'pending' : error ? 'settled' : 'ready'" />
    <dialog ref="dialog" class="pkg-dialog" aria-labelledby="pkg-action-title" @cancel="saving && $event.preventDefault()">
      <template v-if="action">
        <h2 id="pkg-action-title">{{ action.needsDays ? '请先开放档期' : '确认' + action.label + '套餐？' }}</h2>
        <strong>{{ action.item.name }}</strong>
        <p>{{ action.needsDays ? '未来 30 天内至少需要一天有可用容量，才能启用套餐。' : action.hint }}</p>
        <WriteState :error="updateError" />
        <div class="actions">
          <button class="button button-quiet" autofocus type="button" :disabled="saving" @click="dialog.close()">取消</button>
          <RouterLink v-if="action.needsDays" class="button button-primary" :to="capacityLink(action.item)">去开放档期</RouterLink>
          <button v-else class="button button-primary" type="button" :disabled="saving" @click="apply">{{ saving ? '处理中…' : '确认' + action.label }}</button>
        </div>
      </template>
    </dialog>
  </div>
</template>
