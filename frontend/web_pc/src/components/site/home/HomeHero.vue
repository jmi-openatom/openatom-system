<template>
  <section id="overview" class="hero">
    <HomeMapSection background static class="hero__map" />
    <div aria-hidden="true" class="hero__glass"></div>
    <HomeHeroFestiveLayer
      v-if="festivalTheme"
      :key="JSON.stringify(festivalTheme)"
      :theme="festivalTheme"
      :tone="resolvedTheme"
      reduce-motion
      class="hero__festivals"
    />
    <div class="container hero__inner">
      <div class="hero__content">
        <h1 class="home-hero__title">
          <span lang="en">JMI-OPENATOM</span>
          开放原子开源社团
        </h1>
        <p class="hero__subtitle">在真实项目中协作，在工程实践中成长。让开源，成为校园日常。</p>
        <HomeHeroFestivalGreeting :message="festivalTheme?.greeting" />
      </div>
    </div>
    <router-link class="hero__campus-link" to="/campus-map"
      >探索校园 <span aria-hidden="true">↗</span></router-link
    >
  </section>
</template>

<script setup lang="ts">
import { defineAsyncComponent } from 'vue'
import HomeMapSection from './HomeMapSection.vue'
import HomeHeroFestivalGreeting from './HomeHeroFestivalGreeting.vue'
import { useHomeHeroFestival } from '@/composables/useHomeHeroFestival'
import { useTheme } from '@/composables/useTheme'

const HomeHeroFestiveLayer = defineAsyncComponent({
  loader: () => import('./HomeHeroFestiveLayer.vue'),
  onError: (_error, retry, fail, attempts) => {
    if (attempts < 2) retry()
    else fail()
  },
})
const festivalTheme = useHomeHeroFestival()
const { resolvedTheme } = useTheme()
</script>

<style>
.hero__festivals {
  z-index: 2;
}

.hero__campus-link {
  position: absolute;
  z-index: 5;
  bottom: 32px;
  right: 32px;
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 44px;
  padding: 0 18px;
  border: 1px solid var(--oa-border, #e4e5e0);
  border-radius: 24px;
  background: var(--oa-surface, #fff);
  color: var(--oa-text, #243630);
  font-size: 13px;
  text-decoration: none;
}
.hero__campus-link:focus-visible {
  outline: 2px solid #679ba7;
  outline-offset: 3px;
}
@media (max-width: 699px) {
  .hero__campus-link {
    bottom: 56px;
    right: 20px;
  }
}

.home-hero__title {
  margin: 0;
  color: #16161c;
  font-family: var(--font-family-display);
  font-size: min(9.8vw, clamp(44px, 6.8vw, 92px));
  font-weight: 900;
  line-height: 1.16;
  letter-spacing: 0.06em;
  text-align: center;
}

.home-hero__title span {
  display: block;
  margin-bottom: 16px;
  font-size: clamp(13px, 1.35vw, 18px);
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: 0.18em;
}

html.dark .home-hero__title {
  color: #fff;
  text-shadow: 0 10px 28px rgba(0, 0, 0, 0.4);
}
</style>
