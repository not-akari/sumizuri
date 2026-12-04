<script setup lang="ts">
import { computed } from 'vue'
import { useData } from 'vitepress'
import GroupList, { type Group } from './GroupList.vue'

// A list of links filled from the frontmatter of the page, drawn as one card of rows like the settings of the app, so the words stay in the page and not in code.
const props = defineProps<{ from: string; label?: string }>()
const { frontmatter } = useData()

type Card = { icon?: string; title: string; text: string; link: string }
const groups = computed<Group[]>(() => [
  {
    label: props.label,
    rows: ((frontmatter.value[props.from] ?? []) as Card[]).map((card) => ({
      title: card.title,
      text: card.text,
      icon: card.icon,
      link: card.link,
    })),
  },
])
</script>

<template>
  <GroupList class="cards" :groups="groups" />
</template>

<style scoped>
.cards {
  margin: 20px 0 8px;
}
</style>
