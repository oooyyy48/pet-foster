<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ArrowUpRight, Search, SearchX, X } from 'lucide-vue-next'

const props = defineProps({ menu: { type: Array, required: true }, disabled: Boolean, institution: Boolean })
const label = computed(() => props.institution ? '搜索机构功能' : '搜索管理功能')
const trigger = ref(null)
const dialog = ref(null)
const input = ref(null)
const keyword = ref('')
const results = ref(null)
function flatten(menu, group = '') {
  return menu.flatMap(item => item.children ? flatten(item.children, item.label) : [{ ...item, group }])
}
const entries = computed(() => flatten(props.menu))
const matches = computed(() => entries.value.filter(item =>
  (item.group + item.label).toLowerCase().includes(keyword.value.trim().toLowerCase())))

function open() {
  if (props.disabled || document.querySelector('dialog[open]')) return
  keyword.value = ''
  trigger.value.focus({ preventScroll: true })
  dialog.value.showModal()
  input.value.focus()
}
function shortcut(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k' && !event.isComposing) {
    event.preventDefault()
    open()
  }
}
function move(step) {
  const links = [...results.value.querySelectorAll('a')]
  const index = links.indexOf(document.activeElement)
  const next = index < 0 && step < 0 ? links.at(-1) : links[index + step]
  if (next) next.focus()
  else input.value.focus()
}
onMounted(() => window.addEventListener('keydown', shortcut))
onUnmounted(() => window.removeEventListener('keydown', shortcut))
</script>

<template>
  <button ref="trigger" type="button" class="menu-trigger" :aria-label="label" aria-haspopup="dialog" aria-keyshortcuts="Control+k Meta+k" @click="open">
    <Search :size="17" aria-hidden="true" /><span>{{ label }}</span><kbd>Ctrl K</kbd>
  </button>
  <dialog ref="dialog" :aria-label="label" @click.self="dialog.close()" @keydown.esc.prevent.stop="dialog.close()"
    @keydown.down.prevent="move(1)" @keydown.up.prevent="move(-1)">
    <div class="search-box">
      <Search :size="20" aria-hidden="true" />
      <input ref="input" v-model="keyword" type="search" aria-label="功能名称"
        :placeholder="institution ? '输入功能名称，如寄养预约' : '搜索订单、机构、投诉等功能'"
        @keydown.enter="!$event.isComposing && results.querySelector('a')?.click()" />
      <button type="button" aria-label="关闭搜索" @click="dialog.close()"><X :size="18" aria-hidden="true" /></button>
    </div>
    <div ref="results" class="menu-results">
      <RouterLink v-for="item in matches" :key="item.id" :to="item.to" @click="dialog.close()">
        <component :is="item.icon" :size="18" aria-hidden="true" />{{ item.label }}
        <small>{{ item.group }}</small><ArrowUpRight :size="15" aria-hidden="true" />
      </RouterLink>
      <p v-if="!matches.length" role="status"><SearchX :size="24" aria-hidden="true" />没有匹配的功能，试试其他关键词。</p>
    </div>
  </dialog>
</template>

<style scoped>
button, .search-box, .menu-results a { display: flex; align-items: center; gap: .65rem; }
button { background: none; border: 0; color: var(--muted); cursor: pointer; justify-content: center; min-height: 38px; }
.menu-trigger { width: min(22vw, 18rem); padding: 0 .7rem; border: 1px solid #dfe4de; border-radius: 9px; background: #f6f8f5; font-size: .85rem; }
kbd { margin-left: auto; border: 1px solid #dfe4de; border-radius: 5px; background: white; padding: 0 .35rem; font: inherit; font-size: .73rem; }
dialog { margin: 12dvh auto auto; padding: 0; width: min(32rem, 94vw); border: none; border-radius: 16px; box-shadow: 0 12px 64px #102b2238; color: var(--ink); }
dialog::backdrop { background: #132a2359; }
.search-box { padding: .5rem 1rem; border-bottom: 1px solid var(--line); }
.search-box input[type="search"] { flex: 1; background: transparent; border: 0; padding-inline: 0; }
.menu-results { padding: .5rem; max-height: 55dvh; overflow: auto; }
.menu-results a { color: var(--accent); font-size: .93rem; padding: .65rem .8rem; text-decoration: none; border-radius: 8px; outline-offset: -2px; }
.menu-results small { margin-left: auto; color: var(--muted); }
.menu-results p { display: grid; justify-items: center; gap: .6rem; padding: 2rem .5rem; font-size: .9rem; }
.menu-results a:is(:hover,:focus-visible), .menu-trigger:hover { background: var(--accent-soft); }
@media (max-width: 1100px) {
  .menu-trigger { width: 44px; min-height: 44px; padding: 0; border: none; background: none; flex: none; }
  .menu-trigger span, kbd { display: none; }
}
@media (prefers-reduced-motion: no-preference) {
  dialog[open] { animation: menu-in 160ms ease-out; }
  @keyframes menu-in { from { opacity: 0; transform: translateY(-6px); } }
}
</style>
