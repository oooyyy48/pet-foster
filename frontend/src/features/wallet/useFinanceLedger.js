import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'

const filterKeys = ['from', 'to', 'institutionId', 'status']
const values = (query) => Object.fromEntries(filterKeys.map((key) => [key, typeof query[key] === 'string' ? query[key] : '']))
const present = (query) => Object.fromEntries(Object.entries(query).filter(([, value]) => value))

export function useFinanceLedger(fetch, { defaultStatus = '' } = {}) {
  const route = useRoute()
  const router = useRouter()
  const filters = computed(() => ({ ...values(route.query), status: route.query.status === 'all' ? '' : route.query.status || defaultStatus }))
  const draft = reactive({ ...filters.value })
  const params = computed(() => present({ ...filters.value, page: pageNumber(route.query.page) }))
  const result = useRead(params, fetch, { keepDataOnReload: true })
  const visible = ref(null)
  const revision = ref(0)
  watch(result.data, (data) => {
    if (data) {
      visible.value = data
      revision.value++
    }
  })
  watch(filters, (current) => Object.assign(draft, current))

  function toPage(page, selected = filters.value) {
    const query = { ...route.query, ...selected, page: page === 1 ? '' : page }
    if (defaultStatus && !selected.status) query.status = 'all'
    return { query: present(query) }
  }

  async function apply() {
    const target = toPage(1, draft)
    if (router.resolve(target).fullPath === route.fullPath) result.reload()
    else await router.push(target)
  }

  async function reset() {
    Object.assign(draft, { from: '', to: '', institutionId: '', status: defaultStatus })
    await apply()
  }

  async function refreshFirst() {
    if (params.value.page === 1) result.reload()
    else await router.replace(toPage(1))
  }

  const change = (key, value) => { draft[key] = value }
  return { ...result, visible, revision, filters, draft, toPage, apply, reset, change, refreshFirst }
}
