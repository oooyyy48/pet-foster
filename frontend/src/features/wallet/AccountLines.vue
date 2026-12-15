<template>
  <svg class="account-lines" viewBox="0 0 500 230" preserveAspectRatio="none" aria-hidden="true">
    <path v-for="n in 24" :key="n" :d="`M -30 ${128+n*7} C 180 ${342-n*5} 275 ${-150+n*12} 540 ${38+n*7}`" />
  </svg>
</template>

<style scoped>
.account-lines {
  position: absolute; bottom: 0; right: 0; width: 100%; height: 100%; z-index: -1;
  fill: none; stroke: #d3f7c3; stroke-width: .8; opacity: .16; pointer-events: none;
}
</style>
