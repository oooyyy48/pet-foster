import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { effectScope, nextTick, reactive } from 'vue'
import { useFinanceLedger } from '@/features/wallet/useFinanceLedger'

const { useRoute, useRouter } = vi.hoisted(() => ({ useRoute: vi.fn(), useRouter: vi.fn() }))
vi.mock('vue-router', () => ({ useRoute, useRouter }))

let scope, route, push
beforeEach(() => {
  scope = effectScope()
  route = reactive({ query: { from: '2026-12-01', page: '3' }, fullPath: '/institution/wallet?page=3' })
  push = vi.fn()
  useRoute.mockReturnValue(route)
  useRouter.mockReturnValue({ resolve: () => ({ fullPath: '/institution/wallet' }), push })
})
afterEach(() => scope.stop())

it('starts order searches from page one and preserves the criteria when paging', async () => {
  const ledger = scope.run(() => useFinanceLedger(vi.fn(), { institutionWallet: true }))
  ledger.change('orderNo', 'PF-abc')
  await ledger.apply()
  expect(push).toHaveBeenCalledWith({ query: { from: '2026-12-01', orderNo: 'PF-abc' } })
  route.query = push.mock.calls[0][0].query
  expect(ledger.toPage(2).query).toEqual({ from: '2026-12-01', orderNo: 'PF-abc', page: 2 })
  await ledger.reset()
  expect(push).toHaveBeenLastCalledWith({ query: {} })
})

it('clears settlement data on switching views and resets only the withdrawal filters', async () => {
  const fetch = vi.fn().mockResolvedValueOnce({ items: [{ id: 1 }] }).mockImplementation(() => new Promise(() => {}))
  const ledger = scope.run(() => useFinanceLedger(fetch, { institutionWallet: true }))
  await Promise.resolve()
  await nextTick()
  expect(ledger.visible.value.items).toHaveLength(1)
  route.query = { view: 'withdrawals', from: '2026-12-01', orderNo: 'ignored' }
  await nextTick()
  expect(ledger.visible.value).toBeNull()
  expect(fetch.mock.lastCall[0]).toEqual({ view: 'withdrawals', from: '2026-12-01', page: 1 })
  await ledger.reset()
  expect(push).toHaveBeenLastCalledWith({ query: { view: 'withdrawals' } })
})
