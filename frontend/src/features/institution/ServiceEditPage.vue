<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Check, ClipboardList, Coins, Eye, Info, Minus, PawPrint, Plus, ShieldCheck } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { species, speciesName } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import welcome from '@/features/customer-home/art/welcome.webp'
import cat from '@/features/customer-home/art/cat.webp'
import dog from '@/features/customer-home/art/dog.webp'
import { getService, saveService } from './api'
import { listQuery, maxCapacity, serviceErrors, servicePayload } from './service-model'
import ServiceSelect from './ServiceSelect.vue'
import './packages.css'
import './service-edit.css'

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const back = computed(() => ({ name: 'institution-services', query: listQuery(route.query) }))
const blank = {
  name: '', petSpecies: '', nightlyPrice: '', defaultCapacity: 0, description: '',
  customRule: false, beforeCheckInRatio: '', afterCheckInRatio: '',
}
const ratios = [
  { key: 'beforeCheckInRatio', label: '入住前退款比例' },
  { key: 'afterCheckInRatio', label: '入住后退款比例' },
]
const art = { CAT: cat, DOG: dog }
const editor = ref()
const form = ref({ ...blank })
const checked = ref(false)
const errors = computed(() => serviceErrors(form.value))
const invalid = computed(() => checked.value ? errors.value : {})
const { data, pending, error, reload } = useRead(id, (id, signal) => id ? getService(id, signal) : null)
const { pending: saving, error: saveError, notice, run } = useWrite()
watch(data, (item) => {
  checked.value = false
  form.value = item ? {
    name: item.name,
    petSpecies: item.petSpecies,
    nightlyPrice: item.nightlyPrice,
    defaultCapacity: item.defaultCapacity,
    description: item.description,
    customRule: !!item.cancellationRuleOverride,
    beforeCheckInRatio: item.cancellationRuleOverride?.beforeCheckInRatio ?? '',
    afterCheckInRatio: item.cancellationRuleOverride?.afterCheckInRatio ?? '',
  } : { ...blank }
})
watch(form, () => {
  notice.value = ''
  saveError.value = null
}, { deep: true })

function step(amount) {
  const current = Math.trunc(Number(form.value.defaultCapacity))
  form.value.defaultCapacity = Math.min(maxCapacity, Math.max(0, current + amount))
}

async function submit() {
  checked.value = true
  if (Object.keys(errors.value).length) {
    await nextTick()
    editor.value.querySelector('[aria-invalid="true"]')?.focus()
    return
  }
  await run(async (signal) => {
    const currentId = id.value
    const result = await saveService(currentId, servicePayload(form.value), signal)
    if (!currentId) await router.replace({ name: 'institution-capacity', params: { id: result.id } })
  }, '套餐已保存。')
}
</script>

<template>
  <div class="pkg-page pkg-edit">
    <header data-page-enter="shell">
      <RouterLink class="pkg-back" :to="back"><ArrowLeft :size="16" aria-hidden="true" />返回寄养套餐</RouterLink>
      <div class="pkg-heading">
        <h1>{{ id ? '编辑套餐' : '新建套餐' }}</h1>
        <div v-if="!id" class="pkg-steps" aria-label="新建套餐流程">
          <span aria-current="step"><b>1</b>填写套餐信息</span><i></i><span><b>2</b>设置日容量</span>
        </div>
      </div>
    </header>
    <ReadState page-entrance :pending="pending" :error="error" private-resource @retry="reload">
      <form ref="editor" class="pkg-editor" novalidate data-page-enter="body" @submit.prevent="submit">
        <fieldset class="pkg-panel form-reset" :disabled="saving">
          <section>
            <h2><ClipboardList :size="19" aria-hidden="true" />基本信息</h2>
            <div class="pkg-fields">
              <div>
                <label for="pkg-name">套餐名称</label>
                <input id="pkg-name" v-model="form.name" placeholder="例如，猫咪独立套房" required maxlength="120"
                  :aria-invalid="!!invalid.name" aria-describedby="pkg-name-error" />
                <small v-if="invalid.name" id="pkg-name-error" class="field-error">{{ invalid.name }}</small>
              </div>
              <div>
                <label for="pkg-pet">宠物类型</label>
                <ServiceSelect id="pkg-pet" v-model="form.petSpecies" required :aria-invalid="!!invalid.petSpecies" aria-describedby="pkg-pet-error">
                  <template #icon><PawPrint :size="17" aria-hidden="true" /></template>
                  <option value="" disabled>请选择宠物类型</option>
                  <option v-if="form.petSpecies && !species.some(s => s.value === form.petSpecies)" :value="form.petSpecies">{{ form.petSpecies }}</option>
                  <option v-for="s in species" :key="s.value" :value="s.value">{{ s.label }}</option>
                </ServiceSelect>
                <small v-if="invalid.petSpecies" id="pkg-pet-error" class="field-error">{{ invalid.petSpecies }}</small>
              </div>
              <div class="field-wide">
                <label for="pkg-description">服务说明 <span>{{ form.description.length }} / 4000</span></label>
                <textarea id="pkg-description" v-model="form.description" rows="3" maxlength="4000" required
                  placeholder="介绍住宿环境、喂食安排、日常照护和需要自备的物品" :aria-invalid="!!invalid.description" aria-describedby="pkg-description-error" />
                <small v-if="invalid.description" id="pkg-description-error" class="field-error">{{ invalid.description }}</small>
              </div>
            </div>
          </section>
          <section>
            <h2><Coins :size="19" aria-hidden="true" />价格与容量</h2>
            <div class="pkg-fields">
              <div>
                <label for="pkg-price">每晚价格（元）</label>
                <div class="pkg-currency">
                  <span aria-hidden="true">¥</span>
                  <input id="pkg-price" v-model.trim="form.nightlyPrice" required inputmode="decimal" placeholder="0.00"
                    :aria-invalid="!!invalid.nightlyPrice" aria-describedby="pkg-price-error" />
                </div>
                <small v-if="invalid.nightlyPrice" id="pkg-price-error" class="field-error">{{ invalid.nightlyPrice }}</small>
              </div>
              <div>
                <label for="pkg-capacity">默认日容量</label>
                <div class="pkg-stepper">
                  <button type="button" aria-label="减少容量" :disabled="form.defaultCapacity <= 0" @click="step(-1)"><Minus :size="16" /></button>
                  <input id="pkg-capacity" v-model="form.defaultCapacity" type="number" required min="0" :max="maxCapacity" step="1"
                    inputmode="numeric" :aria-invalid="!!invalid.defaultCapacity" aria-describedby="pkg-capacity-hint" />
                  <button type="button" aria-label="增加容量" :disabled="form.defaultCapacity >= maxCapacity" @click="step(1)"><Plus :size="16" /></button>
                </div>
                <small id="pkg-capacity-hint" :class="{ 'field-error': invalid.defaultCapacity }">
                  {{ invalid.defaultCapacity || (form.defaultCapacity === 0 ? '容量为 0 的日期不可预约' : '用于补开档期，已配置的日期不变') }}
                </small>
              </div>
            </div>
          </section>
          <section>
            <h2><ShieldCheck :size="19" aria-hidden="true" />退款规则</h2>
            <ServiceSelect v-model="form.customRule" aria-label="退款规则">
              <option :value="false">使用平台默认规则</option>
              <option :value="true">自定义本套餐规则</option>
            </ServiceSelect>
            <div v-if="form.customRule" class="pkg-fields pkg-ratios">
              <div v-for="field in ratios" :key="field.key">
                <label :for="field.key">{{ field.label }}（0–1）<span v-if="!errors[field.key]">可退 {{ Number((form[field.key] * 100).toFixed(4)) }}%</span></label>
                <input :id="field.key" v-model="form[field.key]" type="number" inputmode="decimal" min="0" max="1" step="any" required
                  placeholder="例如 0.5 可退 50%" :aria-invalid="!!invalid[field.key]" :aria-describedby="field.key + '-error'" />
                <small v-if="invalid[field.key]" :id="field.key + '-error'" class="field-error">{{ invalid[field.key] }}</small>
              </div>
            </div>
            <p class="pkg-note"><Info :size="15" aria-hidden="true" />退款规则仅适用于保存后创建的订单，已有订单沿用原规则。</p>
          </section>
        </fieldset>
        <aside class="pkg-panel pkg-preview">
          <h2><Eye :size="19" aria-hidden="true" />套餐预览</h2>
          <div class="pkg-illustration">
            <img :key="form.petSpecies" :class="{ portrait: art[form.petSpecies] }" :src="art[form.petSpecies] || welcome" alt="" />
          </div>
          <h3>{{ form.name.trim() || '未命名套餐' }}</h3>
          <p>{{ form.description.trim() || '填写服务说明后，可在这里预览。' }}</p>
          <dl>
            <div><dt>每晚价格</dt><dd><MoneyAmount :value="errors.nightlyPrice ? null : form.nightlyPrice" /></dd></div>
            <div><dt>宠物类型</dt><dd>{{ speciesName(form.petSpecies) || '待选择' }}</dd></div>
            <div><dt>默认日容量</dt><dd>{{ errors.defaultCapacity ? '—' : form.defaultCapacity + ' 只' }}</dd></div>
            <div><dt>退款规则</dt><dd>{{ form.customRule ? '自定义' : '平台默认' }}</dd></div>
          </dl>
          <p v-if="!id" class="pkg-next">开放档期并启用套餐后即可接收预约。</p>
          <div class="pkg-save">
            <WriteState :error="saveError" :notice="notice" />
            <div class="actions">
              <RouterLink v-if="!saving" class="button button-quiet" :to="back">取消</RouterLink>
              <button class="button button-primary" type="submit" :disabled="saving">
                {{ saving ? '正在保存…' : id ? '保存套餐' : '创建并设置日容量' }}
                <component :is="id ? Check : ArrowRight" :size="17" aria-hidden="true" />
              </button>
            </div>
          </div>
        </aside>
      </form>
    </ReadState>
  </div>
</template>
