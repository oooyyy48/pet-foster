<template>
  <section class="shell simple-page platform-features" aria-labelledby="platform-features-heading">
    <h1 id="platform-features-heading">三端特色功能</h1>
    <p>从预约到离店，宠物主人、寄养机构和平台各自在自己的工作区处理对应事项。</p>
    <div class="platform-feature-list">
      <section>
        <h2>宠物主人端</h2>
        <p>按寄养日期和宠物类型查找机构，比较服务和价格。提交预约后，可在订单里查看进度，以及入住期间的饮食和健康记录。</p>
        <RouterLink to="/institutions">查找寄养机构</RouterLink>
      </section>
      <section>
        <h2>寄养机构端</h2>
        <p>发布服务套餐、开放可订日期，集中处理预约、到店登记、离店和照护记录。</p>
        <RouterLink to="/#join">查看机构入驻方式</RouterLink>
      </section>
      <section>
        <h2>平台管理端</h2>
        <p>审核机构资质，跟进订单、退款和投诉，通过看板了解平台运营情况。</p>
      </section>
    </div>
  </section>
</template>

<style scoped>
.platform-features { padding-block: clamp(2.5rem, 6vw, 5rem); }
.platform-features > p { max-width: 40rem; }
.platform-feature-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: clamp(1.25rem, 4vw, 3rem);
  margin-top: 2rem;
}
.platform-feature-list section { padding-top: 1.25rem; border-top: 1px solid var(--line); }
.platform-feature-list h2 { color: var(--accent); }
.platform-feature-list p { margin-block: .5rem 1rem; }
@media (max-width: 700px) {
  .platform-feature-list { grid-template-columns: 1fr; }
}
</style>
