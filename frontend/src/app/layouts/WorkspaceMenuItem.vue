<script setup>
import { computed } from 'vue'
import { ChevronDown } from 'lucide-vue-next'

const props = defineProps({
  item: { type: Object, required: true },
  activePath: { type: Array, required: true },
  openGroups: { type: Set, required: true },
  routeName: { type: [String, Symbol], default: undefined },
  collapsed: Boolean,
  depth: { type: Number, default: 0 },
})
const emit = defineEmits(['toggle-group', 'navigate'])

const active = computed(() => props.activePath.includes(props.item))
const expanded = computed(() => !props.collapsed && props.openGroups.has(props.item.id))
const activeLeaf = computed(() => props.activePath.at(-1)?.label)
const current = computed(() => {
  if (!active.value) return undefined
  return props.routeName === props.item.to.name ? 'page' : 'location'
})
const railHint = computed(() => props.collapsed && active.value && props.item.children
  ? `${props.item.label} · 当前：${activeLeaf.value}`
  : props.item.label)

function onLinkClick(event) {
  if (event.button === 0 && !event.metaKey && !event.ctrlKey && !event.shiftKey && !event.altKey) {
    emit('navigate')
  }
}
</script>

<template>
  <li class="workspace-menu-item" :style="{ '--menu-indent': depth * 0.9 + 'rem' }">
    <button v-if="item.children" type="button" class="workspace-menu-row"
      :data-active="active || undefined"
      :aria-expanded="expanded" :aria-controls="`workspace-group-${item.id}`"
      :aria-description="collapsed && active ? `当前：${activeLeaf}` : undefined"
      :title="collapsed ? railHint : undefined" @click="emit('toggle-group', item.id)">
      <component :is="item.icon" class="workspace-menu-icon" aria-hidden="true" />
      <span class="workspace-menu-text">{{ item.label }}</span>
      <ChevronDown class="workspace-menu-chevron" aria-hidden="true" />
      <span v-if="active && depth === 0" class="workspace-rail-dot" aria-hidden="true"></span>
    </button>
    <RouterLink v-else :to="item.to" class="workspace-menu-row" :data-active="active || undefined"
      :aria-current="current" :title="collapsed ? railHint : undefined" @click="onLinkClick">
      <component :is="item.icon" class="workspace-menu-icon" aria-hidden="true" />
      <span class="workspace-menu-text">{{ item.label }}</span>
      <span v-if="active" class="workspace-menu-dot" aria-hidden="true"></span>
      <span v-if="active && depth === 0" class="workspace-rail-dot" aria-hidden="true"></span>
    </RouterLink>
    <div v-if="item.children" :id="`workspace-group-${item.id}`" class="workspace-menu-branch"
      :class="{ 'is-branch-open': expanded }" :inert="!expanded" :aria-hidden="expanded ? undefined : true">
      <div class="workspace-menu-branch-clip">
        <ul class="workspace-menu-list workspace-menu-list-nested">
          <WorkspaceMenuItem v-for="child in item.children" :key="child.id"
            :item="child" :depth="depth + 1" :active-path="activePath" :open-groups="openGroups"
            :route-name="routeName" :collapsed="collapsed"
            @toggle-group="emit('toggle-group', $event)" @navigate="emit('navigate')" />
        </ul>
      </div>
    </div>
  </li>
</template>
