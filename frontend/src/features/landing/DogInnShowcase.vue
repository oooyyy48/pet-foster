<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import interior from '@/shared/assets/landing/doginn-interior.jpg'
import service01 from '@/shared/assets/landing/doginn-01.jpg'
import service02 from '@/shared/assets/landing/doginn-02.jpg'
import service03 from '@/shared/assets/landing/doginn-03.jpg'
import service04 from '@/shared/assets/landing/doginn-04.jpg'
import service05 from '@/shared/assets/landing/doginn-05.jpg'
import service06 from '@/shared/assets/landing/doginn-06.jpg'
import service07 from '@/shared/assets/landing/doginn-07.jpg'
import { captureHomeAnchor, headerOffset, homeScroll } from './home-scroll'

const route = useRoute()
const room = ref()
const roomImage = ref()
const story = ref()
const gallery = ref()
const viewport = ref()
const track = ref()
const pinned = ref(false)
let motion
let alive = true

const services = [
  [service01, 'DogInn 寄养及美容服务海报'],
  [service02, '宠物美容流程，包括梳毛、冲凉、吹毛和修剪'],
  [service03, '白色犬只的美容前后对比'],
  [service04, 'Oreo 的基础冲凉前后对比'],
  [service05, 'Tiger 的手剪美容前后对比'],
  [service06, 'Pancake 的手剪美容前后对比'],
  [service07, 'Niko 的基础洗护前后对比'],
]

onMounted(async () => {
  try {
    const [{ gsap }, { ScrollTrigger }] = await Promise.all([
      import('gsap'), import('gsap/ScrollTrigger'),
    ])
    if (!alive) return
    gsap.registerPlugin(ScrollTrigger)
    motion = gsap.matchMedia()

    motion.add('(prefers-reduced-motion: no-preference)', () => {
      gsap.fromTo(roomImage.value, { yPercent: -6 }, {
        yPercent: 6,
        ease: 'none',
        scrollTrigger: {
          trigger: room.value, start: 'top bottom', end: 'bottom top', scrub: true, refreshPriority: -1,
        },
      })
      gsap.fromTo(story.value.children, { opacity: 0, y: 18 }, {
        opacity: 1, y: 0, duration: .65, stagger: .12, ease: 'expo.out',
        scrollTrigger: { trigger: story.value, start: 'top 86%', once: true, refreshPriority: -1 },
      })
    })

    motion.add('(min-width: 1024px) and (min-height: 560px) and (pointer: fine) and (prefers-reduced-motion: no-preference)', () => {
      const restoreAnchor = captureHomeAnchor(route.hash)
      const travel = () => Math.max(0, track.value.scrollWidth - viewport.value.clientWidth)

      viewport.value.scrollLeft = 0
      pinned.value = true
      gallery.value.classList.add('doginn-gallery-pinned')
      gsap.to(track.value, {
        x: () => -travel(),
        ease: 'none',
        scrollTrigger: {
          trigger: gallery.value,
          pin: true,
          scrub: true,
          start: () => 'top ' + (headerOffset() + 14) + 'px',
          end: () => '+=' + travel(),
          invalidateOnRefresh: true,
          refreshPriority: -1,
        },
      })
      ScrollTrigger.refresh()
      homeScroll.refresh?.()

      const restoreFrame = restoreAnchor && requestAnimationFrame(restoreAnchor)
      return () => {
        cancelAnimationFrame(restoreFrame)
        gallery.value?.classList.remove('doginn-gallery-pinned')
        pinned.value = false
      }
    })
  } catch {
    motion?.revert()
  }
})

onUnmounted(() => {
  alive = false
  motion?.revert()
})
</script>

<template>
  <section class="home-section partner-showcase" aria-labelledby="partners-heading">
    <h2 id="partners-heading">入驻品牌</h2>
    <article aria-labelledby="doginn-heading">
      <div ref="room" class="doginn-room">
        <img ref="roomImage" :src="interior" width="960" height="640" alt="DogInn 狗狗酒店内景，宽敞过道两侧设有独立房间" loading="lazy" decoding="async" />
        <h3 id="doginn-heading" lang="en">DogInn</h3>
      </div>

      <div ref="story" class="doginn-story">
        <div>
          <h4>品牌故事</h4>
          <p>DogInn 是一家已在中国香港开设门店的狗狗酒店品牌。品牌以五星级服务为理念，提供狗狗寄养、宠物美容，并销售宠物用品。</p>
        </div>
        <div>
          <h4>特色服务</h4>
          <p>提供舒适的狗狗寄养环境，另设宠物美容和 SPA 服务。</p>
        </div>
      </div>

      <div ref="gallery" class="doginn-gallery">
        <div class="doginn-gallery-heading">
          <p id="doginn-gallery-hint">{{ pinned ? '向下滚动浏览' : '左右滑动浏览' }}</p>
        </div>
        <div ref="viewport" class="doginn-gallery-viewport" role="region" aria-labelledby="doginn-gallery-heading"
          aria-describedby="doginn-gallery-hint" :tabindex="pinned ? undefined : 0" :data-lenis-prevent="pinned ? undefined : ''">
          <ol ref="track" class="doginn-gallery-track">
            <li v-for="[src, alt] in services" :key="src">
              <img :src="src" :alt="alt" width="1080" height="1350" loading="lazy" decoding="async" />
            </li>
          </ol>
        </div>
      </div>
    </article>
  </section>
</template>
