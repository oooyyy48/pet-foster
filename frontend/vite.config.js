import { fileURLToPath, URL } from 'node:url'

import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const amapPrefix = '/_AMapService'
  const amapProxy = (target) => ({
    target,
    changeOrigin: true,
    rewrite: (path) => {
      const request = new URL(path.slice(amapPrefix.length), target)
      request.searchParams.set('jscode', env.AMAP_SECURITY_JS_CODE)
      return request.pathname + request.search
    },
  })
  return {
    plugins: [vue()],
    resolve: {
      alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
    },
    server: {
      proxy: {
        '/api/v1': { target: env.API_PROXY_TARGET || 'http://127.0.0.1:8080', ws: true },
        ...(env.AMAP_SECURITY_JS_CODE ? {
          [amapPrefix + '/v4/map/styles']: amapProxy('https://webapi.amap.com'),
          [amapPrefix + '/v3/vectormap']: amapProxy('https://fmap01.amap.com'),
          [amapPrefix + '/']: amapProxy('https://restapi.amap.com'),
        } : {}),
      },
    },
    build: {
      rolldownOptions: {
        output: {
          codeSplitting: {
            groups: [{ name: 'chart-renderer', test: /[\\/]node_modules[\\/]zrender[\\/]/ }],
          },
        },
      },
    },
    test: { include: ['tests/unit/**/*.test.js'] },
  }
})
