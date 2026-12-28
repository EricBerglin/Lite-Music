import { useEffect, useState } from 'react'

const BGM_SRC = '/audio/bgm.mp3'
const BGM_TITLE = '静水晨光 · MikuMiku 原创 BGM'

let sharedAudio: HTMLAudioElement | null = null
let isPlayingState = false
const listeners = new Set<(playing: boolean) => void>()

function emit(next: boolean) {
  isPlayingState = next
  listeners.forEach((fn) => fn(next))
}

function getAudio(): HTMLAudioElement | null {
  if (typeof window === 'undefined') return null
  if (!sharedAudio) {
    const audio = new Audio(BGM_SRC)
    audio.loop = true
    audio.preload = 'none'
    audio.volume = 0.36
    audio.addEventListener('play', () => emit(true))
    audio.addEventListener('pause', () => emit(false))
    audio.addEventListener('ended', () => emit(false))
    sharedAudio = audio
  }
  return sharedAudio
}

export function useSiteBgm() {
  const [playing, setPlaying] = useState(isPlayingState)

  useEffect(() => {
    listeners.add(setPlaying)
    setPlaying(isPlayingState)
    return () => {
      listeners.delete(setPlaying)
    }
  }, [])

  function toggle() {
    const audio = getAudio()
    if (!audio) return
    if (audio.paused) {
      audio.volume = 0.36
      audio.play().catch(() => {
        emit(false)
      })
    } else {
      audio.pause()
    }
  }

  return {
    playing,
    title: BGM_TITLE,
    toggle,
  }
}
