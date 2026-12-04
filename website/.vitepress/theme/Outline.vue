<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { onContentUpdated } from 'vitepress'

// The parts of the page, read from its headings. Beside the text it is a list with an ink line that follows the part being read. On a narrow screen it is a small box that opens.
const props = defineProps<{ compact?: boolean }>()

type Heading = { id: string; text: string; level: number }
const headings = ref<Heading[]>([])
const active = ref('')
const open = ref(false)
const list = ref<HTMLElement>()
const mark = ref({ y: 0, h: 0 })

function collect() {
  headings.value = [...document.querySelectorAll<HTMLElement>('.prose h2[id], .prose h3[id]')]
    .filter((el) => !el.closest('.raw'))
    .map((el) => ({
      id: el.id,
      level: el.tagName === 'H2' ? 2 : 3,
      text: [...el.childNodes]
        .filter((node) => !(node instanceof HTMLElement && node.classList.contains('header-anchor')))
        .map((node) => node.textContent)
        .join('')
        .trim(),
    }))
  spy()
}

// The part being read is the last heading that has passed under the top bar, or the last one when the page is at its end.
function spy() {
  const line = (parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--sz-bar-h')) || 64) + 48
  const atEnd = window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 4
  let current = ''
  for (const heading of headings.value) {
    const el = document.getElementById(heading.id)
    if (el && el.getBoundingClientRect().top <= line) current = heading.id
  }
  if (atEnd && headings.value.length) current = headings.value[headings.value.length - 1]!.id
  active.value = current
}

function place() {
  const el = list.value?.querySelector<HTMLElement>(`a[href="#${CSS.escape(active.value)}"]`)
  if (el) mark.value = { y: el.offsetTop, h: el.offsetHeight }
}

onContentUpdated(collect)
onMounted(() => {
  collect()
  window.addEventListener('scroll', spy, { passive: true })
})
onUnmounted(() => window.removeEventListener('scroll', spy))
watch([active, headings], () => nextTick(place))

const current = computed(() => headings.value.find((heading) => heading.id === active.value)?.text)
</script>

<template>
  <nav v-if="headings.length" class="outline" :class="{ compact: props.compact, open }" aria-label="On this page">
    <button v-if="props.compact" class="toggle" type="button" :aria-expanded="open" @click="open = !open">
      <span class="title">On this page</span>
      <span class="now">{{ current ?? headings[0]!.text }}</span>
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9l6 6 6-6" /></svg>
    </button>
    <p v-else class="title">On this page</p>

    <div v-show="!props.compact || open" ref="list" class="items">
      <span v-if="!props.compact && active" class="mark" :style="{ transform: `translateY(${mark.y}px)`, height: `${mark.h}px` }" />
      <a
        v-for="heading in headings"
        :key="heading.id"
        :href="`#${heading.id}`"
        :class="[`level-${heading.level}`, { active: heading.id === active }]"
        @click="open = false"
        >{{ heading.text }}</a
      >
    </div>
  </nav>
</template>

<style scoped>
.title {
  margin: 0 0 12px;
  font-size: 11.5px;
  font-weight: 650;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--sz-text-3);
}
.items {
  position: relative;
  display: grid;
  border-left: 1px solid var(--sz-line);
}
.mark {
  position: absolute;
  top: 0;
  left: -1px;
  width: 2px;
  border-radius: 2px;
  background: var(--sz-accent);
  transition:
    transform 0.3s var(--sz-ease),
    height 0.3s var(--sz-ease);
}
a {
  display: block;
  padding: 5px 0 5px 14px;
  font-size: 13.5px;
  line-height: 1.45;
  color: var(--sz-text-3);
  text-decoration: none;
  transition: color 0.2s;
}
a.level-3 {
  padding-left: 26px;
  font-size: 13px;
}
a:hover {
  color: var(--sz-text-2);
}
a.active {
  color: var(--sz-text);
  font-weight: 550;
}

.compact {
  margin: 0 0 32px;
  border-radius: var(--sz-radius);
  border: 1px solid var(--sz-line);
  background: color-mix(in srgb, var(--sz-surface) 60%, transparent);
}
.toggle {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 14px 16px;
  border: 0;
  background: none;
  text-align: left;
  cursor: pointer;
}
.toggle .title {
  margin: 0;
  flex: none;
}
.now {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
  font-weight: 550;
  color: var(--sz-text-2);
}
.toggle svg {
  flex: none;
  width: 18px;
  height: 18px;
  fill: none;
  stroke: var(--sz-text-3);
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
  transition: transform 0.25s var(--sz-ease);
}
.open .toggle svg {
  transform: rotate(180deg);
}
.compact .items {
  margin: 0 16px 14px;
}
</style>
