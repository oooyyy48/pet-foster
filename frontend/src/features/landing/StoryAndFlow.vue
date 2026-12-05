<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { captureHomeAnchor, homeScroll, headerOffset } from './home-scroll'
import storefront from '@/shared/assets/storefront.webp'
import interior from '@/shared/assets/interior.webp'
import catRoom from '@/shared/assets/care-room.webp'

const stories = [
  ['出发前，给它挑个地方', '出门的日子定了，先看看哪些寄养机构有合适的服务和可订日期。', storefront, '爪爪邻居店面'],
  ['入住后，看看它今天怎样', '机构办理入住后，会在订单里记录宠物的饮食、精神和排便情况。你可以随时查看已提交的记录。', interior, '寄养机构室内空间'],
  ['回到家，把这段寄养收好', '离店后，订单保留这次寄养的记录。你也可以写下评价，给下一位宠物主人参考。', catRoom, '猫咪在室内休息'],
]
const steps = [
  ['选择机构和日期', '按宠物类型与寄养日期查找机构，查看环境照片、服务说明和价格。'],
  ['提交预约并完成支付', '选择宠物和套餐，确认报价并提交。机构接单后，在付款期限内使用模拟钱包支付。'],
  ['入住后查看健康记录', '到店后由机构登记入住。寄养期间在订单里查看已提交的记录，离店后可以评价。'],
]
const root = ref()
const route = useRoute()
const story = ref()
const flow = ref()
const viewport = ref()
const track = ref()
const step = ref(0)
const enhanced = ref(false)
const desktop = ref(false)
let animation
let contexts
let observer
let alive = true
let refreshFrame

function stepOffset(index) {
  return track.value.children[index].offsetLeft - track.value.firstElementChild.offsetLeft
}

function nearest(offset) {
  return steps.reduce((best, _, index) => Math.abs(offset - stepOffset(index)) < Math.abs(offset - stepOffset(best)) ? index : best, 0)
}

function trackScroll() {
  if (!animation) step.value = nearest(viewport.value.scrollLeft)
}

function goTo(index) {
  const offset = stepOffset(index)
  if (animation) {
    const trigger = animation.scrollTrigger
    const travel = track.value.scrollWidth - viewport.value.clientWidth
    trigger.refresh()
    const position = trigger.start + offset / travel * (trigger.end - trigger.start)
    const lenis = homeScroll.lenis
    lenis.resize()
    lenis.scrollTo(position, { immediate: true, force: true })
  } else {
    viewport.value.scrollTo({ left: offset, behavior: 'smooth' })
  }
}

onMounted(async () => {
  homeScroll.resetFlow = () => {
    viewport.value.scrollTo({ left: 0, behavior: 'instant' })
    step.value = 0
  }
  try {
    const [{ gsap }, { ScrollTrigger }, { default: Lenis }] = await Promise.all([
      import('gsap'), import('gsap/ScrollTrigger'), import('lenis'),
    ])
    if (!alive) return
    gsap.registerPlugin(ScrollTrigger)
    contexts = gsap.matchMedia()
    contexts.add('(prefers-reduced-motion: no-preference)', () => {
      enhanced.value = true
      root.value.classList.add('flow-enhanced')
      return () => {
        enhanced.value = false
        root.value?.classList.remove('flow-enhanced')
      }
    }, root.value)
    contexts.add('(min-width: 1024px) and (pointer: fine) and (prefers-reduced-motion: no-preference)', (context) => {
      const restoreAnchor = captureHomeAnchor(route.hash)
      root.value.classList.add('desktop-motion')
      desktop.value = true
      viewport.value.scrollLeft = 0
      const lenis = new Lenis({ autoRaf: false })
      homeScroll.lenis = lenis
      const update = (seconds) => lenis.raf(seconds * 1000)
      lenis.on('scroll', ScrollTrigger.update)
      gsap.ticker.add(update)

      const pictures = [...story.value.querySelectorAll('.story-visual img')]
      const chapters = [...story.value.querySelectorAll('article')]
      const select = context.add('selectPicture', (instant = false) => {
        const center = window.innerHeight * .52
        const index = chapters.findLastIndex((chapter) => chapter.getBoundingClientRect().top <= center)
        gsap.to(pictures, { opacity: (picture) => Number(picture === Math.max(0, index)), duration: instant ? 0 : .36, overwrite: true })
      })
      chapters.forEach((chapter) => ScrollTrigger.create({
        trigger: chapter, start: 'top 52%', onEnter: () => select(), onLeaveBack: () => select(),
      }))
      select(true)

      const travel = () => Math.max(0, track.value.scrollWidth - viewport.value.clientWidth)
      if (travel()) {
        animation = gsap.to(track.value, {
          x: () => -travel(),
          ease: 'none',
          scrollTrigger: {
            trigger: flow.value, pin: true, scrub: true,
            start: () => 'top ' + headerOffset() + 'px', end: () => '+=' + travel(),
            invalidateOnRefresh: true,
            refreshPriority: 1,
            onUpdate: ({ progress }) => { step.value = nearest(progress * travel()) },
          },
        })
      }

      function refresh() {
        cancelAnimationFrame(refreshFrame)
        refreshFrame = requestAnimationFrame(() => {
          ScrollTrigger.refresh()
          lenis.resize()
          select(true)
        })
      }

      homeScroll.refresh = refresh
      observer = new ResizeObserver(refresh)
      observer.observe(story.value)
      observer.observe(viewport.value)
      const header = document.querySelector('.site-header')
      if (header) observer.observe(header)
      document.fonts.ready.then(() => { if (alive && homeScroll.refresh === refresh) refresh() })
      if (restoreAnchor) {
        ScrollTrigger.refresh()
        restoreAnchor()
      }
      refresh()

      return () => {
        observer.disconnect()
        cancelAnimationFrame(refreshFrame)
        gsap.ticker.remove(update)
        lenis.destroy()
        homeScroll.lenis = null
        homeScroll.refresh = null
        animation = undefined
        desktop.value = false
        root.value?.classList.remove('desktop-motion')
        step.value = 0
      }
    }, root.value)
  } catch {
    contexts?.revert()
    desktop.value = false
    root.value?.classList.remove('desktop-motion')
  }
})

onUnmounted(() => {
  alive = false
  contexts?.revert()
  homeScroll.resetFlow = null
})
</script>

<template>
  <div ref="root">
    <section id="about" ref="story" class="home-section story">
      <h2 tabindex="-1">从找到寄养，到接它回家</h2>
      <div class="story-grid">
        <div class="story-copy">
          <article v-for="[title, copy, image, alt] in stories" :key="title">
            <h3>{{ title }}</h3><p>{{ copy }}</p>
            <img :src="image" :alt="alt" width="900" height="720" loading="lazy" />
          </article>
        </div>
        <div class="story-visual" aria-hidden="true">
          <img v-for="[title, , image] in stories" :key="title" :src="image" alt="" width="900" height="720" loading="lazy" />
        </div>
      </div>
    </section>
    <section id="how-it-works" ref="flow" class="home-section flow-section">
      <h2 tabindex="-1">使用流程</h2>
      <div ref="viewport" class="flow-viewport" :data-lenis-prevent="enhanced && !desktop ? '' : undefined" @scroll.passive="trackScroll">
        <ol ref="track" class="flow-track">
          <li v-for="([title, copy], index) in steps" :key="title">
            <span class="step-number">{{ index + 1 }}</span><h3>{{ title }}</h3><p>{{ copy }}</p>
          </li>
        </ol>
      </div>
      <div v-if="enhanced" class="flow-controls actions">
        <button class="button button-quiet" type="button" :disabled="step <= 0" @click="goTo(step - 1)">上一步</button>
        <span>第 {{ step + 1 }} 步，共 {{ steps.length }} 步</span>
        <button class="button button-quiet" type="button" :disabled="step >= steps.length - 1" @click="goTo(step + 1)">下一步</button>
      </div>
    </section>
  </div>
</template>
