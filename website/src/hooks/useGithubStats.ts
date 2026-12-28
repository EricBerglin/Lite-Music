import { useEffect, useState } from 'react'
import { site } from '../config'

export interface GithubStats {
  stars: number
  forks: number
  openIssues: number
  pushedAt: string
}

let cache: GithubStats | null = null
let pending: Promise<GithubStats | null> | null = null

async function fetchStats(): Promise<GithubStats | null> {
  if (cache) return cache
  if (!pending) {
    pending = fetch(`https://api.github.com/repos/${site.repo.owner}/${site.repo.name}`, {
      headers: { Accept: 'application/vnd.github+json' },
    })
      .then(async (res) => {
        if (!res.ok) return null
        const data = (await res.json()) as {
          stargazers_count?: number
          forks_count?: number
          open_issues_count?: number
          pushed_at?: string
        }
        if (typeof data.stargazers_count !== 'number') return null
        cache = {
          stars: data.stargazers_count,
          forks: data.forks_count ?? 0,
          openIssues: data.open_issues_count ?? 0,
          pushedAt: data.pushed_at ?? '',
        }
        return cache
      })
      .catch(() => null)
      .finally(() => {
        pending = null
      })
  }
  return pending
}

/**
 * 从 GitHub 公共 API 读取真实仓库统计。
 * 请求失败、限流或数据缺失时返回 null，界面会隐藏统计信息，绝不使用伪造数字。
 */
export function useGithubStats() {
  const [stats, setStats] = useState<GithubStats | null>(cache)

  useEffect(() => {
    if (cache) {
      setStats(cache)
      return
    }
    let cancelled = false
    fetchStats().then((data) => {
      if (!cancelled && data) setStats(data)
    })
    return () => {
      cancelled = true
    }
  }, [])

  return stats
}
