<script setup>
import hero from '@/shared/assets/landing/hero-storefront.jpg'
import mask from '@/shared/assets/landing/hero-mask.png'
import StoryAndFlow from './StoryAndFlow.vue'
import AssistantDemo from './AssistantDemo.vue'
import DogInnShowcase from './DogInnShowcase.vue'
import WeiyemaoShowcase from './WeiyemaoShowcase.vue'
import InstitutionJoin from './InstitutionJoin.vue'
import IntroOverlay from './IntroOverlay.vue'
import './typography.css'
import './landing.css'
</script>

<template>
  <div class="landing-page">
    <div class="landing-backdrop">
      <div class="landing-hero-visual">
        <img :src="hero" width="2560" height="1440" alt="爪爪邻居门店入口" fetchpriority="high" />
      </div>
    </div>
    <section class="landing-hero" aria-labelledby="home-heading">
      <div class="shell">
        <h1 id="home-heading" tabindex="-1">出门前，<br />先订好宠物寄养</h1>
        <p>按寄养日期和宠物类型查找通过平台审核的机构，查看照护环境、服务和价格。入住后，可在订单里查看饮食和健康记录。</p>
        <RouterLink class="button button-primary landing-hero-action" to="/institutions">查找寄养机构<span class="landing-arrow" aria-hidden="true"></span></RouterLink>
      </div>
    </section>
    <div class="landing-sheet">
      <img class="landing-paper-edge" :src="mask" alt="" width="4096" height="610" fetchpriority="high" />
      <div class="landing-paper-body">
        <div class="shell">
          <StoryAndFlow />
          <AssistantDemo />
          <DogInnShowcase />
          <WeiyemaoShowcase />
          <InstitutionJoin />
        </div>
      </div>
    </div>
  </div>
  <IntroOverlay />
</template>
