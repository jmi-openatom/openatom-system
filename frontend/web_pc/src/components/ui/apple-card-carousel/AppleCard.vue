<script setup lang="ts">
import { usePreferredReducedMotion } from "@vueuse/core";
import { AnimatePresence, Motion } from "motion-v";
import { computed, inject, nextTick, onBeforeUnmount, ref } from "vue";
import { CarouselKey } from "./AppleCarouselContext";
import AppleBlurImage from "./AppleBlurImage.vue";
import { X } from "lucide-vue-next";

interface Card {
  src: string;
  title: string;
  category: string;
}

interface Props {
  card: Card;
  index: number;
  layout?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  layout: false,
});

const open = ref(false);
const reduced = usePreferredReducedMotion();
const shared = computed(() => props.layout && reduced.value !== "reduce");
const transition = computed(() => reduced.value === "reduce"
  ? { duration: 0 }
  : { type: "spring" as const, stiffness: 285, damping: 32, mass: 0.92 });
const trigger = ref<HTMLElement>();
const closeButton = ref<HTMLButtonElement>();
let previousOverflow = "";
const carouselContext = inject(CarouselKey);

if (!carouselContext) {
  throw new Error("Card must be used within a Carousel");
}

function handleOpen(event: MouseEvent | KeyboardEvent) {
  if (open.value) return;
  trigger.value = event.currentTarget as HTMLElement;
  previousOverflow = document.body.style.overflow;
  document.body.style.overflow = "hidden";
  open.value = true;
  window.addEventListener("keydown", handleKeyDown);
  nextTick(() => closeButton.value?.focus({ preventScroll: true }));
}

function handleKeyDown(event: KeyboardEvent) {
  if (event.key === "Escape") handleClose();
}

function release() {
  document.body.style.overflow = previousOverflow;
  window.removeEventListener("keydown", handleKeyDown);
}

function handleClose() {
  if (!open.value) return;
  open.value = false;
  release();
  trigger.value?.focus({ preventScroll: true });
  carouselContext?.onCardClose(props.index);
}

onBeforeUnmount(() => {
  if (open.value) release();
});
</script>

<template>
  <Teleport to="body">
    <AnimatePresence>
      <div
        v-if="open"
        class="fixed inset-0 z-50 h-screen overflow-auto"
      >
        <Motion
          as="div"
          :initial="{ opacity: 0 }"
          :animate="{ opacity: 1 }"
          :exit="{ opacity: 0 }"
          :transition="{ duration: reduced === 'reduce' ? 0 : 0.24 }"
          @click="handleClose"
          class="fixed inset-0 size-full bg-black/80 backdrop-blur-lg"
        />
        <Motion
          role="dialog"
          aria-modal="true"
          :aria-label="card.title"
          as="div"
          :initial="{ opacity: 0 }"
          :animate="{ opacity: 1 }"
          :exit="{ opacity: 0 }"
          :transition="transition"
          :layout-id="shared ? `card-${card.title}` : undefined"
          class="relative z-60 mx-auto my-10 h-fit max-w-5xl rounded-3xl bg-white p-4 font-sans md:p-10 dark:bg-neutral-900"
        >
          <button
            class="sticky top-4 right-0 ml-auto flex size-8 items-center justify-center rounded-full bg-black dark:bg-white"
            ref="closeButton"
            aria-label="关闭详情"
            @keydown.tab.prevent
            @click="handleClose"
          >
            <X class="size-6 text-neutral-100 dark:text-neutral-900" />
          </button>
          <Motion
            as="div"
            :transition="transition"
            :layout-id="shared ? `category-${card.title}` : undefined"
            class="text-base font-medium text-black dark:text-white"
          >
            {{ card.category }}
          </Motion>
          <Motion
            as="div"
            :transition="transition"
            :layout-id="shared ? `title-${card.title}` : undefined"
            class="mt-4 text-2xl font-semibold text-neutral-700 md:text-5xl dark:text-white"
          >
            {{ card.title }}
          </Motion>
          <div class="py-10">
            <slot />
          </div>
        </Motion>
      </div>
    </AnimatePresence>
  </Teleport>

  <Motion
    :transition="transition"
    :layout-id="shared ? `card-${card.title}` : undefined"
    class="relative z-10 flex h-80 w-56 flex-col items-start justify-start overflow-hidden rounded-3xl bg-gray-100 md:h-[460px] md:w-[340px] dark:bg-neutral-900"
    role="button"
    tabindex="0"
    aria-haspopup="dialog"
    @keydown.enter.prevent="handleOpen"
    @keydown.space.prevent="handleOpen"
    @click="handleOpen"
  >
    <div
      class="pointer-events-none absolute inset-x-0 top-0 z-30 h-full bg-gradient-to-b from-black/50 via-transparent to-transparent"
    />
    <div class="relative z-40 p-8">
      <Motion
        :transition="transition"
        :layout-id="shared ? `category-${card.title}` : undefined"
        class="text-left font-sans text-sm font-medium text-white md:text-base"
      >
        {{ card.category }}
      </Motion>
      <Motion
        :transition="transition"
        :layout-id="shared ? `title-${card.title}` : undefined"
        class="mt-2 max-w-xs text-left font-sans text-xl font-semibold text-balance text-white md:text-3xl"
      >
        {{ card.title }}
      </Motion>
    </div>
    <AppleBlurImage
      :src="card.src"
      :alt="card.title"
      class="absolute inset-0 z-10 object-cover"
      :fill="true"
    />
  </Motion>
</template>
