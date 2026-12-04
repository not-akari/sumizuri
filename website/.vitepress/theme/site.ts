import { computed } from 'vue'
import { useData } from 'vitepress'

export type NavLink = { text: string; link: string; icon?: string; activeMatch?: string }
export type SideItem = { text: string; link: string; icon?: string }
export type SideGroup = { text: string; items: SideItem[] }

export const DISCORD = 'https://discord.gg/JZaqv5VFj7'
export const GITHUB = 'https://github.com/not-akari/sumizuri'

// The path of the page without the .md and with / for the home page, the same shape as the links in the config.
export function usePath() {
  const { page } = useData()
  return computed(() => '/' + page.value.relativePath.replace(/(^|\/)index\.md$/, '$1').replace(/\.md$/, ''))
}

// The links of the top bar, and whether each one is the page open now.
export function useNav() {
  const { theme } = useData()
  const path = usePath()
  const links = computed<NavLink[]>(() => theme.value.nav ?? [])
  const isActive = (link: NavLink) =>
    link.activeMatch ? new RegExp(link.activeMatch).test(path.value) : path.value === link.link
  return { links, isActive, path }
}

// The sidebar of the page open now, as groups. A link on its own is put in a group with no title.
export function useSidebar() {
  const { theme } = useData()
  const path = usePath()
  const groups = computed<SideGroup[]>(() => {
    const list = theme.value.sidebar?.[path.value] as (SideItem | SideGroup)[] | undefined
    if (!list) return []
    return list.map((entry) => ('items' in entry ? entry : { text: '', items: [entry] }))
  })
  const flat = computed(() => groups.value.flatMap((group) => group.items))
  const index = computed(() => flat.value.findIndex((item) => item.link === path.value))
  const prev = computed(() => (index.value > 0 ? flat.value[index.value - 1] : undefined))
  const next = computed(() => (index.value >= 0 ? flat.value[index.value + 1] : undefined))
  return { groups, path, prev, next, has: computed(() => groups.value.length > 0) }
}
