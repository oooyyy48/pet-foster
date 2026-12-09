import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { DEFAULT_CENTER, loadAmap } from './amap'
import { createWheelZoom } from './wheel-zoom'
import { cancelZoom } from './zoom-animation'

export function useAmap(host, options = {}) {
  const map = shallowRef(null)
  const sdk = shallowRef(null)
  const pending = ref(true)
  const failed = ref(false)
  let instance
  let generation = 0
  let stopWaiting
  let observer
  let detachWheel

  function dispose() {
    generation++
    stopWaiting?.()
    observer?.disconnect()
    observer = undefined
    detachWheel?.()
    detachWheel = undefined
    if (instance) cancelZoom(instance)
    map.value = null
    instance?.destroy()
    instance = null
  }

  async function retry() {
    dispose()
    const attempt = generation
    failed.value = false
    pending.value = true
    try {
      const AMap = await loadAmap()
      if (attempt !== generation || !host.value) return
      const current = new AMap.Map(host.value, {
        zoom: 4, center: DEFAULT_CENTER, viewMode: '2D',
        // The SDK's own wheel controller ignores the deltas a mouse sends while
        // still swallowing page scroll, so wheel zoom lives in wheel-zoom.js.
        scrollWheel: false, zoomEnable: true, dragEnable: true,
        ...options,
      })
      instance = current
      await new Promise((resolve, reject) => {
        function stop() {
          current.off('complete', complete)
          clearTimeout(timer)
          stopWaiting = undefined
        }
        function complete() { stop(); resolve() }
        const timer = setTimeout(() => { stop(); reject(new Error('底图加载超时')) }, 8000)
        stopWaiting = () => { stop(); resolve() }
        current.on('complete', complete)
      })
      if (attempt !== generation) return
      sdk.value = AMap
      map.value = instance
      if (host.value) detachWheel = createWheelZoom(current)(host.value)
      if (typeof ResizeObserver !== 'undefined') {
        observer = new ResizeObserver(() => {
          if (host.value?.clientWidth) instance?.resize?.()
        })
        observer.observe(host.value)
      }
    } catch {
      if (attempt !== generation) return
      instance?.destroy()
      instance = null
      failed.value = true
    } finally {
      if (attempt === generation) pending.value = false
    }
  }

  onMounted(retry)
  onBeforeUnmount(dispose)
  return { map, sdk, pending, failed, retry }
}
