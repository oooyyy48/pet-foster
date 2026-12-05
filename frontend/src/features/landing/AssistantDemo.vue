<script setup>
import { nextTick, onMounted, onUnmounted, ref } from 'vue'

const avatar = import.meta.env.BASE_URL + 'cartoon-avatar.png'
const scenes = [
  ['入住准备', '第一次送猫咪寄养，入住前要准备什么？', '请提前和机构确认疫苗记录、常用食物和特殊照护要求，再按约定时间办理入住。'],
  ['预约进度', '我的预约，机构接单了吗？', '这笔示例预约目前是「待机构确认」。你可以在订单详情查看最新进度。'],
  ['取消与退款', '行程变了，已经支付的预约怎么申请退款？', '请在订单详情查看申请退款入口。提交申请后，可在退款记录里查看审核结果和批准金额。'],
]
const longestText = (column) => scenes.reduce((longest, scene) => scene[column].length > longest.length ? scene[column] : longest, '')
const questionSpace = longestText(1)
const replySpace = longestText(2)
const panel = ref()
const question = ref()
const answer = ref()
const selected = ref(0)
const visibleReply = ref(null)
const waiting = ref(false)
const preference = window.matchMedia('(prefers-reduced-motion: reduce)')
let animation
let trigger
let gsap
let alive = true
let started = false
let revision = 0

function finish() {
  animation?.kill()
  animation = undefined
  waiting.value = false
  visibleReply.value = null
  for (const element of [question.value, answer.value]) {
    element?.style.removeProperty('opacity')
    element?.style.removeProperty('transform')
  }
}

function cancelPlayback() {
  revision++
  finish()
}

async function play(index = selected.value) {
  const turn = ++revision
  started = true
  finish()
  selected.value = index
  await nextTick()
  if (!alive || turn !== revision || preference.matches || !gsap) return

  const letters = Array.from(scenes[index][2])
  const progress = { count: 0 }
  visibleReply.value = ''
  animation = gsap.timeline({ onComplete: finish })
    .fromTo(question.value,
      { opacity: 0, x: 14, y: 7, scale: .96 },
      { opacity: 1, x: 0, y: 0, scale: 1, duration: .34, ease: 'back.out(1.25)' })
    .call(() => { waiting.value = true }, [], .3)
    .fromTo(answer.value,
      { opacity: 0, x: -12, y: 6, scale: .97 },
      { opacity: 1, x: 0, y: 0, scale: 1, duration: .38, ease: 'back.out(1.12)' }, .3)
    .call(() => { waiting.value = false }, [], .76)
    .to(progress, {
      count: letters.length,
      duration: letters.length * .028,
      ease: 'none',
      onUpdate: () => { visibleReply.value = letters.slice(0, Math.floor(progress.count)).join('') },
    }, .76)
}

function leave() {
  cancelPlayback()
}

onMounted(async () => {
  preference.addEventListener('change', cancelPlayback)
  try {
    const [core, plugin] = await Promise.all([import('gsap'), import('gsap/ScrollTrigger')])
    if (!alive) return
    gsap = core.gsap
    const { ScrollTrigger } = plugin
    gsap.registerPlugin(ScrollTrigger)
    const enter = () => {
      if (!started) play()
    }
    trigger = ScrollTrigger.create({
      trigger: panel.value, start: 'top bottom', end: 'bottom top',
      onEnter: enter, onEnterBack: enter, onLeave: leave, onLeaveBack: leave,
    })
    if (trigger.isActive) enter()
  } catch {
    finish()
  }
})

onUnmounted(() => {
  alive = false
  trigger?.kill()
  preference.removeEventListener('change', cancelPlayback)
  cancelPlayback()
})
</script>

<template>
  <section id="ai-assistant" class="home-section assistant-section">
    <div class="assistant-intro">
      <h2 tabindex="-1">寄养前，有问题先问问</h2>
      <p>入住准备、预约进度或办理入口，都可以先问爪爪邻居 AI 客服。</p>
    </div>
    <div ref="panel" class="assistant-panel">
      <h3>示例对话</h3>
      <div class="actions assistant-controls" aria-label="示例场景">
        <button v-for="([label], index) in scenes" :key="label" type="button" class="button button-quiet"
          :aria-pressed="selected === index" @click="play(index)">{{ label }}</button>
      </div>
      <div class="assistant-messages">
        <div ref="question" class="assistant-message assistant-question">
          <strong class="assistant-speaker">宠物主人</strong>
          <div class="assistant-bubble" :data-reserve="questionSpace"><p>{{ scenes[selected][1] }}</p></div>
          <span class="assistant-avatar assistant-user-avatar" aria-hidden="true">你</span>
        </div>
        <div ref="answer" class="assistant-message assistant-reply">
          <strong class="assistant-speaker">AI 客服</strong>
          <img class="assistant-avatar" :src="avatar" width="40" height="40" alt="" loading="lazy" />
          <div class="assistant-bubble" :data-reserve="replySpace">
            <p class="assistant-accessible-reply" :class="{ 'assistant-visually-hidden': visibleReply !== null }">{{ scenes[selected][2] }}</p>
            <p v-if="visibleReply !== null" class="assistant-stream" aria-hidden="true">
              <span v-if="waiting" class="assistant-wait">正在整理回复…</span>
              <template v-else>{{ visibleReply }}<span class="assistant-caret" /></template>
            </p>
          </div>
        </div>
      </div>
      <button type="button" class="button button-quiet" @click="play()">重播示例</button>
      <RouterLink class="button button-primary" to="/account/assistant">咨询 AI 客服</RouterLink>
    </div>
  </section>
</template>
