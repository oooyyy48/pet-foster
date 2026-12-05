<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import RoleLink from '@/app/layouts/RoleLink.vue'
import { useSessionStore } from '@/features/auth/session.store'
import welcomeCat from '@/shared/assets/landing/join-welcome-cat.png'
import guideHusky from '@/shared/assets/landing/join-guide-husky.png'

const session = useSessionStore()
const section = ref()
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
      gsap.timeline({
        defaults: { ease: 'expo.out', clearProps: 'transform,opacity' },
        scrollTrigger: { trigger: section.value, start: 'top 85%', once: true, refreshPriority: -3 },
      })
        .from('.join-heading span', { y: 14, opacity: .45, duration: .55, stagger: .09 })
        .from('.join-cat', { y: 26, opacity: .2, duration: .62 }, .15)
        .from('.join-husky', { x: -22, opacity: .2, duration: .62 }, .29)
    }, section.value)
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
  <section id="join" ref="section" class="home-section join-section" aria-labelledby="join-heading">
    <h2 id="join-heading" class="join-heading" tabindex="-1">
      <span>想提供寄养服务？</span><span>还等什么！现在就加入我们！</span>
    </h2>
    <div class="join-scene">
      <img class="join-cat" :src="welcomeCat" alt="" width="824" height="1080" loading="lazy" decoding="async" />
      <div class="join-guide">
        <img class="join-husky" :src="guideHusky" alt="" width="824" height="1080" loading="lazy" decoding="async" />
        <div class="join-actions">
          <RouterLink v-if="!session.account" class="button button-primary"
            :to="{ name: 'register', query: { role: 'INSTITUTION', redirect: '/institution/onboarding' } }">申请入驻</RouterLink>
          <RoleLink class="button button-quiet" role="INSTITUTION" guest-label="机构登录" member-label="进入机构工作区" />
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.join-section {
  margin-top: clamp(1.25rem, 3vw, 2.75rem);
  padding-block: clamp(2rem, 5vw, 4.25rem) clamp(.75rem, 2.5vw, 2rem);
}
.join-heading {
  width: fit-content;
  margin-inline: auto;
  text-align: center;
  color: var(--accent);
  font-size: clamp(1.55rem, 3.7vw, 3.15rem);
  line-height: 1.23;
  letter-spacing: -.012em;
}
.join-heading:focus-visible { border-radius: .25rem; outline-offset: .45rem; }
.join-heading span { display: block; }
.join-heading span:first-child {
  margin-bottom: .38em;
  color: var(--ink);
  font-family: var(--font-reading);
  font-size: .68em;
  font-weight: 600;
  letter-spacing: 0;
}
.join-scene {
  display: flex;
  justify-content: center;
  align-items: end;
  gap: clamp(.75rem, 4vw, 4rem);
  margin-top: clamp(.65rem, 2vw, 1.6rem);
}
.join-scene img { height: auto; }
.join-cat { width: clamp(8.5rem, 24vw, 17.75rem); }
.join-guide {
  display: flex;
  align-items: center;
  gap: clamp(.2rem, .9vw, .75rem);
}
.join-husky { width: clamp(7.5rem, 22vw, 16.5rem); }
.join-actions { display: flex; gap: clamp(.3rem, 1vw, .8rem); }
.join-actions .button { border-radius: 999px; white-space: nowrap; }
.join-actions .button-quiet { background: var(--surface); }
.join-actions .button-quiet:hover { background: var(--accent-soft); }

@media (max-width: 700px) {
  .join-scene { flex-direction: column; align-items: center; gap: 0; }
  .join-cat { width: clamp(9.25rem, 40vw, 12rem); }
  .join-husky { width: clamp(5rem, 31vw, 10.5rem); }
  .join-actions .button { padding-inline: clamp(.4rem, 2vw, .85rem); font-size: .875rem; }
}
</style>
