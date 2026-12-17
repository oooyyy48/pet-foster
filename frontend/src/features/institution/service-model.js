export const maxCapacity = 2147483647
export const maxImagesPerGroup = 6
const imageMimeTypes = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp'])

export function selectImages(files, currentCount) {
  const all = Array.from(files)
  const valid = all.filter((file) => !file.type || imageMimeTypes.has(file.type.toLowerCase()))
  const accepted = valid.slice(0, Math.max(0, maxImagesPerGroup - currentCount))
  return { accepted, unsupported: all.length - valid.length, overLimit: valid.length > accepted.length }
}

export function listQuery(query) {
  return Object.fromEntries(['page', 'q', 'pet', 'sort', 'status'].filter(key => query[key]).map(key => [key, query[key]]))
}

export function serviceStats(items) {
  const active = items.filter(item => item.status === 'ACTIVE')
  const days = active.reduce((sum, item) => sum + (item.bookableDays ?? 0), 0)
  return {
    all: items.length,
    active: active.length,
    inactive: items.length - active.length,
    uncovered: active.filter(item => !item.bookableDays),
    coverage: active.length ? Math.round(days / (30 * active.length) * 100) : null,
  }
}

export function filterServices(items, { status, pet, q, sort }) {
  const keyword = q.trim().toLowerCase()
  const result = items.filter(item => {
    if (pet && item.petSpecies !== pet) return false
    if (status === 'active' && item.status !== 'ACTIVE') return false
    if (status === 'inactive' && item.status === 'ACTIVE') return false
    if (status === 'uncovered' && (item.status !== 'ACTIVE' || item.bookableDays)) return false
    return !keyword || [item.name, item.description].some(text => text?.toLowerCase().includes(keyword))
  })
  if (sort === 'low') result.sort((a, b) => a.nightlyPrice - b.nightlyPrice)
  if (sort === 'high') result.sort((a, b) => b.nightlyPrice - a.nightlyPrice)
  if (sort === 'days') result.sort((a, b) => a.bookableDays - b.bookableDays)
  return result
}

export function serviceErrors(form) {
  const errors = {}
  if (!form.name.trim()) errors.name = '请填写套餐名称'
  if (!form.petSpecies) errors.petSpecies = '请选择宠物类型'
  if (!/^\d{1,8}(\.\d{1,2})?$/.test(form.nightlyPrice) || Number(form.nightlyPrice) <= 0) {
    errors.nightlyPrice = '请输入 0.01 至 99,999,999.99 元，最多两位小数'
  }
  if (!Number.isInteger(form.defaultCapacity) || form.defaultCapacity < 0 || form.defaultCapacity > maxCapacity) {
    errors.defaultCapacity = '请输入 0 至 2,147,483,647 的整数'
  }
  if (!form.description.trim()) errors.description = '请填写套餐包含的服务'
  if (form.customRule) {
    for (const field of ['beforeCheckInRatio', 'afterCheckInRatio']) {
      const value = form[field]
      if (!Number.isFinite(value) || value < 0 || value > 1) errors[field] = '请输入 0 到 1 之间的比例'
    }
  }
  return errors
}

export function servicePayload(form, imageIds = {}) {
  const { name, petSpecies, nightlyPrice, defaultCapacity, description, customRule, beforeCheckInRatio, afterCheckInRatio } = form
  return {
    name: name.trim(), petSpecies, nightlyPrice: String(nightlyPrice), defaultCapacity, description: description.trim(),
    cancellationRuleOverride: customRule ? { beforeCheckInRatio, afterCheckInRatio } : null,
    environmentFileIds: imageIds.environment ?? [],
    foodFileIds: imageIds.food ?? [],
  }
}
