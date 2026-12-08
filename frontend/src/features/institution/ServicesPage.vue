<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { pageNumber, speciesName } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listServices, setServiceStatus } from './api'

const route = useRoute()
const page = computed(() => pageNumber(route.query.page))
const { data, pending, error, reload } = useRead(page, listServices)
const { pending: saving, error: updateError, notice, run } = useWrite()
const warning = ref(null)
const toPage = (page) => ({ name: 'institution-services', query: { page } })

function changeStatus(item) {
  return run(async (signal) => {
    await setServiceStatus(item.id, item.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE', signal)
    warning.value = null
    reload()
  }, item.status === 'ACTIVE' ? '套餐已停用。' : '套餐已启用。')
}
</script>

<template>
  <header class="page-heading" data-page-enter="shell">
    <h1>寄养套餐</h1>
    <RouterLink class="button button-primary" :to="{ name: 'institution-service-new' }">新建套餐</RouterLink>
  </header>
  <WriteState :error="updateError" :notice="notice" />
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <StatusBlock v-if="!data?.items.length" title="暂无套餐" message="创建套餐后可设置接待容量和开放日期。" />
    <ul v-else class="records plain-list">
      <li v-for="item in data.items" :key="item.id" data-page-enter="row">
        <h2>{{ item.name }}</h2>
        <p>{{ speciesName(item.petSpecies) }} · <MoneyAmount :value="item.nightlyPrice" /> / 晚 · {{ item.status === 'ACTIVE' ? '已启用' : '已停用' }}</p>
        <div class="actions">
          <RouterLink class="button button-quiet" :to="{ name: 'institution-service-edit', params: { id: item.id } }">编辑</RouterLink>
          <RouterLink class="button button-quiet" :to="{ name: 'institution-capacity', params: { id: item.id } }">管理日容量</RouterLink>
          <button v-if="item.status === 'ACTIVE' && warning !== item.id" class="button button-quiet" type="button" :disabled="saving" @click="warning = item.id">停用</button>
          <template v-else>
            <button class="button button-quiet" type="button" :disabled="saving" @click="changeStatus(item)">{{ item.status === 'ACTIVE' ? '确认停用' : '启用' }}</button>
            <button v-if="warning === item.id" class="button button-quiet" type="button" :disabled="saving" @click="warning = null">取消</button>
          </template>
        </div>
      </li>
    </ul>
    <PageLinks v-if="data" :result="data" :to-page="toPage" />
  </ReadState>
</template>
