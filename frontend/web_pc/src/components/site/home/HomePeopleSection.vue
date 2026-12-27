<template>
  <section id="people" class="container section people-section home-interactive-section">
    <div class="section-heading">
      <span>成员信息</span>
      <h2>我们的团队</h2>
      <p>来自不同专业，因热爱相聚，在协作中共同成长。</p>
    </div>

    <el-empty v-if="!people.length && !loading" description="暂无主要人员数据" />

    <div v-if="people.length" class="people-content">
      <!-- Role Stats Bar -->
      <div class="people-stats">
        <div class="people-stat-item">
          <div class="people-stat-dot people-stat-dot--blue" />
          <span class="people-stat-value">{{ mappedPeople.length }}</span>
          <span class="people-stat-label">展示成员</span>
        </div>
        <div class="people-stat-divider" />
        <div class="people-stat-item">
          <div class="people-stat-dot people-stat-dot--green" />
          <span class="people-stat-value">{{ uniqueRoles.length }}</span>
          <span class="people-stat-label">岗位类型</span>
        </div>
      </div>

      <div
        ref="wall"
        class="people-wall"
        role="region"
        aria-label="团队成员"
        tabindex="0"
        @pointerenter="hovered = $event.pointerType === 'mouse'"
        @pointerleave="hovered = false"
        @focus="keyboardFocus = wall?.matches(':focus-visible') ?? false"
        @keydown="keyboardFocus = true"
        @blur="keyboardFocus = false"
        @touchstart.passive="touching = true"
        @touchend="touching = false"
        @touchcancel="touching = false"
      >
        <div ref="list" class="people-wall__list" role="list">
          <article
            v-for="(person, index) in displayedPeople"
            :key="index"
            :aria-hidden="index >= mappedPeople.length || undefined"
            class="people-person"
            role="listitem"
          >
            <span class="people-person__index">{{
              formatMemberIndex(index % mappedPeople.length)
            }}</span>

            <div class="people-person__portrait">
              <UserAvatar
                :fallback-src="person.qqAvatar"
                :name="person.name"
                :size="112"
                :src="person.avatar"
              />
            </div>

            <div class="people-person__meta">
              <strong>{{ person.name }}</strong>
              <span>岗位 · {{ person.positionName || '成员' }}</span>
              <p>部门 · {{ person.departmentName || '未分配部门' }}</p>
            </div>
          </article>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  useDocumentVisibility,
  useElementSize,
  useElementVisibility,
  usePreferredReducedMotion,
  useRafFn,
} from '@vueuse/core'
import UserAvatar from '@/components/common/UserAvatar.vue'

const props = defineProps<{
  people: any[]
  loading: boolean
}>()

const mappedPeople = computed(() =>
  props.people.map((person) => ({
    userId: person.userId,
    name: person.name,
    avatar: person.avatar || '',
    qqAvatar: person.qqAvatar || '',
    positionName: person.positionName || person.role || '',
    departmentName: person.departmentName || '',
  })),
)

const wall = ref<HTMLElement>()
const list = ref<HTMLElement>()
const hovered = ref(false)
const keyboardFocus = ref(false)
const touching = ref(false)
const visible = useElementVisibility(wall)
const tab = useDocumentVisibility()
const motion = usePreferredReducedMotion()
const { width: viewport } = useElementSize(wall)

// A second copy keeps the seam outside the viewport. Measure a single run
// independently of the duplicate so resizing cannot toggle the loop repeatedly.
const { width: cardWidth } = useElementSize(
  computed(() => list.value?.firstElementChild as HTMLElement | undefined),
  { width: 0, height: 0 },
  { box: 'border-box' },
)
const run = computed(() => cardWidth.value * mappedPeople.value.length)
const loop = computed(
  () => motion.value !== 'reduce' && viewport.value > 0 && run.value > viewport.value,
)
const displayedPeople = computed(() =>
  loop.value ? mappedPeople.value.concat(mappedPeople.value) : mappedPeople.value,
)
const playing = computed(
  () =>
    loop.value &&
    visible.value &&
    tab.value === 'visible' &&
    !hovered.value &&
    !keyboardFocus.value &&
    !touching.value,
)

// Native scroll keeps trackpad and touch navigation intact. Retain fractional
// pixels across frames, and pick up manual scrolling from its actual position.
let offset = 0
let lastScroll = -1
let resumeAt = 0
const { pause, resume } = useRafFn(
  ({ delta, timestamp }) => {
    const el = wall.value
    if (!el || !run.value) return
    if (el.scrollLeft !== lastScroll) {
      offset = lastScroll = el.scrollLeft
      resumeAt = timestamp + 650
      return
    }
    if (timestamp < resumeAt) return
    offset = (offset + Math.min(delta, 50) * 0.044) % run.value
    el.scrollLeft = offset
    lastScroll = el.scrollLeft
  },
  { immediate: false },
)

watch(
  playing,
  (active) => {
    if (active) resume()
    else pause()
  },
  { immediate: true },
)

const uniqueRoles = computed(() => {
  const roles = new Set(
    props.people.map((person) => person.positionName || person.role).filter(Boolean),
  )
  return [...roles]
})

function formatMemberIndex(index: number) {
  return String(index + 1).padStart(2, '0')
}
</script>

<style scoped>
.people-content {
  width: 100vw;
  min-width: 0;
  margin-top: 24px;
}

/* --- Stats Bar --- */
.people-stats {
  display: flex;
  width: fit-content;
  max-width: 100%;
  align-items: center;
  justify-content: center;
  gap: 32px;
  margin: 0 auto 40px;
  padding: 18px 28px;
  border: 1px solid var(--oa-border);
  border-radius: 999px;
  background: var(--oa-surface);
}

.people-stat-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.people-stat-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.people-stat-dot--blue {
  background: #1d1d1f;
  box-shadow: 0 0 8px rgba(29, 29, 31, 0.24);
}

.people-stat-dot--green {
  background: #6e6e73;
  box-shadow: 0 0 8px rgba(110, 110, 115, 0.24);
}

.people-stat-dot--purple {
  background: #a1a1a6;
  box-shadow: 0 0 8px rgba(161, 161, 166, 0.22);
}

.people-stat-value {
  font-size: 20px;
  font-weight: 700;
  color: var(--oa-text);
  line-height: 1;
}

.people-stat-label {
  font-size: 13px;
  color: var(--oa-muted);
}

.people-stat-divider {
  width: 1px;
  height: 28px;
  background: var(--oa-border);
  flex-shrink: 0;
}

.people-wall {
  overflow-x: auto;
  scroll-behavior: auto;
  scrollbar-width: none;
  overflow-anchor: none;
  border-block: 1px solid var(--oa-border);
}

.people-wall::-webkit-scrollbar {
  display: none;
}

.people-wall__list {
  display: flex;
  width: max-content;
  margin-inline: auto;
}

.people-person {
  position: relative;
  display: grid;
  min-width: 232px;
  min-height: 360px;
  flex: 0 0 232px;
  align-content: space-between;
  gap: 20px;
  padding: 22px 24px 24px;
  border-right: 1px solid var(--oa-border);
}

.people-person:first-child {
  border-left: 1px solid var(--oa-border);
}

.people-person__index {
  color: var(--oa-faint);
  font-size: 12px;
  letter-spacing: 0.24em;
}

.people-person__portrait {
  position: relative;
  display: grid;
  width: 112px;
  height: 112px;
  place-items: center;
  overflow: hidden;
  border-radius: 999px;
  background: var(--oa-elevated-bg);
  filter: saturate(1.04);
}

.people-person__meta {
  display: grid;
  gap: 8px;
}

.people-person__meta strong {
  color: var(--oa-text);
  font-family: var(--font-family-display);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.25;
}

.people-person__meta span {
  color: var(--oa-muted-strong);
  font-size: 14px;
}

.people-person__meta p {
  max-width: 180px;
  margin: 10px 0 0;
  color: var(--oa-muted);
  font-size: 13px;
  line-height: 1.7;
}

@media (hover: hover) and (prefers-reduced-motion: no-preference) {
  .people-person__portrait,
  .people-person__meta {
    transition: transform 550ms var(--ease-out);
  }

  .people-person:hover .people-person__portrait {
    transform: translateY(-4px) scale(1.045);
  }

  .people-person:hover .people-person__meta {
    transform: translateY(-3px);
  }
}

@media (max-width: 640px) {
  .people-stats {
    width: min(100%, calc(100vw - 32px));
    justify-content: space-between;
    gap: 16px;
    padding: 16px;
    border-radius: 18px;
  }

  .people-person {
    min-width: 220px;
    min-height: 320px;
    flex-basis: 220px;
  }
}
</style>
