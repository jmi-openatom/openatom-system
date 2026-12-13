<template>
  <div class="festival-page">
    <header class="page-heading">
      <p>选择装饰并预览，再立即发布或按北京时间排期。</p>
      <el-button :loading="loading" @click="refresh()">刷新状态</el-button>
    </header>

    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />

    <template v-if="state">
      <el-card shadow="never">
        <div class="status-grid">
          <div>
            <h2>当前首页</h2>
            <p class="current-theme">
              {{
                state.forceOff
                  ? '装饰已关闭'
                  : state.current
                    ? presetName(state.current.presetId)
                    : '普通首页'
              }}
              <el-tag v-if="state.current" size="small" effect="plain">
                {{ state.current.source === 'manual' ? '手动' : '自动' }}
              </el-tag>
            </p>
            <p v-if="state.forceOff" class="hint">
              重新启用后将显示{{
                state.whenEnabled ? `「${presetName(state.whenEnabled.presetId)}」` : '普通首页'
              }}。
            </p>
            <p v-else-if="state.current" class="hint">
              {{ dateLabel(state.current.startsAt) }} 起 ·
              {{ state.nextChangeAt ? `预计 ${dateLabel(state.nextChangeAt)} 切换` : '持续展示' }}
            </p>
            <p v-else-if="state.nextChangeAt" class="hint">
              下次切换 {{ dateLabel(state.nextChangeAt) }}
            </p>
            <p v-if="state.lastOperator" class="hint">最近操作人 {{ state.lastOperator }}</p>
            <div v-if="canManage && activeSchedule" class="action-row">
              <el-button size="small" :disabled="saving" @click="loadSchedule(activeSchedule, true)"
                >调整后重新发布</el-button
              >
              <el-button
                size="small"
                type="danger"
                plain
                :disabled="saving"
                @click="revoke(activeSchedule, true)"
                >撤下当前手动主题</el-button
              >
            </div>
          </div>
          <div class="settings">
            <div class="setting">
              <label for="festival-auto">按节日自动切换</label>
              <el-switch
                id="festival-auto"
                :model-value="state.autoEnabled"
                :disabled="!canManage || saving"
                @change="changeSetting('autoEnabled', Boolean($event))"
              />
            </div>
            <p v-if="state.autoEnabled" class="hint">
              {{
                state.automatic
                  ? `已命中「${presetName(state.automatic.presetId)}」`
                  : '当前无自动主题'
              }}
              <span v-if="state.nextAutomaticChangeAt">
                · 下次切换 {{ dateLabel(state.nextAutomaticChangeAt) }}</span
              >
            </p>
            <div class="setting">
              <label for="festival-off">关闭全部装饰</label>
              <el-switch
                id="festival-off"
                :model-value="state.forceOff"
                :disabled="!canManage || saving"
                @change="changeSetting('forceOff', Boolean($event))"
              />
            </div>
          </div>
        </div>
      </el-card>

      <div v-if="canManage" class="editor-grid">
        <el-card shadow="never">
          <h2>{{ editingId === null ? '设置装饰' : `编辑排期 #${editingId}` }}</h2>
          <form class="editor" novalidate @submit.prevent="submit">
            <div class="form-field">
              <label for="festival-preset">节日预设</label>
              <el-select
                id="festival-preset"
                :model-value="form.presetId"
                @change="pickPreset($event)"
              >
                <el-option label="自定义" value="custom" />
                <el-option
                  v-for="preset in state.presets"
                  :key="preset.id"
                  :label="preset.name"
                  :value="preset.id"
                />
              </el-select>
            </div>
            <fieldset class="form-field">
              <legend>
                装饰元素 <span class="hint">{{ form.ornamentIds.length }}/3</span>
              </legend>
              <el-checkbox-group v-model="form.ornamentIds" class="ornament-list" :max="3">
                <el-checkbox v-for="item in state.ornaments" :key="item.id" :value="item.id">
                  {{ item.name }}
                </el-checkbox>
              </el-checkbox-group>
            </fieldset>
            <fieldset class="form-field">
              <legend>动效</legend>
              <el-radio-group v-model="form.motion">
                <el-radio-button label="轻动效" value="light" />
                <el-radio-button label="静态" value="static" />
              </el-radio-group>
            </fieldset>
            <div class="form-field">
              <label for="festival-greeting">节日祝福 <span class="hint">选填</span></label>
              <el-input
                id="festival-greeting"
                v-model="form.greeting"
                maxlength="60"
                placeholder="留空时，首页仅展示节日装饰"
                show-word-limit
              />
            </div>

            <fieldset class="form-field">
              <legend>生效时间 <span class="hint">北京时间</span></legend>
              <el-radio-group v-model="form.immediate" :disabled="editingId !== null">
                <el-radio-button label="立即发布" :value="true" />
                <el-radio-button label="定时展示" :value="false" />
              </el-radio-group>
              <div class="date-fields">
                <label v-if="!form.immediate"
                  >开始时间 <input v-model="form.startsAt" type="datetime-local" step="1" required
                /></label>
                <label
                  >结束时间 <span v-if="form.immediate" class="hint">选填，留空持续展示</span>
                  <input
                    v-model="form.endsAt"
                    type="datetime-local"
                    step="1"
                    :required="!form.immediate"
                  />
                </label>
              </div>
              <el-button v-if="nextSchedule" link type="primary" @click="endAtNextSchedule">
                结束时间设为下一排期开始时间
              </el-button>
            </fieldset>

            <el-alert
              v-if="formError"
              :title="formError"
              type="error"
              :closable="false"
              show-icon
            />
            <p v-if="state.forceOff" class="hint">
              总开关处于关闭状态，已发布的装饰会在重新启用后按当前时间生效。
            </p>
            <div class="action-row">
              <el-button
                type="primary"
                native-type="submit"
                :loading="saving"
                :disabled="Boolean(loadError)"
              >
                {{ editingId !== null ? '保存排期' : form.immediate ? '立即发布' : '发布排期' }}
              </el-button>
              <el-button v-if="editingId !== null" :disabled="saving" @click="resetForm()"
                >取消编辑</el-button
              >
            </div>
          </form>
        </el-card>

        <el-card shadow="never" class="preview-card">
          <h2>首页预览</h2>
          <div class="preview-controls">
            <el-radio-group v-model="previewSize" size="small" aria-label="预览尺寸">
              <el-radio-button label="桌面" value="desktop" />
              <el-radio-button label="手机" value="phone" />
            </el-radio-group>
            <el-radio-group v-model="previewTone" size="small" aria-label="预览颜色">
              <el-radio-button label="浅色" value="light" />
              <el-radio-button label="深色" value="dark" />
            </el-radio-group>
          </div>
          <div class="preview-controls">
            <el-checkbox v-model="previewReduced">减少动态效果</el-checkbox>
            <el-button
              v-if="form.motion === 'light' && !previewReduced"
              size="small"
              link
              @click="replay++"
              >重播动效</el-button
            >
          </div>
          <div ref="previewViewport" class="preview-viewport" :data-size="previewSize">
            <div
              class="preview-stage"
              :data-size="previewSize"
              :data-tone="previewTone"
              :style="{
                width: previewDimensions.width + 'px',
                height: previewDimensions.height + 'px',
                scale: previewScale,
              }"
            >
              <HomeHeroFestiveLayer
                v-if="form.ornamentIds.length"
                :key="previewKey"
                :theme="form"
                :tone="previewTone"
                :reduce-motion="previewReduced"
              />
              <div class="preview-copy">
                <strong>JMI-OPENATOM</strong>
                <p class="preview-subtitle">
                  在真实项目中协作，在工程实践中成长。让开源，成为校园日常。
                </p>
                <HomeHeroFestivalGreeting :message="form.greeting.trim()" />
              </div>
              <span class="preview-campus">探索校园 ↗</span>
            </div>
          </div>
        </el-card>
      </div>

      <el-card shadow="never">
        <h2>排期与最近记录</h2>
        <el-table :data="scheduleRows" row-key="id" empty-text="暂无手动排期">
          <el-table-column label="主题" min-width="140">
            <template #default="{ row }">{{ presetName(row.presetId) }}</template>
          </el-table-column>
          <el-table-column label="开始时间" min-width="165">
            <template #default="{ row }">{{ dateLabel(row.startsAt) }}</template>
          </el-table-column>
          <el-table-column label="结束时间" min-width="165">
            <template #default="{ row }">{{
              row.endsAt ? dateLabel(row.endsAt) : '手动撤下'
            }}</template>
          </el-table-column>
          <el-table-column label="状态" min-width="100">
            <template #default="{ row }">{{ rowStatus(row) }}</template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" min-width="160">
            <template #default="{ row }">
              <template v-if="rowStatus(row) === '待生效'">
                <el-button link type="primary" :disabled="saving" @click="loadSchedule(row, false)"
                  >编辑</el-button
                >
                <el-button link type="danger" :disabled="saving" @click="revoke(row, false)"
                  >取消</el-button
                >
              </template>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </template>
    <el-skeleton v-else-if="loading" :rows="6" animated />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index'
import { ElMessageBox } from 'element-plus/es/components/message-box/index'
import HomeHeroFestiveLayer from '@/components/site/home/HomeHeroFestiveLayer.vue'
import HomeHeroFestivalGreeting from '@/components/site/home/HomeHeroFestivalGreeting.vue'
import {
  homeHeroFestivalsApi,
  type AdminFestivalState,
  type FestivalDraft,
  type FestivalMotion,
  type FestivalSchedule,
} from '@/api/homeHeroFestivals'
import { formatDateTime, toDateTimeInputValue } from '@/utils/format'
import { hasPermission } from '@/utils/permission'

const canManage = hasPermission('home-hero-festival:manage')
const state = shallowRef<AdminFestivalState>()
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const formError = ref('')
const editingId = ref<number | null>(null)
const previewSize = ref<'desktop' | 'phone'>('desktop')
const previewTone = ref<'light' | 'dark'>('light')
const previewReduced = ref(false)
const previewViewport = ref<HTMLElement>()
const previewWidth = ref(0)
const replay = ref(0)
const previewDimensions = computed(() =>
  previewSize.value === 'phone' ? { width: 390, height: 650 } : { width: 1120, height: 700 },
)
const previewScale = computed(() => previewWidth.value / previewDimensions.value.width)
watch(previewViewport, (element, _previous, cleanup) => {
  if (!element) return
  const resize = () => {
    previewWidth.value = element.clientWidth
  }
  resize()
  const observer = new ResizeObserver(resize)
  observer.observe(element)
  cleanup(() => observer.disconnect())
})
const form = reactive({
  presetId: 'custom',
  ornamentIds: [] as string[],
  motion: 'light' as FestivalMotion,
  greeting: '',
  immediate: true,
  startsAt: '',
  endsAt: '',
})
const previewKey = computed(() =>
  JSON.stringify([
    form.ornamentIds,
    form.motion,
    previewSize.value,
    previewTone.value,
    previewReduced.value,
    replay.value,
  ]),
)
const activeSchedule = computed(() =>
  state.value?.upcoming.find((item) => item.id === state.value?.whenEnabled?.scheduleId),
)
const scheduleRows = computed(() => [
  ...(state.value?.upcoming ?? []),
  ...(state.value?.history ?? []),
])
const nextSchedule = computed(() => {
  if (!state.value) return undefined
  const start = form.immediate
    ? Date.parse(state.value.serverTime)
    : Date.parse(shanghaiInput(form.startsAt) ?? '')
  return state.value.upcoming.find(
    (item) => item.id !== editingId.value && Date.parse(item.startsAt) > start,
  )
})

let pending: AbortController | undefined
let refreshTimer: number | undefined
let draftVersion: number | undefined
let disposed = false

function presetName(id: string) {
  return state.value?.presets.find((preset) => preset.id === id)?.name ?? '自定义'
}

function dateLabel(value: string) {
  return formatDateTime(value)
}

function shanghaiInput(value: string) {
  if (!value) return null
  const date = new Date(`${value}+08:00`)
  if (Number.isNaN(date.getTime())) throw new Error('请输入有效的北京时间')
  return date.toISOString()
}

function errorMessage(error: unknown, fallback: string) {
  const value = error as { response?: { data?: { message?: string } }; message?: string } | null
  return value?.response?.data?.message || value?.message || fallback
}

async function refresh(adoptVersion = false) {
  window.clearTimeout(refreshTimer)
  pending?.abort()
  if (disposed) return
  const controller = new AbortController()
  pending = controller
  loading.value = true
  let delay = 45_000
  try {
    const result = await homeHeroFestivalsApi.adminState(controller.signal)
    if (controller.signal.aborted) return
    const first = !state.value
    state.value = result
    loadError.value = ''
    if (first || adoptVersion) draftVersion = result.version
    if (first) pickPreset(result.presets[0]?.id ?? 'custom')
    for (const point of [result.nextChangeAt, result.nextAutomaticChangeAt]) {
      if (!point) continue
      const delta = Date.parse(point) - Date.parse(result.serverTime)
      if (Number.isFinite(delta)) delay = Math.min(delay, Math.max(200, delta))
    }
  } catch (error) {
    if (!controller.signal.aborted)
      loadError.value = errorMessage(error, '无法读取节日设置，请刷新重试')
  } finally {
    if (!controller.signal.aborted) {
      loading.value = false
      refreshTimer = window.setTimeout(() => void refresh(), delay)
    }
  }
}

function pickPreset(id: string) {
  form.presetId = id
  const preset = state.value?.presets.find((item) => item.id === id)
  form.greeting = preset?.theme.greeting ?? ''
  if (!preset) return
  form.ornamentIds = [...preset.theme.ornamentIds]
  form.motion = preset.theme.motion
}

function resetForm() {
  editingId.value = null
  draftVersion = state.value?.version
  form.immediate = true
  form.startsAt = ''
  form.endsAt = ''
  formError.value = ''
  pickPreset(state.value?.presets[0]?.id ?? 'custom')
}

function loadSchedule(row: FestivalSchedule, immediate: boolean) {
  editingId.value = immediate ? null : row.id
  draftVersion = state.value?.version
  form.presetId = row.presetId
  form.ornamentIds = [...row.theme.ornamentIds]
  form.motion = row.theme.motion
  form.greeting = row.theme.greeting ?? ''
  form.immediate = immediate
  form.startsAt = immediate ? '' : toDateTimeInputValue(row.startsAt, true)
  form.endsAt = row.endsAt ? toDateTimeInputValue(row.endsAt, true) : ''
  formError.value = ''
}

function endAtNextSchedule() {
  if (nextSchedule.value) form.endsAt = toDateTimeInputValue(nextSchedule.value.startsAt, true)
}

function rowStatus(row: FestivalSchedule) {
  const now = Date.parse(state.value?.serverTime ?? '')
  if (row.canceledAt)
    return Date.parse(row.canceledAt) < Date.parse(row.startsAt) ? '已取消' : '已撤下'
  if (row.endsAt && Date.parse(row.endsAt) <= now) return '已结束'
  if (Date.parse(row.startsAt) > now) return '待生效'
  return state.value?.forceOff ? '已暂停展示' : '展示中'
}

async function confirm(message: string, title: string) {
  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
    })
    return !disposed
  } catch {
    return false
  }
}

async function mutate(action: () => Promise<unknown>, success: string, fromForm = false) {
  if (saving.value || disposed) return
  saving.value = true
  try {
    await action()
    if (disposed) return
    ElMessage.success(success)
    await refresh(true)
  } catch (error) {
    if (disposed) return
    const message = errorMessage(error, '保存失败，请重试')
    if (fromForm) formError.value = message
    else ElMessage.error(message)
    if ((error as { response?: { status?: number } } | null)?.response?.status === 409)
      await refresh(true)
  } finally {
    saving.value = false
  }
}

async function submit() {
  if (saving.value || draftVersion === undefined || !state.value) return
  formError.value = ''
  const version = draftVersion
  const id = editingId.value
  const immediate = form.immediate
  let draft: FestivalDraft
  try {
    if (!form.ornamentIds.length) throw new Error('请至少选择一个装饰元素')
    const startsAt = immediate ? null : shanghaiInput(form.startsAt)
    const endsAt = shanghaiInput(form.endsAt)
    if (!immediate && (!startsAt || !endsAt)) throw new Error('请填写排期的开始和结束时间')
    if (endsAt && Date.parse(endsAt) <= Date.parse(startsAt ?? state.value.serverTime)) {
      throw new Error('结束时间必须晚于开始时间')
    }
    draft = {
      presetId: form.presetId,
      ornamentIds: [...form.ornamentIds],
      motion: form.motion,
      greeting: form.greeting.trim(),
      startsAt,
      endsAt,
    }
  } catch (error) {
    formError.value = errorMessage(error, '请检查表单')
    return
  }
  const labels = state.value.ornaments
    .filter((item) => draft.ornamentIds.includes(item.id))
    .map((item) => item.name)
  const start = draft.startsAt ? dateLabel(draft.startsAt) : '立即生效'
  const end = draft.endsAt ? dateLabel(draft.endsAt) : '手动撤下'
  const approved = await confirm(
    `${labels.join('、')}。${draft.greeting ? `祝福「${draft.greeting}」。` : ''}北京时间 ${start}至${end}。`,
    id === null ? '确认发布装饰' : '确认修改排期',
  )
  if (!approved) return
  await mutate(
    async () => {
      if (id === null) await homeHeroFestivalsApi.publish(version, immediate, draft)
      else await homeHeroFestivalsApi.update(version, id, draft)
      editingId.value = null
    },
    id !== null ? '排期已更新' : immediate ? '装饰已发布' : '排期已发布',
    true,
  )
}

async function revoke(row: FestivalSchedule, active: boolean) {
  if (!state.value) return
  const version = state.value.version
  const verb = active ? '撤下当前主题' : '取消排期'
  if (await confirm(`确认${verb}「${presetName(row.presetId)}」？`, verb)) {
    await mutate(
      () => homeHeroFestivalsApi.cancel(version, row.id),
      active ? '主题已撤下' : '排期已取消',
    )
  }
}

async function changeSetting(key: 'autoEnabled' | 'forceOff', value: boolean) {
  if (!state.value) return
  const version = state.value.version
  if (key === 'forceOff' && !value) {
    const theme = state.value.whenEnabled
    const target = theme ? `「${presetName(theme.presetId)}」` : '普通首页'
    if (!(await confirm(`重新启用后，当前预计显示${target}。`, '重新启用节日装饰'))) return
  }
  await mutate(() => homeHeroFestivalsApi.changeSettings(version, { [key]: value }), '设置已更新')
}

onMounted(() => void refresh())
onUnmounted(() => {
  disposed = true
  pending?.abort()
  window.clearTimeout(refreshTimer)
})
</script>

<style scoped>
.festival-page {
  display: grid;
  gap: 18px;
}
.page-heading {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}
h2 {
  margin: 0 0 12px;
  font-size: 17px;
}
.page-heading p,
.hint {
  margin: 4px 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.current-theme {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 6px;
  font-weight: 650;
}
.status-grid,
.editor-grid {
  display: grid;
  gap: 18px;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
}
.setting {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.setting + .setting,
.settings .hint + .setting {
  margin-top: 8px;
}
.settings {
  border-inline-start: 1px solid var(--el-border-color-lighter);
  padding-inline-start: 18px;
}
.editor,
.form-field {
  display: grid;
  gap: 8px;
  min-width: 0;
}
.editor {
  gap: 15px;
}
.form-field {
  border: 0;
  padding: 0;
  margin: 0;
}
.form-field label,
.form-field legend {
  font-size: 13px;
  font-weight: 600;
}
.form-field legend {
  margin-bottom: 5px;
}
.ornament-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0 14px;
}
.ornament-list :deep(.el-checkbox) {
  margin-inline-end: 0;
}
.action-row,
.preview-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.status-grid .action-row {
  margin-top: 12px;
}
.action-row :deep(.el-button + .el-button) {
  margin-inline-start: 0;
}
.date-fields {
  display: grid;
  gap: 8px;
}
.date-fields label {
  display: grid;
  gap: 5px;
}
.date-fields input {
  width: 100%;
  min-height: 34px;
  padding: 5px 8px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-blank);
  font: inherit;
  box-sizing: border-box;
}
.date-fields input:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}
.preview-controls {
  margin-bottom: 8px;
}
.preview-viewport {
  position: relative;
  overflow: hidden;
  aspect-ratio: 16 / 10;
  margin: 12px auto 0;
  border: 1px solid #b9c9c14d;
  border-radius: 12px;
}
.preview-viewport[data-size='phone'] {
  width: min(100%, 320px);
  aspect-ratio: 390 / 650;
}
.preview-stage {
  position: absolute;
  inset: 0 auto auto 0;
  display: grid;
  place-items: center;
  isolation: isolate;
  transform-origin: top left;
  color: #17352d;
  background:
    repeating-linear-gradient(
      132deg,
      transparent 0 54px,
      #f7faf9b0 55px 57px,
      transparent 58px 104px
    ),
    linear-gradient(166deg, #dcebe4, #edf3ec 62%, #d1e7dc);
}
.preview-stage[data-tone='dark'] {
  color: #f0fff5;
  background:
    repeating-linear-gradient(
      132deg,
      transparent 0 54px,
      #52706655 55px 57px,
      transparent 58px 104px
    ),
    linear-gradient(166deg, #1b302a, #293c31 62%, #203a33);
}
.preview-copy {
  position: relative;
  z-index: 1;
  padding: 12px;
  text-align: center;
}
.preview-copy strong {
  font-family: var(--font-family-display, monospace);
  font-size: 66px;
}
.preview-stage[data-size='phone'] strong {
  font-size: 35px;
}
.preview-subtitle {
  margin: 7px 0 0;
  font-size: 17px;
}
.preview-stage[data-size='phone'] .preview-subtitle {
  max-width: 335px;
  font-size: 15px;
}
.preview-stage[data-tone='light'] {
  --festival-greeting-color: #685339;
}
.preview-stage[data-tone='dark'] {
  --festival-greeting-color: #f1d4a9;
}
.preview-stage :deep(.festival-greeting) {
  font-size: 16px;
}
.preview-campus {
  position: absolute;
  z-index: 1;
  inset: auto 20px 24px auto;
  padding: 11px 16px;
  border: 1px solid #8fa59a66;
  border-radius: 100px;
  background: #e8f2e8;
  color: #243630;
  font-size: 13px;
}
@media (max-width: 970px) {
  .editor-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 580px) {
  .status-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .settings {
    border: 0;
    padding: 8px 0 0;
  }
}
</style>
