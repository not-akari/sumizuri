<script setup lang="ts">
import { computed } from 'vue'
import GroupList, { type Group } from './GroupList.vue'
import { useSidebar } from './site'

// The list of guides, grouped on cards like the settings of the app, with the open page lit.
const { groups, path } = useSidebar()
const list = computed<Group[]>(() =>
  groups.value.map((group) => ({
    label: group.text || undefined,
    rows: group.items.map((item) => ({ title: item.text, icon: item.icon, link: item.link, active: item.link === path.value })),
  })),
)
</script>

<template>
  <nav class="side-nav" aria-label="Guides">
    <GroupList :groups="list" dense />
  </nav>
</template>

<style scoped>
.side-nav {
  padding: 2px 2px 24px 0;
}
</style>
