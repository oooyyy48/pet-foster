<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { ArrowDownWideNarrow, Check, ChevronDown } from 'lucide-vue-next'
import { favoriteSorts } from './favorites-presentation'

const sort = defineModel({ type: String, required: true })
const root = ref(null)
const trigger = ref(null)
const menu = ref(null)
const panel = ref(null)
const expanded = ref(false)
const opensAbove = ref(false)
const availableHeight = ref(null)
const selected = computed(() => favoriteSorts.findIndex(({ value }) => value === sort.value))
const label = computed(() => favoriteSorts[selected.value]?.label ?? favoriteSorts[0].label)

function focusOption(index) {
  menu.value?.querySelectorAll('[role="menuitemradio"]')[index]?.focus()
}

function positionDrawer() {
  if (!expanded.value || !trigger.value || !panel.value) return
  const anchor = trigger.value.getBoundingClientRect()
  const topBar = document.querySelector('.customer-header')?.getBoundingClientRect()
  const bottomBar = document.querySelector('.customer-bottom-nav')?.getBoundingClientRect()
  const above = anchor.top - (topBar?.height ? topBar.bottom : 0)
  const below = (bottomBar?.height ? bottomBar.top : window.innerHeight) - anchor.bottom
  const gap = 12
  opensAbove.value = below < panel.value.scrollHeight + gap && above > below
  availableHeight.value = Math.max(0, (opensAbove.value ? above : below) - gap)
}

async function show(index = Math.max(0, selected.value)) {
  expanded.value = true
  await nextTick()
  if (!expanded.value) return
  positionDrawer()
  await nextTick()
  if (expanded.value) focusOption(index)
}

function close(restoreFocus = false) {
  if (!expanded.value) return
  expanded.value = false
  if (restoreFocus) trigger.value?.focus()
}

function pick(value) {
  sort.value = value
  close(true)
}

function onMenuKey(event) {
  const options = favoriteSorts.length
  const index = Number(event.target.dataset.index)
  const target = {
    ArrowDown: (index + 1) % options,
    ArrowUp: (index + options - 1) % options,
    Home: 0,
    End: options - 1,
  }[event.key]
  if (!Number.isInteger(target)) return
  event.preventDefault()
  focusOption(target)
}

function onOutsidePointer(event) {
  if (!root.value?.contains(event.target)) close()
}

function onFocusout(event) {
  if (!root.value?.contains(event.relatedTarget)) close()
}

function onEscape(event) {
  if (!expanded.value) return
  event.stopPropagation()
  event.preventDefault()
  close(true)
}

onMounted(() => {
  document.addEventListener('pointerdown', onOutsidePointer)
  window.addEventListener('resize', positionDrawer)
})
onUnmounted(() => {
  document.removeEventListener('pointerdown', onOutsidePointer)
  window.removeEventListener('resize', positionDrawer)
})
</script>

<template>
  <div ref="root" class="fav-sort" @focusout="onFocusout" @keydown.esc="onEscape">
    <button ref="trigger" type="button" class="fav-sort-trigger" :aria-label="'排序：' + label"
      aria-haspopup="menu" :aria-expanded="expanded" aria-controls="favorites-sort-menu"
      @click="expanded ? close() : show()" @keydown.down.prevent="show(0)"
      @keydown.up.prevent="show(favoriteSorts.length - 1)">
      <ArrowDownWideNarrow :size="16" aria-hidden="true" />
      <span>{{ label }}</span>
      <ChevronDown :size="15" class="fav-sort-chevron" aria-hidden="true" />
    </button>

    <Transition name="fav-drawer">
      <div v-show="expanded" class="fav-sort-drawer" :inert="!expanded" :class="{ 'opens-above': opensAbove }"
        :style="{ '--fav-drawer-space': availableHeight === null ? null : `${availableHeight}px` }">
        <div class="fav-sort-clip">
          <div ref="panel" class="fav-sort-panel">
            <p class="fav-sort-caption" aria-hidden="true">排序方式</p>
            <div id="favorites-sort-menu" ref="menu" role="menu" aria-label="排序方式" @keydown="onMenuKey">
              <button v-for="(option, index) in favoriteSorts" :key="option.value" type="button"
                class="fav-sort-option" role="menuitemradio" :aria-checked="sort === option.value"
                :data-index="index" tabindex="-1" @click="pick(option.value)">
                <span>{{ option.label }}</span>
                <Check v-if="sort === option.value" :size="16" aria-hidden="true" />
              </button>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>
