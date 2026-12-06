<script setup>
import { computed, reactive, ref, onMounted, onUnmounted, watch } from 'vue'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import { http } from '@/shared/api/http'
import { uploadMedia } from '@/shared/media/upload'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'

const props = defineProps({ order: { type: Object, required: true }, institution: Boolean, refreshing: Boolean })
const path = computed(() => (props.institution ? '/institution' : '') + '/orders/' + props.order.id + '/health-records')
const records = useRead(path, (url, signal) => http.get(url, { signal }))
const write = useWrite()
const editing = ref(false)
const now = ref(new Date())
const first = computed(() => dateInZone(props.order.timeZone, new Date(props.order.checkedInAt)))
const today = computed(() => dateInZone(props.order.timeZone, now.value))
const dates = computed(() => new Set(records.data.value?.map((record) => record.recordDate)))
const available = computed(() => {
  for (let day = today.value; day >= first.value && day; ) {
    if (!dates.value.has(day)) return day
    day = new Date(Date.parse(day) - 86400000).toISOString().slice(0, 10)
  }
  return ''
})
const canWrite = computed(() => props.institution && ['CHECKED_IN', 'REFUND_PENDING'].includes(props.order.status) && !props.order.checkedOutAt)
const form = reactive({ recordDate: '', appetiteStatus: '正常', energyStatus: '正常', stoolStatus: '正常', abnormal: false, note: '' })
const fields = { appetiteStatus: '食欲', energyStatus: '精神', stoolStatus: '排便' }
const observations = { appetiteStatus: ['正常', '略少', '拒食'], energyStatus: ['正常', '活动减少', '精神差'],
  stoolStatus: ['正常', '偏软', '未观察到'] }
const files = ref([])
let timer
onMounted(() => { timer = setInterval(() => { now.value = new Date() }, 15000) })
onUnmounted(() => clearInterval(timer))
watch(() => props.refreshing, (value) => { if (value) records.reload() })

function open() {
  form.recordDate = available.value
  editing.value = true
}
function addFiles(event) {
  const incoming = Array.from(event.target.files)
  if (files.value.length + incoming.length > 100) {
    write.error.value = new ApiError('TOO_MANY_FILES', '每份日报最多选择 100 个附件，实际上传上限以平台设置为准。')
  } else {
    files.value.push(...incoming.map((file) => ({ file, id: null })))
  }
  event.target.value = ''
}
function submit() {
  return write.run(async (signal) => {
    now.value = new Date()
    const day = form.recordDate
    if (!canWrite.value || !day || day < first.value || day > today.value || dates.value.has(day)) {
      throw new ApiError('INVALID_RECORD_DATE', '请选择入住以来尚未登记的日期。')
    }
    try {
      for (const attachment of files.value) {
        attachment.id ||= (await uploadMedia(attachment.file, 'HEALTH_RECORD', signal)).id
      }
      await http.post(path.value, {
        ...form, note: form.note.trim(), fileIds: files.value.map((attachment) => attachment.id),
      }, { signal })
    } finally {
      if (!signal.aborted) records.reload()
    }
    editing.value = false
    files.value = []
    Object.assign(form, { appetiteStatus: '正常', energyStatus: '正常', stoolStatus: '正常', abnormal: false, note: '' })
  }, '健康日报已保存。')
}
</script>

<template>
  <section id="health-records" class="work-section" tabindex="-1">
    <div class="page-heading">
      <div><h2 tabindex="-1">健康日报</h2><p>按 {{ order.timeZone }} 的日期记录。</p></div>
      <button v-if="canWrite && !editing && available" class="button button-primary" type="button"
        :disabled="records.pending.value || !!records.error.value || refreshing" @click="open">填写日报</button>
    </div>
    <form v-if="editing && canWrite" class="work-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value || refreshing || records.pending.value">
        <div class="field-grid">
          <label class="form-field">记录日期<input v-model="form.recordDate" type="date" :min="first" :max="today" required /></label>
          <label v-for="(label, key) in fields" :key="key" class="form-field">{{ label }}
            <input v-model.trim="form[key]" :list="'health-observations-' + key" maxlength="32" required />
            <datalist :id="'health-observations-' + key">
              <option v-for="value in observations[key]" :key="value" :value="value" />
            </datalist>
          </label>
          <label class="form-field field-wide">照护备注<textarea v-model="form.note" maxlength="2000" rows="3" /></label>
          <label class="form-field field-wide">照片或视频<input type="file" multiple accept="image/png,image/jpeg,video/mp4" @change="addFiles" /></label>
        </div>
        <ul v-if="files.length" class="plain-list">
          <li v-for="(entry, index) in files" :key="index" class="inline-row">
            <span>{{ entry.file.name }}</span>
            <button class="button button-quiet" type="button" @click="files.splice(index, 1)">移除</button>
          </li>
        </ul>
        <label><input v-model="form.abnormal" type="checkbox" /> 标记异常并通知宠物主人</label>
        <div class="actions work-form">
          <button class="button button-primary" type="submit">保存日报</button>
          <button class="button button-quiet" type="button" @click="editing = false">返回</button>
        </div>
      </fieldset>
    </form>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :pending="records.pending.value" :error="records.error.value" @retry="records.reload">
      <p v-if="canWrite && !available && records.data.value?.length">入住以来的日期均已登记。</p>
      <p v-if="!records.data.value?.length">暂无健康日报。</p>
      <ul v-else class="records plain-list">
        <li v-for="record in records.data.value" :key="record.id">
          <div class="page-heading"><h3>{{ record.recordDate }}</h3><span v-if="record.abnormal" class="health-abnormal">健康异常</span></div>
          <dl class="data-list"><dt>食欲</dt><dd>{{ record.appetiteStatus }}</dd><dt>精神</dt><dd>{{ record.energyStatus }}</dd><dt>排便</dt><dd>{{ record.stoolStatus }}</dd></dl>
          <p v-if="record.note" class="preserve-lines">{{ record.note }}</p>
          <div v-if="record.media.length" class="photo-list">
            <PrivateMedia v-for="(media, index) in record.media" :key="media.id" :id="media.id"
              :label="(media.mimeType === 'video/mp4' ? '视频 ' : '照片 ') + (index + 1)" />
          </div>
        </li>
      </ul>
    </ReadState>
  </section>
</template>
