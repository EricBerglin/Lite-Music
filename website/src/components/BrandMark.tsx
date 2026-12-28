import { Link } from 'react-router-dom'

interface BrandMarkProps {
  compact?: boolean
  onClick?: () => void
}

export function BrandMark({ compact = false, onClick }: BrandMarkProps) {
  return (
    <Link to="/" className="brand-mark" aria-label="MikuMiku 首页" onClick={onClick}>
      <img
        className="brand-mark__icon"
        src="/icons/app-icon.png"
        alt=""
        width={40}
        height={40}
        draggable={false}
      />
      <span className="brand-mark__text">
        <span className="brand-mark__name">MikuMiku</span>
        {!compact && <span className="brand-mark__sub">开源 Android 应用</span>}
      </span>
    </Link>
  )
}
