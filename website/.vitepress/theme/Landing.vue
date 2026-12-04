<script setup lang="ts">
import { computed } from 'vue'
import { withBase } from 'vitepress'
import { releaseDate, useRelease, type Device } from './release'
import AppMock from './AppMock.vue'
import Glyph from './Glyph.vue'
import GroupList, { type Group } from './GroupList.vue'
import PhoneShot from './PhoneShot.vue'
import ReaderMock from './ReaderMock.vue'

// The home page, built from the pieces of the app itself: chips, the numbers of the profile page, cards to go on with, and rows like its settings.
const { release, seen, recommended } = useRelease()

const names: Record<string, string> = { android: 'Android', windows: 'Windows', linux: 'Linux', mac: 'Mac', ios: 'iPhone' }
const device = computed<Device | null>(() => (seen.value in names ? (seen.value as Device) : null))
const direct = computed(() => (device.value ? recommended(device.value) : undefined))
const label = computed(() => (device.value && direct.value ? `Download for ${names[device.value]}` : 'Download'))
const href = computed(() => direct.value?.asset.browser_download_url ?? withBase('/download'))

// A made up year of reading for the picture, the same on every load so the page does not change between visits.
const heat = Array.from({ length: 7 * 52 }, (_, index) => {
  const week = Math.floor(index / 7)
  const wave = Math.sin(index * 12.9898) * 43758.5453
  const noise = wave - Math.floor(wave)
  const chance = week > 40 ? 0.75 : week > 24 ? 0.4 : 0.12
  return noise < chance ? Math.ceil((noise * 4) / chance) : 0
})

const next = [
  { title: 'Getting started', text: 'Guide 1 · 3 minutes', img: '/art/wave.jpg', link: '/getting-started' },
  { title: 'Reading', text: 'Guide 4 · 4 minutes', img: '/art/cover-01.jpg', link: '/reading' },
  { title: 'Watching', text: 'Guide 5 · 3 minutes', img: '/art/bunny.jpg', link: '/watching' },
  { title: 'Sync your devices', text: 'Guide 9 · 4 minutes', img: '/art/cosmos.jpg', link: '/sync' },
]

const platforms: Group[] = [
  {
    label: 'Phones and tablets',
    rows: [
      { title: 'Android', text: 'Android 7 and newer', icon: 'android', link: '/download' },
      { title: 'iPhone and iPad', text: 'iOS 15 and newer', icon: 'apple', link: '/download' },
      { title: 'Android TV', text: 'Made for the remote, video only', icon: 'screen', link: '/tv' },
    ],
  },
  {
    label: 'Computers',
    rows: [
      { title: 'Windows', text: 'Installer, 64-bit', icon: 'windows', link: '/download' },
      { title: 'Mac', text: 'Apple silicon', icon: 'laptop', link: '/download' },
      { title: 'Linux', text: 'x86 64-bit, deb or tar', icon: 'linux', link: '/download' },
    ],
  },
]
</script>

<template>
  <div class="landing">
    <section class="hero">
      <div class="chips center" aria-hidden="true">
        <span>Manga</span><span>Comics</span><span>Novels</span><span>Anime</span>
      </div>
      <h1>Your whole <span class="moon">shelf</span>, in one quiet app.</h1>
      <p class="lead">Sumizuri is a media viewer for manga, comics, novels and anime. It comes with no content. You bring your own.</p>
      <div class="actions">
        <a class="sz-button primary" :href="href">{{ label }}</a>
        <a class="sz-button" :href="withBase('/guides')">See the guides</a>
      </div>
      <p class="meta">
        <template v-if="release">Free and open source · Version {{ release.tag_name }} · {{ releaseDate(release.published_at) }}</template>
        <template v-else>Free and open source</template>
      </p>
      <div class="fan">
        <PhoneShot class="phone side-l" src="/screens/profile.jpg" alt="The profile page, with reading stats" />
        <PhoneShot class="phone mid"><AppMock /></PhoneShot>
        <PhoneShot class="phone side-r"><ReaderMock /></PhoneShot>
      </div>
    </section>

    <section class="block profile">
      <p class="label">Your data</p>
      <div class="stats">
        <div><strong>0</strong><span>Accounts needed</span></div>
        <div><strong>0</strong><span>Ads</span></div>
        <div><strong>0</strong><span>Trackers of you</span></div>
        <div><strong>All</strong><span>Kept on your device</span></div>
        <div><strong>Night</strong><span>Most active time, probably</span></div>
      </div>
      <div class="heat" aria-hidden="true">
        <span v-for="(level, index) in heat" :key="index" :class="`l${level}`" />
      </div>
      <div class="heat-foot">
        <span>Your reading history stays here</span>
        <a :href="withBase('/privacy')">Read the privacy page <Glyph name="chevron" /></a>
      </div>
    </section>

    <section class="block">
      <p class="label">Continue reading</p>
      <div class="next">
        <a v-for="item in next" :key="item.title" class="go" :href="withBase(item.link)">
          <span class="mini"><img :src="withBase(item.img)" alt="" loading="lazy" decoding="async" /></span>
          <span class="words">
            <strong>{{ item.title }}</strong>
            <span>{{ item.text }}</span>
          </span>
        </a>
      </div>
    </section>

    <section class="block get">
      <header class="top">
        <h2>Get Sumizuri</h2>
        <p>Free on every screen you use. Bring your own content.</p>
      </header>
      <div class="actions left">
        <a class="sz-button primary" :href="href">{{ label }}</a>
        <a class="sz-button" :href="withBase('/download')">All downloads</a>
      </div>
      <GroupList class="platforms" :groups="platforms" />
    </section>
  </div>
</template>

<style scoped>
.landing {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 var(--sz-gutter) 120px;
}
h1,
h2 {
  margin: 0;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.chips.center {
  justify-content: center;
}
.chips span {
  display: inline-flex;
  align-items: center;
  padding: 8px 16px;
  border-radius: 999px;
  border: 1px solid var(--sz-line-2);
  color: var(--sz-text-2);
  font-size: 14.5px;
  font-weight: 500;
}

.hero {
  padding: 72px 0 0;
  text-align: center;
}
h1 {
  max-width: 13ch;
  margin: 30px auto 0;
  font-size: clamp(44px, 7.4vw, 92px);
  line-height: 1;
  letter-spacing: -0.045em;
  font-weight: 700;
  text-wrap: balance;
}
.moon {
  color: var(--sz-accent);
}
.lead {
  max-width: 32em;
  margin: 24px auto 0;
  font-size: clamp(17px, 1.7vw, 19.5px);
  line-height: 1.6;
  color: var(--sz-text-2);
  text-wrap: pretty;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 12px;
  margin-top: 32px;
}
.actions.left {
  justify-content: flex-start;
  margin: 0 0 32px;
}
.meta {
  margin: 18px 0 0;
  font-size: 13.5px;
  color: var(--sz-text-3);
}

.fan {
  position: relative;
  height: 600px;
  max-width: 860px;
  margin: 64px auto 0;
}
.phone {
  position: absolute;
  top: 0;
  left: 50%;
  width: 260px;
  margin-left: -130px;
}
.mid {
  z-index: 2;
}
.side-l {
  transform: translate(-235px, 64px) rotate(-8deg);
}
.side-r {
  transform: translate(235px, 64px) rotate(8deg);
}
.side-l,
.side-r {
  filter: brightness(0.8);
}

.block {
  padding-top: 104px;
}
.top {
  margin-bottom: 22px;
}
.top h2 {
  font-size: clamp(30px, 4vw, 46px);
  line-height: 1.08;
  letter-spacing: -0.035em;
  font-weight: 700;
}
.top p {
  margin: 8px 0 0;
  font-size: 17px;
  color: var(--sz-text-2);
}
.label {
  margin: 0 0 18px;
  font-size: 13.5px;
  font-weight: 650;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--sz-text-3);
}


.stats {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  row-gap: 28px;
}
.stats div {
  display: grid;
  gap: 2px;
  padding: 0 24px;
}
.stats div:first-child {
  padding-left: 0;
}
.stats div + div {
  border-left: 1px solid var(--sz-line-2);
}
.stats strong {
  font-size: clamp(36px, 4.6vw, 56px);
  line-height: 1.1;
  letter-spacing: -0.03em;
  font-weight: 700;
}
.stats span {
  font-size: 15px;
  color: var(--sz-text-2);
}
.heat {
  display: grid;
  grid-template-rows: repeat(7, 1fr);
  grid-auto-flow: column;
  gap: 4px;
  margin-top: 40px;
}
.heat span {
  aspect-ratio: 1;
  border-radius: 3px;
  background: var(--sz-surface-2);
}
.heat .l1 {
  background: color-mix(in srgb, var(--sz-accent) 22%, var(--sz-surface-2));
}
.heat .l2 {
  background: color-mix(in srgb, var(--sz-accent) 45%, var(--sz-surface-2));
}
.heat .l3 {
  background: color-mix(in srgb, var(--sz-accent) 70%, var(--sz-surface-2));
}
.heat .l4 {
  background: var(--sz-accent);
}
.heat-foot {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-top: 12px;
  font-size: 14px;
  color: var(--sz-text-3);
}
.heat-foot a {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--sz-accent);
  font-weight: 600;
  text-decoration: none;
}
.heat-foot svg {
  width: 16px;
  height: 16px;
}

.next {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}
.go {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px;
  border-radius: 20px;
  border: 1px solid var(--sz-line);
  background: color-mix(in srgb, var(--sz-surface) 88%, transparent);
  text-decoration: none;
  transition:
    background 0.2s,
    transform 0.25s var(--sz-ease);
}
.go:hover {
  background: var(--sz-surface-2);
  transform: translateY(-2px);
}
.mini img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center top;
}
.mini {
  position: relative;
  overflow: hidden;
  display: grid;
  place-items: center;
  flex: none;
  width: 52px;
  height: 72px;
  border-radius: 10px;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.08);
  color: rgba(255, 255, 255, 0.6);
  font-weight: 700;
}
.go .words {
  display: grid;
  gap: 3px;
  min-width: 0;
}
.go strong {
  font-size: 16.5px;
  font-weight: 600;
}
.go .words span {
  font-size: 14.5px;
  color: var(--sz-accent);
}

.get :deep(.groups) {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}

@media (max-width: 1000px) {
  .stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .stats div:nth-child(4) {
    border-left: 0;
    padding-left: 0;
  }
  .next {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 860px) {
  .landing {
    padding-bottom: 72px;
  }
  .hero {
    padding-top: 36px;
  }
  .fan {
    height: 440px;
    margin: 48px calc(var(--sz-gutter) * -1) 0;
    overflow: clip;
  }
  .phone {
    width: 196px;
    margin-left: -98px;
  }
  .side-l {
    transform: translate(-118px, 48px) rotate(-8deg);
  }
  .side-r {
    transform: translate(118px, 48px) rotate(8deg);
  }
  .block {
    padding-top: 72px;
  }
  .get :deep(.groups) {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .stats div,
  .stats div:nth-child(4) {
    padding: 0 0 0 16px;
    border-left: 1px solid var(--sz-line-2);
  }
  .stats div:nth-child(odd) {
    padding-left: 0;
    border-left: 0;
  }
  .stats div:last-child {
    grid-column: 1 / -1;
  }
  .heat {
    gap: 3px;
  }
  .heat span:nth-child(-n + 238) {
    display: none;
  }
  .next {
    grid-template-columns: none;
    grid-auto-flow: column;
    grid-auto-columns: 78%;
    overflow-x: auto;
    scroll-snap-type: x mandatory;
    scrollbar-width: none;
    margin: 0 calc(var(--sz-gutter) * -1);
    padding: 0 var(--sz-gutter);
    scroll-padding-inline: var(--sz-gutter);
  }
  .go {
    scroll-snap-align: start;
  }
  .actions .sz-button {
    flex: 1 1 auto;
  }
  .chips.center span {
    padding: 6px 12px;
    font-size: 13.5px;
  }
  .chips.center {
    gap: 6px;
  }
  .heat-foot a {
    flex: none;
  }
  .heat-foot span {
    display: none;
  }
}
</style>
