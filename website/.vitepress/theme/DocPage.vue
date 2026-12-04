<script setup lang="ts">
import { computed } from 'vue'
import { useData, withBase } from 'vitepress'
import Icon from './Icon.vue'
import Outline from './Outline.vue'
import PageHead from './PageHead.vue'
import SideNav from './SideNav.vue'
import { useSidebar } from './site'

// An inner page: the guide list on the left when the page has one, the text in the middle, and the parts of the page on the right.
const { frontmatter } = useData()
const { has, prev, next } = useSidebar()
const outline = computed(() => frontmatter.value.aside !== false && frontmatter.value.outline !== false)
</script>

<template>
  <div class="doc" :class="{ 'has-side': has, 'has-outline': outline }">
    <aside v-if="has" class="side">
      <SideNav />
    </aside>

    <article class="body">
      <PageHead />
      <Outline v-if="outline" compact class="compact" />
      <Content class="prose" />

      <nav v-if="prev || next" class="pager" aria-label="More guides">
        <a v-if="prev" class="step prev" :href="withBase(prev.link)">
          <span class="dir"><Icon name="chevron" class="back" /> Previous</span>
          <span class="name">{{ prev.text }}</span>
        </a>
        <span v-else />
        <a v-if="next" class="step next" :href="withBase(next.link)">
          <span class="dir">Next <Icon name="chevron" /></span>
          <span class="name">{{ next.text }}</span>
        </a>
      </nav>
    </article>

    <aside v-if="outline" class="rail">
      <Outline />
    </aside>
  </div>
</template>

<style scoped>
.doc {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 760px) minmax(0, 1fr);
  gap: 48px;
  max-width: 1360px;
  margin: 0 auto;
  padding: 40px var(--sz-gutter) 96px;
}
.doc.has-side {
  grid-template-columns: 260px minmax(0, 1fr) 216px;
}
.doc.has-side .body {
  max-width: 760px;
  width: 100%;
  justify-self: center;
}
.doc:not(.has-side) .body {
  grid-column: 2;
}
.side,
.rail {
  position: sticky;
  top: calc(var(--sz-bar-h) + 24px);
  align-self: start;
  max-height: calc(100vh - var(--sz-bar-h) - 48px);
  overflow-y: auto;
  scrollbar-width: thin;
}
.rail {
  grid-column: 3;
  max-width: 216px;
}
.compact {
  display: none;
}

.pager {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin-top: 72px;
}
.step {
  display: grid;
  gap: 4px;
  padding: 18px 20px;
  border-radius: 20px;
  border: 1px solid var(--sz-line);
  background: color-mix(in srgb, var(--sz-surface) 60%, transparent);
  text-decoration: none;
  transition:
    border-color 0.2s,
    transform 0.2s var(--sz-ease);
}
.step:hover {
  border-color: var(--sz-accent-line);
  transform: translateY(-2px);
}
.next {
  text-align: right;
}
.dir {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--sz-text-3);
}
.next .dir {
  justify-content: flex-end;
}
.dir svg {
  width: 14px;
  height: 14px;
}
.back {
  transform: rotate(180deg);
}
.name {
  font-size: 16.5px;
  font-weight: 600;
  color: var(--sz-accent);
}

@media (max-width: 1240px) {
  .doc,
  .doc.has-side {
    grid-template-columns: minmax(0, 1fr) minmax(0, 760px) minmax(0, 1fr);
  }
  .doc.has-side {
    grid-template-columns: 240px minmax(0, 1fr);
    gap: 40px;
  }
  .rail {
    display: none;
  }
  .compact {
    display: block;
  }
}
@media (max-width: 960px) {
  .doc,
  .doc.has-side {
    display: block;
    max-width: 808px;
    padding-top: 28px;
  }
  .side {
    display: none;
  }
}
@media (max-width: 560px) {
  .pager {
    grid-template-columns: 1fr;
  }
}
</style>
