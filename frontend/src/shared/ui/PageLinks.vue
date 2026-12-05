<script setup>
defineProps({
  result: { type: Object, required: true },
  toPage: { type: Function, required: true },
})
</script>

<template>
  <nav v-if="result.total > result.pageSize || result.page > 1" class="actions pagination" aria-label="分页">
    <RouterLink v-if="result.page > 1" class="button button-quiet" :to="toPage(result.page - 1)">上一页</RouterLink>
    <span>第 {{ result.page }} 页</span>
    <RouterLink v-if="result.page < 100000 && result.page * result.pageSize < result.total"
      class="button button-quiet" :to="toPage(result.page + 1)">下一页</RouterLink>
  </nav>
</template>
