const env = import.meta.env

function httpsUrl(value, hostname) {
  try {
    const url = new URL(value)
    if (url.protocol === 'https:' && url.hostname === hostname) return url.href
  } catch {
    return ''
  }
  return ''
}

const publicSecurityNumber = env.VITE_PUBLIC_SECURITY_NUMBER?.trim()
const publicSecurityUrl = httpsUrl(env.VITE_PUBLIC_SECURITY_URL, 'beian.mps.gov.cn')

export const site = {
  name: '爪爪邻居',
  email: env.VITE_PUBLIC_CONTACT_EMAIL?.trim(),
  phone: env.VITE_PUBLIC_CONTACT_PHONE?.trim(),
  copyright: env.VITE_PUBLIC_COPYRIGHT?.trim(),
  icp: env.VITE_PUBLIC_ICP?.trim(),
  publicSecurityNumber: publicSecurityUrl ? publicSecurityNumber : '',
  publicSecurityUrl,
}
