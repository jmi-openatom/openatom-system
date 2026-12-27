<script setup lang="ts">
import { provide, ref, watch } from "vue";
import { usePreferredReducedMotion, useResizeObserver } from "@vueuse/core";
import { ArrowLeft, ArrowRight } from "lucide-vue-next";
import { CarouselKey } from "./AppleCarouselContext";

interface Props {
  initialScroll?: number;
}

const props = withDefaults(defineProps<Props>(), {
  initialScroll: 0,
});

const carouselRef = ref<HTMLDivElement | null>(null);
const canScrollLeft = ref(false);
const canScrollRight = ref(true);
const currentIndex = ref(0);

const row = ref<HTMLDivElement>();
const motion = usePreferredReducedMotion();
useResizeObserver(carouselRef, checkScrollability);
useResizeObserver(row, checkScrollability);

watch(
  () => [props.initialScroll, carouselRef.value] as const,
  ([newVal]) => {
    if (carouselRef.value) {
      carouselRef.value.scrollLeft = newVal;
      checkScrollability();
    }
  },
  { immediate: true, flush: "post" },
);

function checkScrollability() {
  if (carouselRef.value) {
    const { scrollLeft, scrollWidth, clientWidth } = carouselRef.value;
    canScrollLeft.value = scrollLeft > 0;
    canScrollRight.value = scrollLeft < scrollWidth - clientWidth - 1;
  }
}

function move(direction: number) {
  const el = carouselRef.value;
  const first = row.value?.children[0];
  const next = row.value?.children[1];
  if (!el || !first || !next) return;
  const step = next.getBoundingClientRect().left - first.getBoundingClientRect().left;
  el.scrollBy({
    left: direction * step,
    behavior: motion.value === "reduce" ? "instant" : "smooth",
  });
}

function handleCardClose(index: number) {
  // Keep the original card in place for the return animation.
  currentIndex.value = index;
}

provide(CarouselKey, {
  onCardClose: handleCardClose,
  currentIndex,
});
</script>

<template>
  <div class="relative w-full">
    <div
      ref="carouselRef"
      class="flex w-full overflow-x-scroll overscroll-x-auto scroll-smooth py-6 [scrollbar-width:none] md:py-8"
      @scroll="checkScrollability"
    >
      <div class="absolute right-0 z-1000 h-auto w-[5%] overflow-hidden bg-gradient-to-l" />

      <div ref="row" class="mx-auto flex max-w-7xl flex-row justify-start gap-4 pl-4">
        <slot />
      </div>
    </div>
    <div class="mr-10 flex justify-end gap-2">
      <button
        class="relative z-40 flex size-10 items-center justify-center rounded-full bg-gray-100 disabled:opacity-50"
        :disabled="!canScrollLeft"
        aria-label="上一张部门卡片"
        @click="move(-1)"
      >
        <ArrowLeft class="size-6 text-gray-500" />
      </button>
      <button
        class="relative z-40 flex size-10 items-center justify-center rounded-full bg-gray-100 disabled:opacity-50"
        :disabled="!canScrollRight"
        aria-label="下一张部门卡片"
        @click="move(1)"
      >
        <ArrowRight class="size-6 text-gray-500" />
      </button>
    </div>
  </div>
</template>
