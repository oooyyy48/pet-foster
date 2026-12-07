<script setup>
import { computed, nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'
import { Check, ChevronDown } from 'lucide-vue-next'
import './finance.css'

const props = defineProps({
  modelValue: { type: String, default: '' },
  options: { type: Array, required: true },
  labelledby: { type: String, default: '' },
})
const emit = defineEmits(['update:modelValue'])

const id = useId()
const open = ref(false)
const active = ref(-1)
const root = ref(null)
const trigger = ref(null)
const list = ref(null)

const selectedIndex = computed(() => Math.max(0, props.options.findIndex((option) => option.value === props.modelValue)))
const selected = computed(() => props.options[selectedIndex.value])

function show() {
  if (open.value) return
  open.value = true
  active.value = selectedIndex.value
}
function hide(refocus = false) {
  open.value = false
  if (refocus) trigger.value?.focus()
}
function choose(option, refocus = true) {
  if (option.value !== props.modelValue) emit('update:modelValue', option.value)
  hide(refocus)
}
function move(step) {
  const count = props.options.length
  active.value = (active.value + step + count) % count
}
function onKeydown(event) {
  const { key } = event
  if (!open.value) {
    if (['ArrowDown', 'ArrowUp', 'Enter', ' '].includes(key)) {
      event.preventDefault()
      show()
    }
    return
  }
  if (key === 'ArrowDown') move(1)
  else if (key === 'ArrowUp') move(-1)
  else if (key === 'Home') active.value = 0
  else if (key === 'End') active.value = props.options.length - 1
  else if (key === 'Enter' || key === ' ') choose(props.options[active.value])
  else if (key === 'Escape') hide(true)
  else if (key === 'Tab') return hide()
  else return
  event.preventDefault()
}
function onOutside(event) {
  if (!root.value?.contains(event.target)) hide()
}

watch(open, (value) => {
  if (value) document.addEventListener('pointerdown', onOutside)
  else document.removeEventListener('pointerdown', onOutside)
})
watch(active, async () => {
  await nextTick()
  list.value?.children[active.value]?.scrollIntoView({ block: 'nearest' })
})
onBeforeUnmount(() => document.removeEventListener('pointerdown', onOutside))
</script>

<template>
  <div ref="root" class="fselect" :class="{ 'is-open': open }">
    <button :id="id + '-trigger'" ref="trigger" type="button" class="fselect-trigger" role="combobox" aria-haspopup="listbox"
      :aria-expanded="open" :aria-controls="id + '-list'" :aria-labelledby="(labelledby ? labelledby + ' ' : '') + id + '-trigger'"
      :aria-activedescendant="open && active >= 0 ? id + '-option-' + active : undefined"
      @click="open ? hide() : show()" @keydown="onKeydown">
      <span class="fselect-value">{{ selected?.label }}</span>
      <ChevronDown class="fselect-chevron" :size="17" aria-hidden="true" />
    </button>
    <Transition name="fselect-drawer">
      <ul v-if="open" :id="id + '-list'" ref="list" class="fselect-panel" role="listbox" tabindex="-1">
        <li v-for="(option, index) in options" :id="id + '-option-' + index" :key="option.value" class="fselect-option" role="option"
          :aria-selected="option.value === modelValue" :class="{ 'is-active': index === active, 'is-selected': option.value === modelValue }"
          :style="{ '--i': Math.min(index, 9) }" @pointermove="active = index" @click="choose(option)">
          <span>{{ option.label }}</span>
          <Check v-if="option.value === modelValue" :size="16" aria-hidden="true" />
        </li>
      </ul>
    </Transition>
  </div>
</template>
