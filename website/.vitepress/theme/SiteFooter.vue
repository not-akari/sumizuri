<script setup lang="ts">
import { withBase } from 'vitepress'
import Icon from './Icon.vue'
import { DISCORD, GITHUB } from './site'

// The foot of every page: what Sumizuri is, the main links in columns, and the two sites.
const columns = [
  {
    title: 'Get started',
    links: [
      { text: 'Download', link: '/download' },
      { text: 'Getting started', link: '/getting-started' },
      { text: 'All guides', link: '/guides' },
    ],
  },
  {
    title: 'Go further',
    links: [
      { text: 'Writing extensions', link: '/extensions' },
      { text: 'Profile block scripts', link: '/profile-blocks' },
      { text: 'Run a sync server', link: '/sync-server' },
    ],
  },
  {
    title: 'About',
    links: [
      { text: 'Privacy', link: '/privacy' },
      { text: 'Terms', link: '/terms' },
      { text: 'Contact', link: '/contact' },
    ],
  },
]
</script>

<template>
  <footer class="foot">
    <div class="inner">
      <div class="about">
        <a class="brand" :href="withBase('/')">
          <img :src="withBase('/logo.png')" alt="" width="34" height="34" loading="lazy" />
          <span>Sumizuri</span>
        </a>
        <p>A media viewer for manga, comics, novels and anime. It comes with no content. You bring your own, and you are responsible for it.</p>
        <div class="social">
          <a :href="DISCORD" target="_blank" rel="noopener" aria-label="Discord"><Icon name="discord" /></a>
          <a :href="GITHUB" target="_blank" rel="noopener" aria-label="GitHub"><Icon name="github" /></a>
        </div>
      </div>
      <nav v-for="column in columns" :key="column.title" class="column" :aria-label="column.title">
        <p>{{ column.title }}</p>
        <a v-for="link in column.links" :key="link.link" :href="withBase(link.link)">{{ link.text }}</a>
      </nav>
    </div>
    <div class="base">
      <p class="credits">
        Free and open source. Art on this site, resized:
        <a href="https://www.peppercarrot.com" target="_blank" rel="noopener">Pepper&amp;Carrot</a> by David Revoy,
        <a href="https://creativecommons.org/licenses/by/4.0/" target="_blank" rel="noopener">CC BY 4.0</a>.
        <a href="https://studio.blender.org/films/" target="_blank" rel="noopener">Sintel, Big Buck Bunny and Cosmos Laundromat</a>
        by the Blender Foundation, CC BY. The Great Wave by Hokusai, public domain.
      </p>
      <span class="mark" aria-hidden="true">墨摺</span>
    </div>
  </footer>
</template>

<style scoped>
.foot {
  position: relative;
  overflow: hidden;
  border-top: 1px solid var(--sz-line);
  background: color-mix(in srgb, var(--sz-bg-2) 70%, transparent);
}
.inner {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) repeat(3, minmax(0, 1fr));
  gap: 40px;
  max-width: 1360px;
  margin: 0 auto;
  padding: 56px var(--sz-gutter) 40px;
}
.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-size: 18px;
  font-weight: 700;
  text-decoration: none;
}
.brand img {
  width: 34px;
  height: 34px;
  border-radius: 10px;
}
.about p {
  max-width: 26em;
  margin: 16px 0 20px;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--sz-text-2);
}
.social {
  display: flex;
  gap: 8px;
}
.social a {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 999px;
  border: 1px solid var(--sz-line);
  color: var(--sz-text-2);
  transition:
    color 0.2s,
    border-color 0.2s;
}
.social a:hover {
  color: var(--sz-text);
  border-color: var(--sz-line-2);
}
.social svg {
  width: 17px;
  height: 17px;
}
.column {
  display: grid;
  align-content: start;
  gap: 10px;
}
.column p {
  margin: 0 0 4px;
  font-size: 11.5px;
  font-weight: 650;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--sz-text-3);
}
.column a {
  width: fit-content;
  font-size: 14.5px;
  color: var(--sz-text-2);
  text-decoration: none;
  transition: color 0.2s;
}
.column a:hover {
  color: var(--sz-text);
}
.base {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  max-width: 1360px;
  margin: 0 auto;
  padding: 0 var(--sz-gutter);
  font-size: 13px;
  color: var(--sz-text-3);
}
.credits {
  max-width: 46em;
  margin: 0;
  padding-bottom: 24px;
  line-height: 1.6;
}
.credits a {
  color: var(--sz-text-2);
  text-underline-offset: 3px;
}
.mark {
  font-family: var(--sz-jp);
  font-size: clamp(64px, 12vw, 150px);
  font-weight: 700;
  line-height: 0.78;
  letter-spacing: -0.02em;
  color: var(--sz-text);
  opacity: 0.05;
  user-select: none;
}

@media (max-width: 860px) {
  .foot {
    padding-bottom: calc(88px + env(safe-area-inset-bottom));
  }
  .inner {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 32px 20px;
  }
  .about {
    grid-column: 1 / -1;
  }
}
@media (max-width: 520px) {
  .inner {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
