<template>
  <section
    :class="['building-card', { 'building-card--inline': inline }]"
    :aria-label="inline ? building.name : undefined"
    :aria-labelledby="inline ? undefined : 'building-card-title'"
    aria-live="polite"
  >
    <header v-if="!inline" class="building-card__header">
      <div>
        <p class="building-card__eyebrow"><MapPin :size="12" aria-hidden="true" />楼宇档案</p>
        <h2 id="building-card-title">{{ building.name }}</h2>
      </div>
      <button class="building-card__close" aria-label="关闭楼宇卡片" @click="emit('close')">
        <X :size="18" aria-hidden="true" />
      </button>
    </header>
    <div class="building-card__content" data-lenis-prevent>
      <p v-if="loading" class="building-card__status" role="status">正在加载楼宇信息…</p>
      <div v-else-if="loadError" class="building-card__status" role="alert">
        <p>楼宇信息加载失败</p>
        <button class="building-card__retry" @click="loadDetail()">重新加载</button>
      </div>
      <template v-else>
        <div v-if="detail?.photos.length" class="building-gallery">
          <el-image
            :key="activePhoto?.id"
            class="building-gallery__image"
            :src="activePhoto?.url"
            :alt="`${building.name}实拍图 ${photoIndex + 1}`"
            fit="cover"
            :preview-src-list="photoUrls"
            :initial-index="photoIndex"
            preview-teleported
            hide-on-click-modal
          >
            <template #error><div class="building-gallery__error">图片加载失败</div></template>
          </el-image>
          <span class="building-gallery__count"
            >{{ photoIndex + 1 }} / {{ detail.photos.length }}</span
          >
          <template v-if="detail.photos.length > 1">
            <button
              class="building-gallery__arrow building-gallery__arrow--previous"
              aria-label="上一张实拍图"
              @click="movePhoto(-1)"
            >
              <ChevronLeft :size="18" aria-hidden="true" />
            </button>
            <button
              class="building-gallery__arrow building-gallery__arrow--next"
              aria-label="下一张实拍图"
              @click="movePhoto(1)"
            >
              <ChevronRight :size="18" aria-hidden="true" />
            </button>
          </template>
        </div>
        <div v-else class="building-card__empty-photo">
          <ImageIcon :size="28" :stroke-width="1.3" aria-hidden="true" />
          <span>暂无实拍图</span>
        </div>
        <div
          v-if="detail && detail.photos.length > 1"
          class="building-gallery__thumbnails"
          aria-label="选择实拍图"
        >
          <button
            v-for="(photo, index) in detail.photos"
            :key="photo.id"
            :aria-label="`查看第 ${index + 1} 张实拍图`"
            :aria-pressed="index === photoIndex"
            @click="photoIndex = index"
          >
            <img :src="photo.url" alt="" loading="lazy" />
          </button>
        </div>
        <div class="building-card__description">
          <h3>建筑介绍</h3>
          <p :class="{ 'building-card__muted': !detail?.description }">
            {{ detail?.description || '暂无介绍' }}
          </p>
        </div>
      </template>
    </div>
    <footer v-if="!inline" class="building-card__footer">
      <button
        class="building-card__contribute"
        :disabled="loading || loadError"
        @click="submissionOpen = true"
      >
        <SquarePen :size="15" aria-hidden="true" />完善楼宇信息
        <ArrowUpRight :size="14" aria-hidden="true" />
      </button>
      <p>介绍与实拍图均在审核通过后展示</p>
    </footer>
  </section>

  <CampusBuildingSubmissionDialog v-if="!inline" v-model="submissionOpen" :building="building" />
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Image as ImageIcon,
  MapPin,
  SquarePen,
  X,
} from 'lucide-vue-next'
import { campusBuildingApi, type CampusBuildingDetail } from '@/api/campusBuildings'
import CampusBuildingSubmissionDialog from './CampusBuildingSubmissionDialog.vue'

const props = defineProps<{ building: { id: string | number; name: string }; inline?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const detail = ref<CampusBuildingDetail>()
const loading = ref(true)
const loadError = ref(false)
const photoIndex = ref(0)
const activePhoto = computed(() => detail.value?.photos[photoIndex.value])
const photoUrls = computed(() => detail.value?.photos.map((photo) => photo.url) || [])
const submissionOpen = ref(false)

async function loadDetail() {
  loading.value = true
  loadError.value = false
  try {
    detail.value = await campusBuildingApi.detail(props.building.id)
    photoIndex.value = 0
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function movePhoto(direction: number) {
  const count = detail.value?.photos.length || 0
  if (count) photoIndex.value = (photoIndex.value + direction + count) % count
}

function onKeydown(event: KeyboardEvent) {
  if (
    !props.inline &&
    event.key === 'Escape' &&
    !submissionOpen.value &&
    !document.querySelector('.el-image-viewer__wrapper')
  )
    emit('close')
}
function onVisibilityChange() {
  if (!document.hidden && !submissionOpen.value) void loadDetail()
}
onMounted(() => {
  void loadDetail()
  window.addEventListener('keydown', onKeydown)
  document.addEventListener('visibilitychange', onVisibilityChange)
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  document.removeEventListener('visibilitychange', onVisibilityChange)
})
</script>

<style scoped>
.building-card {
  position: absolute;
  z-index: 7;
  top: 24px;
  right: 64px;
  width: 360px;
  max-height: calc(100svh - 72px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid var(--oa-border, #e4e5e0);
  border-radius: 20px;
  color: var(--oa-text, #243630);
  background: var(--oa-surface, #fff);
  box-shadow: 0 18px 60px #0b171b26;
}
.building-card__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 20px 20px 16px;
}
.building-card__eyebrow {
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 0 0 8px;
  font-size: 11px;
  color: var(--oa-muted);
  letter-spacing: 0.12em;
}
.building-card h2 {
  margin: 0;
  font-size: 22px;
  line-height: 1.4;
  font-weight: 600;
  letter-spacing: -0.03em;
}
.building-card__close {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 50%;
  background: var(--oa-page-soft-bg);
  color: var(--oa-muted);
  cursor: pointer;
}
.building-card__content {
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 0 20px;
}
.building-card__empty-photo {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  aspect-ratio: 16 / 9;
  border: 1px dashed var(--oa-border);
  border-radius: 12px;
  background: var(--oa-page-soft-bg);
  color: var(--oa-muted);
  font-size: 13px;
}
.building-card__description {
  padding: 20px 0;
}
.building-card h3 {
  margin: 0 0 10px;
  font-size: 13px;
  font-weight: 600;
}
.building-card__description p {
  margin: 0;
  font-size: 13px;
  line-height: 1.9;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.building-card__muted {
  color: var(--oa-muted);
}
.building-card__footer {
  flex-shrink: 0;
  padding: 14px 20px 16px;
  border-top: 1px solid var(--oa-border);
}
.building-card__footer p {
  margin: 9px 0 0;
  color: var(--oa-muted);
  font-size: 10px;
  text-align: center;
}
.building-card__contribute {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  min-height: 40px;
  border: 0;
  border-radius: 9px;
  background: var(--oa-page-soft-bg);
  color: var(--oa-text);
  font-size: 12px;
  cursor: pointer;
}
.building-card__contribute:disabled {
  opacity: 0.5;
  cursor: default;
}
.building-card__status {
  padding: 30px 0;
  color: var(--oa-muted);
  font-size: 13px;
  text-align: center;
}
.building-card__retry {
  padding: 4px;
  border: 0;
  background: transparent;
  color: var(--oa-text);
  font-size: 12px;
  text-decoration: underline;
  cursor: pointer;
}
.building-gallery {
  position: relative;
  aspect-ratio: 16 / 10;
  border-radius: 12px;
  overflow: hidden;
  background: var(--oa-page-soft-bg);
}
.building-gallery__image {
  width: 100%;
  height: 100%;
  display: block;
}
.building-gallery__error {
  display: grid;
  place-items: center;
  height: 100%;
  color: var(--oa-muted);
  font-size: 12px;
}
.building-gallery__count {
  position: absolute;
  bottom: 10px;
  right: 10px;
  padding: 4px 8px;
  border-radius: 20px;
  color: #fff;
  background: #15222b99;
  font-size: 10px;
  pointer-events: none;
}
.building-gallery__arrow {
  position: absolute;
  top: calc(50% - 16px);
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: 1px solid #ffffff66;
  background: #15222b99;
  color: #fff;
  cursor: pointer;
}
.building-gallery__arrow--previous {
  left: 8px;
}
.building-gallery__arrow--next {
  right: 8px;
}
.building-gallery__thumbnails {
  display: flex;
  gap: 6px;
  overflow-x: auto;
  padding: 10px 1px 2px;
}
.building-gallery__thumbnails button {
  flex-shrink: 0;
  width: 52px;
  height: 38px;
  padding: 0;
  border: 2px solid transparent;
  border-radius: 6px;
  overflow: hidden;
  cursor: pointer;
  opacity: 0.65;
}
.building-gallery__thumbnails button[aria-pressed='true'] {
  border-color: #679ba7;
  opacity: 1;
}
.building-gallery__thumbnails img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.building-card button:focus-visible {
  outline: 2px solid #679ba7;
  outline-offset: 3px;
}
@media (max-width: 899px) {
  .building-card {
    top: auto;
    right: 62px;
    bottom: 28px;
    left: 12px;
    width: auto;
    max-height: min(50svh, 500px);
    border-radius: 16px;
  }
  .building-card__header {
    padding: 14px 16px 12px;
  }
  .building-card h2 {
    font-size: 18px;
  }
  .building-card__eyebrow {
    margin-bottom: 4px;
    font-size: 10px;
  }
  .building-card__content {
    padding: 0 16px;
  }
  .building-card__empty-photo {
    aspect-ratio: auto;
    min-height: 105px;
    gap: 8px;
  }
  .building-gallery {
    aspect-ratio: 16 / 8;
  }
  .building-card__description {
    padding: 14px 0;
  }
  .building-card__footer {
    padding: 10px 16px;
  }
  .building-card__footer p {
    display: none;
  }
}
.building-card--inline {
  position: static;
  width: auto;
  max-height: none;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}
.building-card--inline .building-card__content {
  max-width: 720px;
  padding: 0;
}
</style>
