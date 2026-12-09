<template>
  <el-dialog
    v-model="open"
    :title="receipt ? '上传凭证' : `完善 · ${building.name}`"
    width="min(620px, calc(100vw - 32px))"
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    @closed="!open && clearDraft()"
  >
    <section v-if="receipt" class="building-receipt">
      <div class="building-receipt__status" role="status">
        <strong>上传成功</strong>
        <el-tag type="warning" effect="plain">{{ campusSubmissionLabels.pending }}</el-tag>
      </div>
      <dl>
        <div>
          <dt>楼宇</dt>
          <dd>{{ building.name }}</dd>
        </div>
        <div>
          <dt>凭证编号</dt>
          <dd><code>{{ receipt }}</code></dd>
        </div>
      </dl>
      <p class="building-submission__hint">请保存凭证编号，认定人员可凭此核对这次投稿。</p>
      <div class="building-submission__actions">
        <el-button @click="copyReceipt">复制凭证编号</el-button>
        <el-button type="primary" @click="open = false">完成</el-button>
      </div>
    </section>
    <p v-else-if="loading" class="building-submission__notice" role="status">正在加载楼宇信息…</p>
    <div v-else-if="loadError" class="building-submission__notice" role="alert">
      楼宇信息加载失败
      <el-button link type="primary" @click="loadDetail">重新加载</el-button>
    </div>
    <form v-else class="building-submission" @submit.prevent="submit">
      <p class="building-submission__notice">
        可以修改介绍、添加或移除实拍图。审核通过后，地图和列表会一起更新。
      </p>
      <fieldset class="building-submission__identity" :disabled="submitting">
        <legend>投稿人信息</legend>
        <p class="building-submission__hint">请填写本人的资料，供审核人员查看。</p>
        <div class="building-submission__fields">
          <label>
            学号
            <input v-model.trim="identity.studentId" name="studentId" maxlength="32" required />
          </label>
          <label>
            姓名
            <input
              v-model.trim="identity.realName"
              name="realName"
              autocomplete="name"
              maxlength="50"
              required
            />
          </label>
          <label>
            手机号
            <input
              v-model.trim="identity.phone"
              name="phone"
              type="tel"
              autocomplete="tel-national"
              inputmode="numeric"
              pattern="1[0-9]{10}"
              title="请输入正确的 11 位手机号"
              maxlength="11"
              required
            />
          </label>
        </div>
      </fieldset>
      <el-checkbox v-model="replaceDescription" :disabled="submitting">修改建筑介绍</el-checkbox>
      <el-input
        v-if="replaceDescription"
        v-model="description"
        type="textarea"
        :rows="5"
        :disabled="submitting"
        maxlength="4000"
        show-word-limit
        placeholder="介绍这栋建筑的用途、特色或你熟悉的校园故事…"
        aria-label="建筑介绍"
      />
      <p v-if="replaceDescription" class="building-submission__hint">
        清空介绍并通过审核后，将显示“暂无介绍”。
      </p>
      <div v-if="detail?.photos.length" class="building-submission__existing">
        <h3>现有实拍图 <small>勾选要移除的照片</small></h3>
        <div class="building-submission__photos">
          <label
            v-for="(photo, index) in detail.photos"
            :key="photo.id"
            :class="{ 'is-removed': removedPhotoIds.includes(photo.id) }"
          >
            <img :src="photo.url" :alt="`${building.name}现有实拍图 ${index + 1}`" />
            <span
              ><input
                v-model="removedPhotoIds"
                type="checkbox"
                :value="photo.id"
                :disabled="submitting"
              />移除</span
            >
          </label>
        </div>
      </div>
      <div class="building-submission__uploads">
        <h3>添加实拍图 <small>每次最多 9 张，每张不超过 10MB</small></h3>
        <label class="building-submission__picker">
          <Plus :size="18" aria-hidden="true" />选择照片
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            :disabled="submitting"
            @change="addFiles"
          />
        </label>
        <p class="building-submission__hint">支持 JPG、PNG、WebP，请提交与这栋楼对应的实拍照片。</p>
        <div v-if="draftPhotos.length" class="building-submission__photos">
          <div
            v-for="(photo, index) in draftPhotos"
            :key="photo.preview"
            class="building-submission__draft"
          >
            <img :src="photo.preview" :alt="photo.file.name" />
            <button
              type="button"
              :aria-label="`移除新照片 ${index + 1}`"
              :disabled="submitting"
              @click="removeDraft(index)"
            >
              <X :size="14" aria-hidden="true" />
            </button>
          </div>
        </div>
      </div>
      <div v-if="loggedIn" class="building-submission__history">
        <h3>我的提交</h3>
        <p v-if="historyLoading" class="building-submission__hint">正在加载提交记录…</p>
        <p v-else-if="historyError" class="building-submission__hint">
          提交记录加载失败
          <button type="button" class="building-submission__retry" @click="loadHistory()">
            重试
          </button>
        </p>
        <p v-else-if="!history.length" class="building-submission__hint">
          你还没有为这栋楼提交过内容
        </p>
        <ul v-else>
          <li v-for="item in history" :key="item.id">
            <div>
              <el-tag
                size="small"
                :type="
                  item.status === 'pending'
                    ? 'warning'
                    : item.status === 'approved'
                      ? 'success'
                      : 'info'
                "
                >{{ campusSubmissionLabels[item.status] }}</el-tag
              ><span
                >{{ item.replaceDescription ? '修改介绍 · ' : '' }}新增 {{ item.photos.length }} 张
                · 移除 {{ item.removedPhotos.length }} 张</span
              >
            </div>
            <small>{{ campusSubmissionReceipt(item.id) }} · {{ formatDateTime(item.createdAt) }}</small>
            <p v-if="item.reviewReason">审核意见：{{ item.reviewReason }}</p>
          </li>
        </ul>
        <el-pagination
          v-if="historyTotal > 5"
          small
          layout="prev, pager, next"
          :current-page="historyPage"
          :page-size="5"
          :total="historyTotal"
          :disabled="historyLoading"
          @current-change="loadHistory"
        />
      </div>
      <p v-if="hasPending" class="building-submission__notice">
        这栋楼已有你的待审核提交，审核完成后可以再次修改。
      </p>
      <div class="building-submission__actions">
        <el-button :disabled="submitting" @click="open = false">取消</el-button>
        <el-button
          type="primary"
          native-type="submit"
          :loading="submitting"
          :disabled="!hasChanges || hasPending"
          >提交审核</el-button
        >
      </div>
    </form>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, X } from 'lucide-vue-next'
import {
  campusBuildingApi,
  campusSubmissionLabels,
  campusSubmissionReceipt,
  type CampusBuildingDetail,
  type CampusSubmission,
  type CampusSubmitter,
} from '@/api/campusBuildings'
import { getToken } from '@/utils/auth'
import { formatDateTime } from '@/utils/format'

const props = defineProps<{ building: { id: string | number; name: string } }>()
const open = defineModel<boolean>({ required: true })
const identity = reactive<CampusSubmitter>({ studentId: '', realName: '', phone: '' })
const detail = ref<CampusBuildingDetail>()
const loading = ref(true)
const loadError = ref(false)
const submitting = ref(false)
const receipt = ref('')
const description = ref('')
const replaceDescription = ref(false)
const removedPhotoIds = ref<number[]>([])
const draftPhotos = ref<{ file: File; preview: string }[]>([])
const loggedIn = ref(false)
const history = ref<CampusSubmission[]>([])
const historyTotal = ref(0)
const historyPage = ref(1)
const historyLoading = ref(false)
const historyError = ref(false)
const hasPending = ref(false)
let requests: AbortController | undefined
const changesDescription = computed(
  () =>
    replaceDescription.value &&
    description.value.trim() !== (detail.value?.description || '').trim(),
)
const hasChanges = computed(
  () =>
    changesDescription.value || draftPhotos.value.length > 0 || removedPhotoIds.value.length > 0,
)

function initialize() {
  clearDraft()
  receipt.value = ''
  requests = new AbortController()
  loggedIn.value = Boolean(getToken())
  hasPending.value = false
  history.value = []
  historyTotal.value = 0
  historyPage.value = 1
  void loadDetail()
  if (loggedIn.value) void loadHistory()
}

watch(
  open,
  (visible) => {
    if (visible) initialize()
    else cancelLoading()
  },
  { immediate: true },
)

function cancelLoading() {
  requests?.abort()
  requests = undefined
}

async function loadDetail() {
  const signal = requests?.signal
  if (!signal) return
  loading.value = true
  loadError.value = false
  try {
    const buildingDetail = await campusBuildingApi.detail(props.building.id, signal)
    if (signal.aborted) return
    detail.value = buildingDetail
    description.value = buildingDetail.description || ''
    replaceDescription.value = !buildingDetail.description
  } catch {
    if (!signal.aborted) loadError.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}

async function loadHistory(page = 1) {
  const signal = requests?.signal
  if (!signal) return
  historyLoading.value = true
  historyError.value = false
  try {
    const data = await campusBuildingApi.mine(props.building.id, page, signal)
    if (signal.aborted) return
    history.value = data.list
    historyTotal.value = data.total
    historyPage.value = page
    if (page === 1) hasPending.value = data.list.some((item) => item.status === 'pending')
  } catch {
    if (!signal.aborted) historyError.value = true
  } finally {
    if (!signal.aborted) historyLoading.value = false
  }
}

function addFiles(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  if (draftPhotos.value.length + files.length > 9) {
    ElMessage.warning('每次最多提交 9 张实拍图')
    return
  }
  if (
    files.some(
      (file) =>
        !['image/jpeg', 'image/png', 'image/webp'].includes(file.type) ||
        file.size === 0 ||
        file.size > 10 * 1024 * 1024,
    )
  ) {
    ElMessage.warning('请选择 JPG、PNG、WebP 图片，每张不超过 10MB')
    return
  }
  draftPhotos.value.push(...files.map((file) => ({ file, preview: URL.createObjectURL(file) })))
}

function removeDraft(index: number) {
  const photo = draftPhotos.value[index]
  if (photo) URL.revokeObjectURL(photo.preview)
  draftPhotos.value.splice(index, 1)
}

function clearDraft() {
  identity.studentId = ''
  identity.realName = ''
  identity.phone = ''
  description.value = ''
  draftPhotos.value.forEach((photo) => URL.revokeObjectURL(photo.preview))
  draftPhotos.value = []
  removedPhotoIds.value = []
  replaceDescription.value = false
}

async function copyReceipt() {
  try {
    await navigator.clipboard.writeText(receipt.value)
    ElMessage.success('已复制凭证编号')
  } catch {
    ElMessage.warning('请选中编号后手动复制')
  }
}

async function submit() {
  if (!hasChanges.value || hasPending.value || submitting.value) return
  submitting.value = true
  try {
    const changedDescription = changesDescription.value
    const id = await campusBuildingApi.submit(
      props.building.id,
      { ...identity },
      changedDescription ? description.value : '',
      changedDescription,
      draftPhotos.value.map((photo) => photo.file),
      removedPhotoIds.value,
    )
    clearDraft()
    receipt.value = campusSubmissionReceipt(id)
  } catch {
    // The request layer displays upload and validation errors; retain the draft.
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => {
  cancelLoading()
  clearDraft()
})
</script>

<style scoped>
.building-receipt {
  display: grid;
  gap: 14px;
}
.building-receipt__status {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--oa-text);
  font-size: 16px;
}
.building-receipt dl {
  display: grid;
  gap: 12px;
  margin: 0;
  padding: 14px;
  border: 1px solid var(--oa-border);
  border-radius: 10px;
  background: var(--oa-page-soft-bg);
}
.building-receipt dt {
  margin-bottom: 4px;
  color: var(--oa-muted);
  font-size: 12px;
}
.building-receipt dd {
  margin: 0;
  overflow-wrap: anywhere;
  color: var(--oa-text);
}
.building-receipt code {
  font-size: 18px;
  user-select: all;
}
.building-submission {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.building-submission__notice {
  margin: 0;
  padding: 12px;
  border-radius: 10px;
  background: var(--oa-page-soft-bg);
  color: var(--oa-muted);
  font-size: 12px;
  line-height: 1.7;
}
.building-submission h3 small {
  margin-left: 6px;
  color: var(--oa-muted);
  font-size: 11px;
  font-weight: 400;
}
.building-submission__hint {
  margin: 0;
  font-size: 11px;
  line-height: 1.6;
  color: var(--oa-muted);
}
.building-submission__uploads,
.building-submission__existing,
.building-submission__history {
  padding-top: 8px;
}
.building-submission__picker {
  display: inline-flex;
  position: relative;
  align-items: center;
  gap: 6px;
  padding: 9px 14px;
  border: 1px solid var(--oa-border);
  border-radius: 8px;
  color: var(--oa-text);
  font-size: 12px;
  cursor: pointer;
  margin-bottom: 8px;
}
.building-submission__picker input {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  opacity: 0;
  cursor: pointer;
}
.building-submission__photos {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-top: 10px;
}
.building-submission__photos img {
  display: block;
  width: 100%;
  height: 82px;
  object-fit: cover;
  border-radius: 8px;
}
.building-submission__photos label {
  cursor: pointer;
}
.building-submission__photos label span {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 5px;
  font-size: 11px;
}
.building-submission__photos label.is-removed img {
  opacity: 0.4;
}
.building-submission__draft {
  position: relative;
}
.building-submission__draft button {
  position: absolute;
  top: 4px;
  right: 4px;
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border: 0;
  border-radius: 50%;
  background: #15222bcc;
  color: #fff;
  cursor: pointer;
}
.building-submission__history ul {
  margin: 0;
  padding: 0;
  list-style: none;
}
.building-submission__history li {
  padding: 10px 0;
  border-bottom: 1px solid var(--oa-border);
}
.building-submission__history li div {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}
.building-submission__history li small {
  display: block;
  margin-top: 5px;
  color: var(--oa-muted);
  font-size: 10px;
}
.building-submission__history li p {
  margin: 6px 0 0;
  color: var(--oa-muted);
  font-size: 12px;
  overflow-wrap: anywhere;
}
.building-submission__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 10px;
}
.building-submission__retry {
  padding: 4px;
  border: 0;
  background: transparent;
  color: var(--oa-text);
  font-size: 12px;
  text-decoration: underline;
  cursor: pointer;
}

.building-submission__picker:focus-within {
  outline: 2px solid #679ba7;
  outline-offset: 3px;
}
.building-submission__identity {
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}
.building-submission__identity legend {
  margin-bottom: 4px;
  padding: 0;
  font-size: 13px;
  font-weight: 600;
}
.building-submission__fields {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-top: 8px;
}
.building-submission__fields label {
  display: grid;
  gap: 4px;
  color: var(--oa-text);
  font-size: 12px;
}
.building-submission__fields input {
  width: 100%;
  min-width: 0;
  padding: 8px;
  border: 1px solid var(--oa-border);
  border-radius: 7px;
  color: var(--oa-text);
  background: var(--oa-surface);
}
.building-submission__fields input:focus-visible {
  outline: 2px solid #679ba7;
  outline-offset: 1px;
}
@media (max-width: 479px) {
  .building-submission__fields {
    grid-template-columns: 1fr;
  }
  .building-submission__photos {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
