import { useEffect, useRef } from 'react'
import { useSakuraEffect } from '../hooks/useSakuraEffect'

type SakuraKind = 'blossom' | 'petal-wide' | 'petal-slim'

interface SakuraParticle {
  x: number
  y: number
  size: number
  depth: number
  kind: SakuraKind
  speedY: number
  speedX: number
  swayAmp: number
  swayFreq: number
  swayPhase: number
  angle: number
  spin: number
  flipPhase: number
  flipSpeed: number
  tiltPhase: number
  tiltSpeed: number
  opacity: number
  variant: number
}

// [base/rich color, tip/soft color, accent stroke]
const LIGHT_PALETTE: [string, string, string][] = [
  ['#ff8cb7', '#fff4f8', 'rgba(255, 132, 178, 0.32)'],
  ['#ffa3c7', '#fff8fb', 'rgba(255, 152, 192, 0.28)'],
  ['#ff75a8', '#ffe8f1', 'rgba(244, 108, 158, 0.34)'],
  ['#ffb4d2', '#fff7fa', 'rgba(255, 165, 200, 0.26)'],
  ['#ff98ae', '#fff2f5', 'rgba(255, 140, 165, 0.30)'],
]

const DARK_PALETTE: [string, string, string][] = [
  ['#ff5e99', '#ffe0ec', 'rgba(255, 190, 216, 0.36)'],
  ['#ff7eb0', '#ffedf4', 'rgba(255, 210, 228, 0.32)'],
  ['#f04c8a', '#ffd2e4', 'rgba(255, 176, 208, 0.34)'],
  ['#ff92be', '#fff0f6', 'rgba(255, 222, 236, 0.30)'],
  ['#ff7494', '#ffe5ec', 'rgba(255, 198, 212, 0.32)'],
]

function pickKind(): SakuraKind {
  const roll = Math.random()
  if (roll < 0.26) return 'blossom'
  if (roll < 0.68) return 'petal-wide'
  return 'petal-slim'
}

function createParticle(width: number, height: number, randomY: boolean): SakuraParticle {
  const depth = 0.42 + Math.random() * 0.83
  const kind = pickKind()
  const baseSize = kind === 'blossom' ? 7.5 + Math.random() * 6.5 : 7.5 + Math.random() * 8.5
  const size = baseSize * depth

  return {
    x: Math.random() * (width + 220) - 160,
    y: randomY ? Math.random() * height : -size * 2.4 - Math.random() * 120,
    size,
    depth,
    kind,
    speedY: (24 + Math.random() * 36) * depth * (kind === 'blossom' ? 0.86 : 1),
    speedX: (10 + Math.random() * 20) * depth,
    swayAmp: (16 + Math.random() * 26) * depth,
    swayFreq: 0.65 + Math.random() * 1.2,
    swayPhase: Math.random() * Math.PI * 2,
    angle: Math.random() * Math.PI * 2,
    spin: (Math.random() - 0.5) * (kind === 'blossom' ? 1.05 : 1.7),
    flipPhase: Math.random() * Math.PI * 2,
    flipSpeed: 1.0 + Math.random() * 1.85,
    tiltPhase: Math.random() * Math.PI * 2,
    tiltSpeed: 0.7 + Math.random() * 1.1,
    opacity: (0.48 + Math.random() * 0.42) * Math.min(1, depth + 0.16),
    variant: Math.floor(Math.random() * LIGHT_PALETTE.length),
  }
}

/**
 * Traces a single soft, rounded cherry blossom petal with a natural heart-shaped notch.
 */
function traceNotchedPetalPath(
  ctx: CanvasRenderingContext2D,
  widthScale: number,
  length: number,
) {
  const w = length * widthScale
  ctx.beginPath()
  ctx.moveTo(0, length * 0.88)
  ctx.bezierCurveTo(w * 0.92, length * 0.52, w * 1.04, -length * 0.36, w * 0.34, -length * 0.92)
  ctx.quadraticCurveTo(w * 0.14, -length * 0.96, 0, -length * 0.62)
  ctx.quadraticCurveTo(-w * 0.14, -length * 0.96, -w * 0.34, -length * 0.92)
  ctx.bezierCurveTo(-w * 1.04, -length * 0.36, -w * 0.92, length * 0.52, 0, length * 0.88)
  ctx.closePath()
}

/**
 * Draws a full five-petal cherry blossom with delicate golden-pink stamens.
 */
function drawFullBlossom(
  ctx: CanvasRenderingContext2D,
  particle: SakuraParticle,
  palette: [string, string, string][],
  isDark: boolean,
) {
  const [baseColor, tipColor, strokeColor] = palette[particle.variant % palette.length]
  const flipY = 0.62 + 0.38 * Math.abs(Math.cos(particle.flipPhase))
  const flipX = 0.78 + 0.22 * Math.abs(Math.cos(particle.tiltPhase))
  const r = particle.size

  ctx.save()
  ctx.translate(particle.x, particle.y)
  ctx.rotate(particle.angle)
  ctx.scale(flipX, flipY)
  ctx.globalAlpha = particle.opacity * (isDark ? 0.86 : 0.94)

  if (isDark && particle.depth > 0.85) {
    ctx.shadowColor = 'rgba(255, 130, 180, 0.35)'
    ctx.shadowBlur = r * 0.55
  }

  const petalLen = r * 0.92
  const petalW = r * 0.44

  for (let i = 0; i < 5; i += 1) {
    ctx.save()
    ctx.rotate((i * Math.PI * 2) / 5)

    const grad = ctx.createRadialGradient(0, -petalLen * 0.08, petalLen * 0.05, 0, -petalLen * 0.58, petalLen * 0.95)
    grad.addColorStop(0, baseColor)
    grad.addColorStop(0.58, tipColor)
    grad.addColorStop(1, tipColor)
    ctx.fillStyle = grad

    ctx.beginPath()
    ctx.moveTo(0, -r * 0.06)
    ctx.bezierCurveTo(petalW * 1.05, -petalLen * 0.24, petalW * 1.08, -petalLen * 0.82, petalW * 0.34, -petalLen)
    ctx.quadraticCurveTo(petalW * 0.14, -petalLen * 1.03, 0, -petalLen * 0.8)
    ctx.quadraticCurveTo(-petalW * 0.14, -petalLen * 1.03, -petalW * 0.34, -petalLen)
    ctx.bezierCurveTo(-petalW * 1.08, -petalLen * 0.82, -petalW * 1.05, -petalLen * 0.24, 0, -r * 0.06)
    ctx.closePath()
    ctx.fill()

    ctx.strokeStyle = strokeColor
    ctx.lineWidth = Math.max(0.45, r * 0.045)
    ctx.stroke()
    ctx.restore()
  }

  // Soft blossom center & tiny stamens
  ctx.shadowBlur = 0
  const coreGrad = ctx.createRadialGradient(0, 0, 0, 0, 0, r * 0.28)
  coreGrad.addColorStop(0, isDark ? '#ff4f8b' : '#ff6c9f')
  coreGrad.addColorStop(1, 'rgba(255, 150, 190, 0)')
  ctx.fillStyle = coreGrad
  ctx.beginPath()
  ctx.arc(0, 0, r * 0.28, 0, Math.PI * 2)
  ctx.fill()

  ctx.fillStyle = isDark ? '#ffe48f' : '#ffcf66'
  for (let i = 0; i < 5; i += 1) {
    const a = (i * Math.PI * 2) / 5 + 0.3
    const dist = r * 0.22
    ctx.beginPath()
    ctx.arc(Math.cos(a) * dist, Math.sin(a) * dist, Math.max(0.65, r * 0.065), 0, Math.PI * 2)
    ctx.fill()
  }

  ctx.restore()
}

/**
 * Draws a refined single cherry blossom petal with radial blush shading and curved veins.
 */
function drawSinglePetal(
  ctx: CanvasRenderingContext2D,
  particle: SakuraParticle,
  palette: [string, string, string][],
  isDark: boolean,
) {
  const [baseColor, tipColor, strokeColor] = palette[particle.variant % palette.length]
  const flipScaleY = 0.3 + 0.7 * Math.abs(Math.cos(particle.flipPhase))
  const flipScaleX = 0.68 + 0.32 * Math.abs(Math.sin(particle.tiltPhase))
  const r = particle.size
  const widthScale = particle.kind === 'petal-wide' ? 0.72 : 0.5

  ctx.save()
  ctx.translate(particle.x, particle.y)
  ctx.rotate(particle.angle)
  ctx.scale(flipScaleX, flipScaleY)
  ctx.globalAlpha = particle.opacity * (isDark ? 0.84 : 0.92)

  const grad = ctx.createRadialGradient(0, r * 0.68, r * 0.1, 0, -r * 0.15, r * 1.45)
  grad.addColorStop(0, baseColor)
  grad.addColorStop(0.62, tipColor)
  grad.addColorStop(1, tipColor)
  ctx.fillStyle = grad

  traceNotchedPetalPath(ctx, widthScale, r)
  ctx.fill()

  // Soft edge definition
  ctx.strokeStyle = strokeColor
  ctx.lineWidth = Math.max(0.5, r * 0.045)
  ctx.stroke()

  // Delicate curved veins
  ctx.strokeStyle = isDark ? 'rgba(255, 240, 247, 0.28)' : 'rgba(255, 255, 255, 0.6)'
  ctx.lineWidth = Math.max(0.5, r * 0.05)
  ctx.beginPath()
  ctx.moveTo(0, r * 0.72)
  ctx.quadraticCurveTo(r * 0.08, r * 0.1, 0, -r * 0.42)
  ctx.stroke()

  ctx.lineWidth = Math.max(0.35, r * 0.032)
  ctx.beginPath()
  ctx.moveTo(0, r * 0.42)
  ctx.quadraticCurveTo(r * widthScale * 0.32, r * 0.08, r * widthScale * 0.28, -r * 0.32)
  ctx.moveTo(0, r * 0.42)
  ctx.quadraticCurveTo(-r * widthScale * 0.32, r * 0.08, -r * widthScale * 0.28, -r * 0.32)
  ctx.stroke()

  ctx.restore()
}

function drawSakuraParticle(
  ctx: CanvasRenderingContext2D,
  particle: SakuraParticle,
  palette: [string, string, string][],
  isDark: boolean,
) {
  if (particle.kind === 'blossom') {
    drawFullBlossom(ctx, particle, palette, isDark)
  } else {
    drawSinglePetal(ctx, particle, palette, isDark)
  }
}

export function SakuraEffect() {
  const { enabled } = useSakuraEffect()
  const canvasRef = useRef<HTMLCanvasElement | null>(null)

  useEffect(() => {
    if (!enabled) return
    const canvas = canvasRef.current
    if (!canvas) return

    const motionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    if (motionQuery.matches) return

    const ctx = canvas.getContext('2d', { alpha: true })
    if (!ctx) return

    let width = window.innerWidth
    let height = window.innerHeight
    let dpr = Math.min(window.devicePixelRatio || 1, 2)
    let isDark = document.documentElement.getAttribute('data-theme') === 'dark'
    let particles: SakuraParticle[] = []
    let rafId = 0
    let lastTime = performance.now()
    let elapsed = 0
    let stopped = false

    const targetCount = () => {
      if (width <= 480) return 26
      if (width <= 900) return 42
      if (width >= 1440) return 72
      return 60
    }

    const resize = () => {
      width = window.innerWidth
      height = window.innerHeight
      dpr = Math.min(window.devicePixelRatio || 1, 2)
      canvas.width = Math.round(width * dpr)
      canvas.height = Math.round(height * dpr)
      canvas.style.width = `${width}px`
      canvas.style.height = `${height}px`
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0)

      const desired = targetCount()
      if (particles.length === 0) {
        particles = Array.from({ length: desired }, () => createParticle(width, height, true))
      } else if (particles.length < desired) {
        while (particles.length < desired) {
          particles.push(createParticle(width, height, true))
        }
      } else if (particles.length > desired) {
        particles.length = desired
      }
    }

    resize()

    const themeObserver = new MutationObserver(() => {
      isDark = document.documentElement.getAttribute('data-theme') === 'dark'
    })
    themeObserver.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ['data-theme'],
    })

    const frame = (now: number) => {
      if (stopped) return
      const dt = Math.min(0.05, Math.max(0.001, (now - lastTime) / 1000))
      lastTime = now
      elapsed += dt

      ctx.clearRect(0, 0, width, height)

      // Gentle ambient breeze gust oscillation
      const gust = Math.sin(elapsed * 0.42) * 16 + Math.cos(elapsed * 0.19) * 9
      const palette = isDark ? DARK_PALETTE : LIGHT_PALETTE

      for (let i = 0; i < particles.length; i += 1) {
        const p = particles[i]
        p.y += p.speedY * dt
        p.x += (p.speedX + gust * p.depth + Math.sin(elapsed * p.swayFreq + p.swayPhase) * p.swayAmp) * dt
        p.angle += p.spin * dt
        p.flipPhase += p.flipSpeed * dt
        p.tiltPhase += p.tiltSpeed * dt

        if (p.y > height + p.size * 2.8 || p.x > width + 140 || p.x < -180) {
          particles[i] = createParticle(width, height, false)
          if (Math.random() < 0.32) {
            particles[i].x = -particles[i].size * 2.2
            particles[i].y = Math.random() * height * 0.65
          }
        }

        drawSakuraParticle(ctx, particles[i], palette, isDark)
      }

      rafId = window.requestAnimationFrame(frame)
    }

    const start = () => {
      if (stopped || document.hidden || motionQuery.matches) return
      lastTime = performance.now()
      rafId = window.requestAnimationFrame(frame)
    }

    const pause = () => {
      if (rafId) {
        window.cancelAnimationFrame(rafId)
        rafId = 0
      }
    }

    const onVisibility = () => {
      if (document.hidden) pause()
      else start()
    }

    const onMotionChange = (e: MediaQueryListEvent) => {
      if (e.matches) {
        pause()
        ctx.clearRect(0, 0, width, height)
      } else {
        start()
      }
    }

    window.addEventListener('resize', resize, { passive: true })
    document.addEventListener('visibilitychange', onVisibility)
    motionQuery.addEventListener('change', onMotionChange)
    start()

    return () => {
      stopped = true
      pause()
      themeObserver.disconnect()
      window.removeEventListener('resize', resize)
      document.removeEventListener('visibilitychange', onVisibility)
      motionQuery.removeEventListener('change', onMotionChange)
    }
  }, [enabled])

  if (!enabled) return null

  return <canvas ref={canvasRef} className="sakura-canvas" aria-hidden="true" />
}
