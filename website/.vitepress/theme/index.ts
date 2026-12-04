import type { Theme } from 'vitepress'
import '@fontsource/inter/400.css'
import '@fontsource/inter/500.css'
import '@fontsource/inter/600.css'
import '@fontsource/inter/700.css'
import './custom.css'
import Cards from './Cards.vue'
import DownloadList from './DownloadList.vue'
import InstallSteps from './InstallSteps.vue'
import Landing from './Landing.vue'
import Layout from './Layout.vue'

// The site has a frame of its own, made for Sumizuri, and the pages are built from these pieces.
export default {
  Layout,
  enhanceApp({ app }) {
    app.component('Cards', Cards)
    app.component('DownloadList', DownloadList)
    app.component('InstallSteps', InstallSteps)
    app.component('Landing', Landing)
  },
} satisfies Theme
