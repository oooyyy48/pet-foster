import { onMounted, onUnmounted } from 'vue'
import { init, use } from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { DataZoomComponent, GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([BarChart, LineChart, PieChart, GridComponent, TooltipComponent, DataZoomComponent, CanvasRenderer])

export const chartColors = ['#41684b', '#b26a35', '#476486']
export const chartFocusInk = '#263d2b'

export function chartMotion(reduce, count, bars = false) {
  const dense = count > 120
  return {
    animation: !reduce,
    animationDuration: reduce ? 0 : dense ? 300 : 460,
    animationDurationUpdate: reduce ? 0 : dense ? 160 : 240,
    animationEasing: 'cubicOut',
    animationEasingUpdate: 'cubicOut',
    animationDelay: bars && !reduce ? index => Math.min(index * 4, 38) : 0,
    stateAnimation: { duration: reduce ? 0 : 120, easing: 'cubicOut' },
  }
}

export function useReportChart(host, render, onPoint) {
  let chart
  let observer
  let media
  let resizeFrame = 0
  const rerender = () => render(chart, media.matches, true)

  onMounted(() => {
    media = window.matchMedia('(prefers-reduced-motion: reduce)')
    chart = init(host.value)
    render(chart, media.matches, true)
    if (onPoint) chart.on('click', onPoint)
    media.addEventListener('change', rerender)
    observer = new ResizeObserver(() => {
      cancelAnimationFrame(resizeFrame)
      resizeFrame = requestAnimationFrame(() => {
        const { clientWidth, clientHeight } = host.value || {}
        // The observer also fires when first attached. Resizing an unchanged canvas would finish its entrance early.
        if (chart && clientWidth && clientHeight && (clientWidth !== chart.getWidth() || clientHeight !== chart.getHeight())) {
          chart.resize()
        }
      })
    })
    observer.observe(host.value)
  })
  onUnmounted(() => {
    media?.removeEventListener('change', rerender)
    observer?.disconnect()
    cancelAnimationFrame(resizeFrame)
    chart?.dispose()
    chart = undefined
  })

  return {
    update: () => { if (chart) render(chart, media.matches, false) },
    instance: () => chart,
  }
}
