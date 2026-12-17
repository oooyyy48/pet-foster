import { expect, it, vi } from 'vitest'
import { filterServices, listQuery, selectImages, serviceErrors, servicePayload, serviceStats } from '@/features/institution/service-model'
import { listServices } from '@/features/institution/api'
import { http } from '@/shared/api/http'

vi.mock('@/shared/api/http', () => ({ http: { get: vi.fn() } }))

const items = [
  { id: '1', name: '猫咪房', petSpecies: 'CAT', status: 'ACTIVE', nightlyPrice: '100.00', bookableDays: 18 },
  { id: '2', name: 'VIP', description: '猫咪陪玩', petSpecies: 'CAT', status: 'ACTIVE', nightlyPrice: '89.00', bookableDays: 0 },
  { id: '3', name: '小型犬', petSpecies: 'DOG', status: 'INACTIVE', nightlyPrice: '20.00', bookableDays: 30 },
]

it('loads every API page, keeping the archive flag and abort signal', async () => {
  const signal = new AbortController().signal
  http.get.mockResolvedValueOnce({ total: 3, items: items.slice(0, 2), pageSize: 2 })
    .mockResolvedValueOnce({ total: 3, items: items.slice(2), pageSize: 2 })
  expect(await listServices(true, signal)).toEqual(items)
  expect(http.get).toHaveBeenLastCalledWith('/institution/services', { params: { page: 2, pageSize: 100, archived: true }, signal })
})

it('calculates coverage over active packages only and distinguishes no data from zero capacity', () => {
  expect(serviceStats(items)).toEqual({ all: 3, active: 2, inactive: 1, coverage: 30, uncovered: [items[1]] })
  expect(serviceStats([items[2]]).coverage).toBeNull()
  expect(serviceStats([items[1]]).coverage).toBe(0)
})

it('combines filters, sorts numeric prices and leaves the original order untouched', () => {
  expect(filterServices(items, { q: '猫咪', pet: 'CAT', status: 'active', sort: 'low' })).toEqual([items[1], items[0]])
  expect(filterServices(items, { q: ' vip ', status: 'uncovered' })).toEqual([items[1]])
  expect(filterServices(items, { q: 'VIP', pet: 'DOG' })).toEqual([])
  expect(filterServices(items, { q: '', status: 'inactive' })).toEqual([items[2]])
  expect(items[0].id).toBe('1')
  expect(listQuery({ q: '猫', page: '2', checkIn: '2026-12-15' })).toEqual({ q: '猫', page: '2' })
})

const valid = { name: ' 猫咪房 ', petSpecies: 'CAT', nightlyPrice: '0.01', description: ' 陪玩 ', defaultCapacity: 0 }
it('checks required fields, positive prices, integer capacity and custom ratios', () => {
  expect(serviceErrors(valid)).toEqual({})
  const errors = serviceErrors({ ...valid, name: ' ', petSpecies: '', description: ' ', nightlyPrice: '0.00',
    defaultCapacity: 2.3, customRule: true, beforeCheckInRatio: '', afterCheckInRatio: 1.01 })
  expect(Object.keys(errors)).toHaveLength(7)
  expect(serviceErrors({ ...valid, nightlyPrice: '99.999' }).nightlyPrice).toBeTruthy()
  expect(serviceErrors({ ...valid, defaultCapacity: 2147483648 }).defaultCapacity).toBeTruthy()
})

it('trims text and preserves zero ratios only for a custom policy', () => {
  const form = { ...valid, customRule: true, beforeCheckInRatio: 1, afterCheckInRatio: 0 }
  expect(serviceErrors(form)).toEqual({})
  expect(servicePayload(form)).toEqual({ ...valid, name: '猫咪房', description: '陪玩',
    cancellationRuleOverride: { beforeCheckInRatio: 1, afterCheckInRatio: 0 },
    environmentFileIds: [], foodFileIds: [] })
  expect(servicePayload({ ...form, customRule: false }).cancellationRuleOverride).toBeNull()
})

it('sends each image group independently', () => {
  expect(servicePayload({ ...valid, customRule: false }, { environment: ['11', '12'], food: ['21'] }))
    .toMatchObject({ environmentFileIds: ['11', '12'], foodFileIds: ['21'] })
})

it('keeps only supported images within the remaining group capacity', () => {
  const files = [
    { name: 'room.png', type: 'image/png' },
    { name: 'plan.pdf', type: 'application/pdf' },
    { name: 'meal.webp', type: 'image/webp' },
    { name: 'extra.jpg', type: 'image/jpeg' },
    { name: 'no-type', type: '' },
  ]
  const result = selectImages(files, 3)
  expect(result.accepted.map((file) => file.name)).toEqual(['room.png', 'meal.webp', 'extra.jpg'])
  expect(result.unsupported).toBe(1)
  expect(result.overLimit).toBe(true)
  expect(selectImages(files, 6)).toMatchObject({ accepted: [], unsupported: 1, overLimit: true })
})
