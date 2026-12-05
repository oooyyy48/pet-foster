<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { site } from '@/shared/config/site'
import brand from '@/shared/assets/brand.webp'
import RoleLink from './RoleLink.vue'

const footer = ref()
const revealed = ref(false)
let observer

onMounted(() => {
  observer = new IntersectionObserver(([entry]) => {
    if (!entry.isIntersecting) return
    revealed.value = true
    observer.disconnect()
  }, { threshold: .15 })
  observer.observe(footer.value)
})

onUnmounted(() => observer?.disconnect())
</script>

<template>
  <footer id="contact" ref="footer" class="site-footer" tabindex="-1">
    <div class="shell footer-columns" :class="{ 'footer-revealed': revealed }">
      <div class="footer-identity">
        <RouterLink class="footer-brand" to="/" aria-label="爪爪邻居，返回首页">
          <img :src="brand" width="49" height="49" alt="" />
          <span class="footer-reveal">{{ site.name }}</span>
        </RouterLink>
        <p class="footer-reveal">宠物寄养预约平台</p>
        <div class="footer-legal footer-reveal">
          <span v-if="site.copyright">{{ site.copyright }}</span>
          <a v-if="site.icp" href="https://beian.miit.gov.cn/">{{ site.icp }}</a>
          <span v-else>鄂ICP备2026069841号-1</span>
          <span>信息产业部备案管理系统：<a href="https://beian.miit.gov.cn/">https://beian.miit.gov.cn/</a></span>
          <a v-if="site.publicSecurityNumber" :href="site.publicSecurityUrl">{{ site.publicSecurityNumber }}</a>
        </div>
      </div>

      <nav class="footer-platform footer-reveal" aria-labelledby="footer-platform-heading">
        <h2 id="footer-platform-heading">了解平台</h2>
        <RouterLink to="/#about">平台介绍</RouterLink>
        <RouterLink :to="{ name: 'platform-features' }">三端特色功能</RouterLink>
        <RouterLink to="/institutions">查找寄养机构</RouterLink>
        <RoleLink role="ADMIN" guest-label="管理员登录" member-label="进入管理后台" />
      </nav>

      <div class="footer-support footer-reveal">
        <RouterLink class="footer-join" to="/#join">加入我们<span aria-hidden="true"></span></RouterLink>
        <section class="footer-contact" aria-labelledby="footer-contact-heading">
          <h2 id="footer-contact-heading">
            <a v-if="site.email" :href="'mailto:' + site.email">联系我们</a>
            <a v-else-if="site.phone" :href="'tel:' + site.phone">联系我们</a>
            <RouterLink v-else to="/#ai-assistant">联系我们</RouterLink>
          </h2>
          <a v-if="site.email" :href="'mailto:' + site.email">{{ site.email }}</a>
          <a v-if="site.phone" :href="'tel:' + site.phone">{{ site.phone }}</a>
          <p v-if="!site.email && !site.phone">通过 AI 客服咨询</p>
        </section>
      </div>
    </div>
  </footer>
</template>

<style scoped>
.site-footer {
  position: relative;
  z-index: 1;
  padding-block: clamp(2.2rem, 5vw, 4.2rem);
  background: var(--tint);
  border-top: 1px solid var(--line);
}
.footer-columns {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr) minmax(0, 1fr);
  gap: clamp(1.5rem, 4vw, 4rem);
}
.footer-brand {
  width: fit-content;
  display: flex;
  align-items: center;
  gap: .5rem;
  color: var(--accent);
  font-size: 1.4rem;
  font-weight: 750;
  text-decoration: none;
}
.footer-brand img { flex: none; border-radius: .5rem; }
.footer-identity p { margin-top: .55rem; }
.footer-legal {
  display: grid;
  justify-items: start;
  gap: .2rem;
  margin-top: 1.2rem;
  color: var(--muted);
  font-size: .85rem;
  overflow-wrap: anywhere;
}
.footer-platform, .footer-support {
  display: grid;
  align-content: start;
  justify-items: start;
  gap: .55rem;
  padding-top: .65rem;
}
.footer-platform h2, .footer-contact h2, .footer-join {
  color: var(--accent);
  font-size: 1.1rem;
  font-weight: 750;
}
.footer-platform h2 { margin-bottom: .2rem; }
.footer-platform a, .footer-support a { text-decoration: none; }
.footer-platform a:hover, .footer-support a:hover { text-decoration: underline; }
.footer-join { display: inline-flex; align-items: center; gap: .55rem; }
.footer-join span { width: .48rem; height: .48rem; border-top: 1.5px solid; border-right: 1.5px solid; rotate: 45deg; }
.footer-contact {
  display: grid;
  justify-items: start;
  gap: .45rem;
  margin-top: .35rem;
  overflow-wrap: anywhere;
}
.footer-contact > :is(a, p) { color: var(--muted); }
.footer-platform { --reveal-delay: .1s; }
.footer-support { --reveal-delay: .19s; }

@media (max-width: 700px) {
  .footer-columns { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.4rem 1rem; }
  .footer-identity { grid-column: 1 / -1; padding-bottom: 1.3rem; border-bottom: 1px solid var(--line); }
  .footer-platform, .footer-support { padding-top: 0; }
  .footer-legal { margin-top: .8rem; }
}
</style>
