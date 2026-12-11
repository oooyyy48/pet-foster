import { onScopeDispose, ref, shallowRef, watch } from 'vue'
import { isCanceled } from '@/shared/api/http'

export function useRead(source, fetch, { keepDataOnReload = false, keepDataOnChange = false } = {}) {
  const data = shallowRef(null)
  const dataSource = shallowRef(null)
  const error = shallowRef(null)
  const pending = ref(true)
  const attempt = ref(0)
  watch([source, attempt], async ([value], [previous], cleanup) => {
    const controller = new AbortController()
    cleanup(() => controller.abort())
    if (value === previous ? !keepDataOnReload : !keepDataOnChange) {
      data.value = null
      dataSource.value = null
    }
    error.value = null
    pending.value = true
    try {
      const result = await fetch(value, controller.signal)
      if (!controller.signal.aborted) {
        dataSource.value = value
        data.value = result
      }
    } catch (cause) {
      if (!isCanceled(cause) && !controller.signal.aborted) error.value = cause
    } finally {
      if (!controller.signal.aborted) pending.value = false
    }
  }, { immediate: true })
  return { data, dataSource, error, pending, reload: () => { attempt.value++ } }
}

export function useWrite() {
  const error = shallowRef(null)
  const pending = ref(false)
  const notice = ref('')
  const controller = new AbortController()
  onScopeDispose(() => controller.abort())

  async function run(action, success = '') {
    if (pending.value) return
    error.value = null
    notice.value = ''
    pending.value = true
    try {
      const result = await action(controller.signal)
      if (!controller.signal.aborted) {
        notice.value = success
        return result
      }
    } catch (cause) {
      if (!isCanceled(cause) && !controller.signal.aborted) error.value = cause
    } finally {
      pending.value = false
    }
  }

  return { error, pending, notice, run }
}
