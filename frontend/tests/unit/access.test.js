import { describe, expect, it } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { resolveRedirect } from '@/app/router/access'

const component = { render: () => null }
const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/', component },
    { path: '/account/orders', component, meta: { roles: ['CUSTOMER'] } },
    { path: '/admin/dashboard', component, meta: { roles: ['ADMIN'] } },
    { path: '/login', component, meta: { guestOnly: true } },
    { path: '/:pathMatch(.*)*', component, meta: { system: true } },
  ],
})

describe('login destinations', () => {
  it('keeps query and hash on a registered path for the signed-in role', () => {
    expect(resolveRedirect(router, '/account/orders?page=2#results', 'CUSTOMER')).toBe('/account/orders?page=2#results')
    expect(resolveRedirect(router, '/#join', 'ADMIN')).toBe('/#join')
  })

  it.each(['/admin/dashboard', '/login', '/missing', 'https://example.org', '//example.org', '/\\example.org', ['/account/orders']])(
    'rejects unsuitable redirect %j', (path) => {
      expect(resolveRedirect(router, path, 'CUSTOMER')).toBeNull()
    },
  )
})
