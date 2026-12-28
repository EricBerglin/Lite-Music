import { useEffect } from 'react'
import { site, siteUrl } from '../config'

interface MetaInput {
  title: string
  description: string
  path: string
  noindex?: boolean
}

function setMeta(selector: string, attr: 'name' | 'property', key: string, content: string) {
  let el = document.head.querySelector<HTMLMetaElement>(selector)
  if (!el) {
    el = document.createElement('meta')
    el.setAttribute(attr, key)
    document.head.appendChild(el)
  }
  el.setAttribute('content', content)
}

function setLink(rel: string, href: string) {
  let el = document.head.querySelector<HTMLLinkElement>(`link[rel="${rel}"]`)
  if (!el) {
    el = document.createElement('link')
    el.setAttribute('rel', rel)
    document.head.appendChild(el)
  }
  el.setAttribute('href', href)
}

/** 单页路由的标题、描述、canonical 与分享信息 */
export function usePageMeta({ title, description, path, noindex = false }: MetaInput): void {
  useEffect(() => {
    document.title = title
    setMeta('meta[name="description"]', 'name', 'description', description)
    setMeta('meta[property="og:title"]', 'property', 'og:title', title)
    setMeta('meta[property="og:description"]', 'property', 'og:description', description)
    setMeta('meta[name="twitter:title"]', 'name', 'twitter:title', title)
    setMeta('meta[name="twitter:description"]', 'name', 'twitter:description', description)
    setMeta('meta[name="robots"]', 'name', 'robots', noindex ? 'noindex, follow' : 'index, follow')

    const cleanPath = path.startsWith('/') ? path : `/${path}`
    const absolute = siteUrl ? `${siteUrl}${cleanPath === '/' ? '/' : cleanPath}` : cleanPath
    setLink('canonical', absolute)
    setMeta('meta[property="og:url"]', 'property', 'og:url', absolute)
    setMeta('meta[name="twitter:url"]', 'name', 'twitter:url', absolute)

    const ogImage = `${siteUrl}${site.ogImage}`
    setMeta('meta[property="og:image"]', 'property', 'og:image', ogImage)
    setMeta('meta[name="twitter:image"]', 'name', 'twitter:image', ogImage)
  }, [title, description, path, noindex])
}
