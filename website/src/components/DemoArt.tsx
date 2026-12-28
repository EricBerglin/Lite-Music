interface DemoArtProps {
  artKey: string
  className?: string
  label?: string
}

/** 图文演示使用的原创抽象配图，全部由 CSS 渐变与几何图形生成，不加载外部图片。 */
export function DemoArt({ artKey, className = '', label }: DemoArtProps) {
  return (
    <div
      className={`demo-art demo-art--${artKey} ${className}`.trim()}
      role={label ? 'img' : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
    >
      <span className="demo-art__a" />
      <span className="demo-art__b" />
      <span className="demo-art__c" />
      <span className="demo-art__d" />
    </div>
  )
}
