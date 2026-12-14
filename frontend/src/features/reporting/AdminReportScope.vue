<script setup>
import { ref } from 'vue'
import { ChevronDown, Search } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import { getReportInstitutions } from './api'

defineProps({ selected: { type: String, default: '' }, label: { type: String, default: '全部机构' } })
const emit = defineEmits(['select'])
const panel = ref(null)
const query = ref(null)
const input = ref('')
const { data, pending, error, reload } = useRead(query, (keyword, signal) =>
  keyword == null ? [] : getReportInstitutions(keyword, signal))

function search() {
  const value = input.value.trim()
  if (query.value === value) reload()
  else query.value = value
}

function close() {
  panel.value.open = false
  panel.value.querySelector('summary').focus({ preventScroll: true })
}

function select(id) {
  close()
  emit('select', id)
}
</script>

<template>
  <details ref="panel" class="admin-dash-scope" @keydown.esc.prevent="close" @toggle="query === null && $event.target.open && search()">
    <summary><Search :size="16" aria-hidden="true" /><span>机构范围：{{ label }}</span><ChevronDown :size="16" aria-hidden="true" /></summary>
    <div class="admin-dash-scope-panel">
      <form class="admin-dash-scope-search" @submit.prevent="search">
        <label class="form-field">按机构名称或 ID 查找<input v-model="input" type="search" maxlength="120" placeholder="输入机构名称或 ID" /></label>
        <button type="submit" class="button button-quiet"><Search :size="16" aria-hidden="true" /> 搜索</button>
      </form>
      <button type="button" class="button button-quiet" :aria-pressed="!selected" @click="select('')">全部机构</button>
      <ReadState :pending="pending" :error="error" @retry="reload">
        <p v-if="!data?.length" class="admin-dash-context" role="status">没有匹配的机构。</p>
        <ul v-else class="admin-dash-scope-options" aria-label="可选机构">
          <li v-for="institution in data" :key="institution.id">
            <button type="button" :aria-pressed="selected === institution.id" @click="select(institution.id)">
              <span>{{ institution.name }}</span><small>ID {{ institution.id }}</small>
            </button>
          </li>
        </ul>
        <p v-if="data?.length === 20" class="admin-dash-context">最多显示 20 项，可缩小搜索范围。</p>
      </ReadState>
    </div>
  </details>
</template>
