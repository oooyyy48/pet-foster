export const roleHome = {
  CUSTOMER: '/account',
  INSTITUTION: '/institution/dashboard',
  ADMIN: '/admin/dashboard',
}

export const roleName = {
  CUSTOMER: '宠物主人',
  INSTITUTION: '寄养机构',
  ADMIN: '管理员',
}

export function loginTarget(path, reason) {
  return { name: 'login', query: { redirect: path, reason }, replace: true }
}

export function resolveRedirect(router, value, role) {
  // Disallow characters that browsers may strip or normalize during navigation.
  // eslint-disable-next-line no-control-regex
  if (typeof value !== 'string' || !/^\/(?![/\\])/.test(value) || /[\\\u0000-\u001f\u007f]/.test(value)) {
    return null
  }
  const target = router.resolve(value)
  const registered = target.matched.length && !target.meta.system && !target.meta.guestOnly
  if (!registered || (role && target.meta.roles && !target.meta.roles.includes(role))) return null
  return target.fullPath
}
