<template>
  <div
    ref="layer"
    class="festive-layer"
    :data-tone="tone"
    :data-atmosphere="atmosphere"
    :data-motion="theme.motion === 'light' && !reduceMotion"
    :data-playing="visible && active"
    aria-hidden="true"
  >
    <svg
      v-if="scene"
      class="campus-trail"
      :viewBox="scene.viewBox"
      preserveAspectRatio="none"
      fill="none"
      stroke-linejoin="round"
      stroke-linecap="round"
    >
      <polyline :points="scene.boundary" stroke="currentColor" stroke-width="3" opacity=".5" />
      <polyline
        :points="scene.boundary"
        stroke="#fff6c5"
        stroke-width="1.6"
        stroke-dasharray="1 6"
      />
    </svg>
    <template v-if="scene">
      <span
        v-for="i in 4"
        :key="i"
        class="runner"
        :style="{ offsetPath: scene.trail, animationDelay: -i * 8 + 's' }"
      ></span>
    </template>
    <template v-if="scene && atmosphere === 'celebration'">
      <div v-for="(point, index) in scene.launches" :key="index" class="launch" :style="point">
        <span></span>
      </div>
    </template>
    <div v-if="atmosphere === 'warm' || atmosphere === 'moon'" class="sky">
      <span
        v-for="(x, i) in [3, 17, 24, 75, 85, 96]"
        :key="x"
        :style="{ '--x': x + '%', '--delay': -i * 3.7 + 's', '--y': 23 + ((i * 31) % 59) + 'cqh' }"
      ></span>
    </div>
    <div
      v-for="id in particles"
      :key="id"
      class="festive-particles"
      :class="`festive-particles--${id}`"
    >
      <span v-for="(style, index) in particleStyles" :key="index" :style="style"></span>
    </div>

    <div
      v-for="{ id, corner } in positioned"
      :key="id"
      class="festive-ornament"
      :class="`festive-ornament--${id}`"
      :data-corner="corner"
      :style="
        scene && (id === 'stars' || id === 'stars-pair')
          ? scene.launches[id === 'stars' ? 1 : 0]
          : undefined
      "
      :data-anchored="!!scene"
    >
      <template v-if="illustrations[id]">
        <img
          :src="illustrations[id]"
          class="festive-art festive-illustration"
          alt=""
          decoding="async"
          draggable="false"
          @error="hideIllustration"
        />
      </template>
      <div v-else-if="id === 'stars' || id === 'stars-pair'" class="festive-art stars">
        <div v-for="i in 2" :key="i" class="firework">
          <svg class="burst" viewBox="-80 -80 160 160">
            <g v-for="ray in 24" :key="ray" :transform="`rotate(${ray * 15})`">
              <path
                :d="ray % 2 ? 'M0 -28V-49' : 'M0 -40V-66'"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
              />
              <circle :cy="ray % 2 ? -58 : -76" r="2" fill="currentColor" />
            </g>
          </svg>
          <svg class="spark" viewBox="-80 -80 160 160">
            <path fill="currentColor" d="M0 -30 Q3 -3 25 0 Q3 3 0 30 Q-3 3 -25 0 Q-3 -3 0 -30" />
          </svg>
        </div>
      </div>
      <svg v-else-if="id === 'lights'" class="festive-art lights" viewBox="0 0 300 100">
        <path d="M0 14 Q150 120 300 0" fill="none" stroke="currentColor" stroke-width="1.6" />
        <g
          v-for="i in 9"
          :key="i"
          :transform="`translate(${30 * i} ${14 + 21.2 * i - 2.26 * i * i})`"
        >
          <path d="M0 0v9" stroke="currentColor" stroke-width="3" />
          <ellipse class="bulb" cy="15" rx="5" ry="8" :style="{ '--delay': -i * 0.73 + 's' }" />
        </g>
      </svg>
      <svg
        v-else-if="id === 'cloud'"
        class="festive-art cloud"
        viewBox="0 0 250 84"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
      >
        <path
          d="M2 58h64a17 17 0 1 0-17-17 31 31 0 0 1 48-20 38 38 0 0 1 69 17 21 21 0 1 1 21 28H91"
        />
        <path
          d="M39 68h29a28 28 0 0 0 28-28 18 18 0 1 1 18 18h43m-54-18a10 10 0 1 1 10 10h24m46-11a9 9 0 1 1 4 17h-16m-32 20h81m-1-21h28"
        />
      </svg>
      <svg v-else-if="id === 'osmanthus'" class="festive-art blossoms" viewBox="0 0 180 90">
        <path
          d="M6 86Q60 35 173 12M84 38L60 14M113 29L143 56"
          fill="none"
          stroke="#aa793c"
          stroke-width="2"
        />
        <path
          fill="#779076"
          d="M43 59Q8 58 6 38Q31 36 43 59M63 47Q87 48 93 73Q63 68 63 47M120 25Q125 3 154 2Q143 21 120 25"
        />
        <g
          v-for="pos in ['30 70', '60 16', '79 32', '115 43', '144 58', '165 17']"
          :key="pos"
          :transform="`translate(${pos})`"
        >
          <ellipse
            v-for="petal in 4"
            :key="petal"
            :transform="`rotate(${petal * 90 + 22})`"
            cy="-6"
            rx="5"
            ry="7"
            fill="#efb841"
          />
          <circle r="3" fill="#fff2bd" />
        </g>
      </svg>
      <svg
        v-else-if="id === 'waves'"
        class="festive-art waves"
        viewBox="0 0 200 60"
        fill="none"
        stroke="currentColor"
        stroke-linecap="round"
        stroke-width="3"
      >
        <path
          v-for="i in 3"
          :key="i"
          :transform="`translate(${i * 5} ${i * 14})`"
          d="M2 0q15-14 30 0t30 0t30 0t30 0t30 0t30 0"
        />
      </svg>
      <div v-else-if="id === 'code-1024'" class="festive-art code-mark">1024</div>
      <div v-else-if="id === 'terminal'" class="festive-art terminal"><span>&gt;_</span></div>
      <div v-else-if="id === 'branches'" class="festive-art branches">
        <span
          v-for="node in 4"
          :key="node"
          class="branches__node"
          :style="{ '--node-delay': (node - 1) * 0.45 + 's' }"
        ></span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import type { FestivalTheme } from '@/api/homeHeroFestivals'

import type { CampusFestival } from './campusFestival'
const props = defineProps<{
  scene?: CampusFestival | null
  theme: FestivalTheme
  tone: 'light' | 'dark'
  reduceMotion?: boolean
}>()

type Corner = 'top-start' | 'top-end' | 'bottom-start' | 'bottom-end'
const corners: Corner[] = ['bottom-start', 'top-end', 'top-start', 'bottom-end']
const illustrations: Record<string, string> = {
  tree: '/hero-festivals/winter-foreground.webp',
  lantern: '/hero-festivals/lantern.webp',
  'lantern-pair': '/hero-festivals/lantern.webp',
  'flower-lantern': '/hero-festivals/flower-lantern.webp',
  moon: '/hero-festivals/moon.webp',
  zongzi: '/hero-festivals/zongzi.webp',
  ribbon: '/hero-festivals/ribbon.webp',
}

function hideIllustration(event: Event) {
  if (event.currentTarget instanceof HTMLImageElement) event.currentTarget.hidden = true
}

const preferredCorners: Record<string, Corner> = {
  tree: 'bottom-start',
  lantern: 'top-end',
  'lantern-pair': 'top-start',
  'flower-lantern': 'bottom-start',
  moon: 'top-end',
  zongzi: 'bottom-start',
  ribbon: 'bottom-start',
  stars: 'top-end',
  'stars-pair': 'top-start',
  lights: 'top-start',
  cloud: 'bottom-start',
  osmanthus: 'bottom-end',
  waves: 'bottom-end',
  'code-1024': 'bottom-start',
  terminal: 'top-start',
  branches: 'top-end',
}

const particles = computed(() =>
  props.theme.ornamentIds.filter((id) => id === 'snow' || id === 'confetti'),
)
const atmosphere = computed(() => {
  const ids = props.theme.ornamentIds
  if (ids.includes('tree') || ids.includes('snow')) return 'winter'
  if (ids.includes('waves') || ids.includes('zongzi')) return 'river'
  if (ids.includes('stars') || ids.includes('confetti')) return 'celebration'
  if (ids.includes('moon')) return 'moon'
  if (ids.includes('code-1024') || ids.includes('terminal') || ids.includes('branches'))
    return 'code'
  if (ids.includes('lantern') || ids.includes('flower-lantern') || ids.includes('ribbon'))
    return 'warm'
  return undefined
})
const positioned = computed(() => {
  const assigned = new Set<Corner>()
  const ids = [...props.theme.ornamentIds]
  const treeIndex = ids.indexOf('tree')
  if (treeIndex > 0) ids.unshift(...ids.splice(treeIndex, 1))
  if (ids.includes('lantern') && ids.length < 3) ids.push('lantern-pair')
  if (ids.includes('stars') && ids.length < 3) ids.push('stars-pair')
  return ids.flatMap((id) => {
    if (!Object.hasOwn(preferredCorners, id)) return []
    const preferred = preferredCorners[id]
    if (!preferred) return []
    const corner = assigned.has(preferred) ? corners.find((item) => !assigned.has(item)) : preferred
    if (!corner) return []
    assigned.add(corner)
    return [{ id, corner }]
  })
})

const particleStyles = Array.from({ length: 22 }, (_, index) => {
  const edge = 2 + ((index * 13) % 17)
  return {
    '--x': (index % 2 === 0 ? edge : 100 - edge) + '%',
    '--y': 9 + ((index * 17) % 81) + '%',
    '--size': 3 + ((index * 13) % 6) + 'px',
    '--fall-delay': -((index * 3.71) % 13) + 's',
    '--duration': 8 + ((index * 7) % 8) + 's',
    '--drift': ((index % 5) - 2) * 12 + 'px',
    '--confetti': ['#d2993d', '#d75846', '#4aa89a'][index % 3],
  }
})

const layer = ref<HTMLElement>()
const visible = ref(false)
const active = ref(false)
let observer: IntersectionObserver | undefined

function syncVisibility() {
  active.value = !document.hidden
}

onMounted(() => {
  syncVisibility()
  document.addEventListener('visibilitychange', syncVisibility)
  if (!layer.value || !('IntersectionObserver' in window)) {
    visible.value = true
    return
  }
  observer = new IntersectionObserver(([entry]) => {
    visible.value = entry?.isIntersecting === true
  })
  observer.observe(layer.value)
})

onUnmounted(() => {
  observer?.disconnect()
  document.removeEventListener('visibilitychange', syncVisibility)
})
</script>

<style scoped src="./home-hero-festivals.css"></style>
