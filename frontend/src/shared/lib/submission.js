export function requestId() {
  return globalThis.crypto.randomUUID?.() || 'web-' + Array.from(
    globalThis.crypto.getRandomValues(new Uint32Array(4)),
    (value) => value.toString(16).padStart(8, '0'),
  ).join('')
}

export function submission() {
  let snapshot
  let key
  return {
    clear() { snapshot = undefined },
    for(data) {
      const next = JSON.stringify(data)
      if (next !== snapshot) {
        snapshot = next
        key = requestId()
      }
      return { ...data, requestId: key }
    },
  }
}
