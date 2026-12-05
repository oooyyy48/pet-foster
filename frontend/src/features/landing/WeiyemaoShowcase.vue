<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import panorama from '@/shared/assets/landing/weiyemao/panorama.webp'
import interior from '@/shared/assets/landing/weiyemao/interior.jpg'
import roomOutside from '@/shared/assets/landing/weiyemao/room-outside.jpg'
import roomInside from '@/shared/assets/landing/weiyemao/room-inside.jpg'
import stoneOne from '@/shared/assets/landing/weiyemao/stone-01.png'
import stoneTwo from '@/shared/assets/landing/weiyemao/stone-02.png'
import stoneThree from '@/shared/assets/landing/weiyemao/stone-03.png'
import grass from '@/shared/assets/landing/weiyemao/grass.png'
import { headerOffset } from './home-scroll'
import { catPose, perches } from './weiyemao-route'
import './weiyemao.css'

const chapters = [
  { title: '先探个头', copy: '我从窗边探出头，木头架子一层叠一层。先别催，让我看看第一爪该落在哪儿。', image: panorama, width: 1265, height: 791, alt: '维也猫活动区全景，窗边布置了木质猫爬架和跳台' },
  { title: '跳上猫爬架', copy: '一蹬腿，我就到了木屋门口。这个圆洞刚好够我钻进去，再露出半张脸偷看。', image: interior, width: 2048, height: 1536, alt: '一只猫从木质猫爬架上的圆洞里探头' },
  { title: '在房门口闻一闻', copy: '我沿着木门边嗅了一圈。玻璃里有暖灯，还有一根能往上爬的柱子。', image: roomOutside, width: 1944, height: 1616, alt: '从外面看猫咪寄养房，玻璃门后可见暖灯和攀爬柱' },
  { title: '挑个地方打盹', copy: '我钻进房间，跳上木台，转了两圈，把尾巴收进怀里。今天就睡这儿。', image: roomInside, width: 2048, height: 1536, alt: '猫咪寄养房内部，有木质高台和猫形开口' },
]
const stones = [stoneOne, stoneTwo, stoneThree, stoneTwo]
const frameUrls = import.meta.glob('@/shared/assets/landing/weiyemao/cat-*.png', {
  eager: true, import: 'default', query: '?url',
})
const frames = Object.keys(frameUrls).sort().map(key => frameUrls[key])
const cover = ref()
const coverImage = ref()
const coverTitle = ref()
const intro = ref()
const story = ref()
const stage = ref()
const cat = ref()
const selected = ref(0)
const sprite = ref(0)
let motion
let alive = true

onMounted(async () => {
  try {
    const [{ gsap }, { ScrollTrigger }] = await Promise.all([
      import('gsap'), import('gsap/ScrollTrigger'),
    ])
    if (!alive) return
    gsap.registerPlugin(ScrollTrigger)
    motion = gsap.matchMedia()

    motion.add('(prefers-reduced-motion: no-preference)', () => {
      gsap.fromTo(coverImage.value, { xPercent: -4, scale: 1.18 }, {
        xPercent: 4, scale: 1.10, ease: 'none',
        scrollTrigger: {
          trigger: cover.value, start: 'top bottom', end: 'bottom top', scrub: true, refreshPriority: -2,
        },
      })
      gsap.fromTo(coverTitle.value, { y: 28 }, {
        y: -28, ease: 'none',
        scrollTrigger: {
          trigger: cover.value, start: 'top bottom', end: 'bottom top', scrub: true, refreshPriority: -2,
        },
      })
      for (const text of intro.value.children) {
        gsap.fromTo(text.children, { clipPath: 'inset(0 100% 0 0)', opacity: .15 }, {
          clipPath: 'inset(0 0% 0 0)', opacity: 1, duration: .85, stagger: .12, ease: 'power2.out',
          scrollTrigger: { trigger: text, start: 'top 88%', once: true, refreshPriority: -2 },
        })
      }
    })

    motion.add('(prefers-reduced-motion: no-preference)', () => {
      const placeCat = gsap.quickSetter(cat.value, 'css')
      const lastChapter = chapters.length - 1
      const scenes = story.value.querySelectorAll('.cat-walk-scenes > li')
      const readingLine = () => (window.innerHeight + headerOffset()) / 2
      let width = 0
      let height = 0

      function render(progress) {
        const pose = catPose(progress * lastChapter, lastChapter)
        sprite.value = pose.sprite
        selected.value = pose.chapter
        placeCat({
          x: (pose.x - perches[0].x) * width / 100,
          y: (pose.y - perches[0].y) * height / 100,
          rotation: pose.rotation, scaleX: pose.direction,
        })
      }

      function measure() {
        width = stage.value.clientWidth
        height = stage.value.clientHeight
      }

      measure()
      render(0)
      ScrollTrigger.create({
        trigger: story.value,
        start: () => 'top+=' + scenes[0].offsetHeight / 2 + ' ' + readingLine() + 'px',
        end: () => 'bottom-=' + scenes[lastChapter].offsetHeight / 2 + ' ' + readingLine() + 'px',
        onUpdate: ({ progress }) => render(progress),
        onRefresh: ({ progress }) => {
          measure()
          render(progress)
        },
        refreshPriority: -2,
      })

      let refreshFrame
      const resize = new ResizeObserver(() => {
        cancelAnimationFrame(refreshFrame)
        refreshFrame = requestAnimationFrame(() => ScrollTrigger.refresh())
      })
      const main = story.value.closest('.site-main')
      if (main) resize.observe(main)
      resize.observe(stage.value)

      return () => {
        resize.disconnect()
        cancelAnimationFrame(refreshFrame)
        cat.value?.style.removeProperty('transform')
        selected.value = 0
        sprite.value = 0
      }
    })

    motion.add('(prefers-reduced-motion: no-preference)', () => {
      const figures = story.value.querySelectorAll('figure')
      figures.forEach((figure, index) => {
        gsap.fromTo(figure.querySelector('img'), { x: index % 2 === 0 ? -14 : 14, y: 20, scaleX: .72, scaleY: .58, opacity: 0 }, {
          keyframes: [
            { x: 0, y: -11, scaleX: 1.065, scaleY: 1.13, opacity: 1, duration: .31, ease: 'power2.out' },
            { y: 4, scaleX: 1.025, scaleY: .94, duration: .18, ease: 'power2.inOut' },
            { y: -2, scaleX: .99, scaleY: 1.025, duration: .14, ease: 'power2.inOut' },
            { y: 0, scaleX: 1, scaleY: 1, duration: .16, ease: 'power2.out' },
          ],
          scrollTrigger: { trigger: figure, start: 'top 92%', once: true, refreshPriority: -2 },
        })
      })
    })
    ScrollTrigger.refresh()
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
  <section id="weiyemao" class="home-section cat-showcase" aria-labelledby="weiyemao-heading">
    <div ref="cover" class="cat-cover">
      <img ref="coverImage" :src="panorama" alt="维也猫酒店活动区全景" width="1265" height="791" loading="lazy" />
      <h2 id="weiyemao-heading" ref="coverTitle" tabindex="-1">维也猫</h2>
    </div>
    <div ref="intro" class="cat-brand">
      <div>
        <h3>品牌故事</h3>
        <p>维也猫是一家落户于湖北黄石的猫咪酒店品牌，专做猫咪寄养，希望给猫咪提供五星级的住宿体验，让它们住得放松。</p>
      </div>
      <div>
        <h3>特色服务</h3>
        <p>寄养空间采用高规格消毒，饮食选用一线品牌，由有经验的员工照料猫咪。</p>
      </div>
    </div>

    <div class="cat-walk">
      <header class="cat-walk-header">
        <h3>跟着小黑猫逛维也猫</h3>
      </header>

      <div ref="story" class="cat-walk-scroll">
        <div ref="stage" class="cat-walk-route" aria-hidden="true"
          :style="{ '--first-x': perches[0].x + '%', '--first-y': perches[0].y + '%' }">
          <img v-for="({ x, y }, index) in perches" :key="index" class="cat-walk-stone"
            :class="{ 'cat-perch-visible': selected === index }" :style="{ left: x + '%', top: y + '%' }"
            :src="stones[index]" alt="" loading="lazy" />
          <img class="cat-walk-grass" :src="grass" alt="" loading="lazy" />
          <div class="cat-walk-kitten">
            <div ref="cat" class="cat-walk-pose">
              <img v-for="(frame, index) in frames" :key="frame" :src="frame"
                :class="{ 'cat-pose-visible': sprite === index }" alt="" width="600" height="520" loading="lazy" />
            </div>
          </div>
        </div>

        <ol class="cat-walk-scenes">
          <li v-for="chapter in chapters" :key="chapter.title">
            <figure>
              <img :src="chapter.image" :alt="chapter.alt" :width="chapter.width" :height="chapter.height"
                loading="lazy" decoding="async" />
              <figcaption>
                <h4>{{ chapter.title }}</h4>
                <p>{{ chapter.copy }}</p>
              </figcaption>
            </figure>
          </li>
        </ol>
      </div>
    </div>
  </section>
</template>
