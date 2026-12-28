import { useId, useState } from 'react'
import { ChevronDown } from 'lucide-react'

export interface AccordionItem {
  id: string
  question: string
  answer: string
}

interface AccordionProps {
  items: AccordionItem[]
  defaultOpenId?: string | null
  allowMultiple?: boolean
  tone?: 'default' | 'compact'
}

export function Accordion({ items, defaultOpenId = null, allowMultiple = true, tone = 'default' }: AccordionProps) {
  const baseId = useId()
  const [openIds, setOpenIds] = useState<Set<string>>(() => new Set(defaultOpenId ? [defaultOpenId] : []))

  function toggle(id: string) {
    setOpenIds((prev) => {
      const next = new Set(allowMultiple ? prev : [])
      if (prev.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  return (
    <div className={`accordion accordion--${tone}`}>
      {items.map((item, idx) => {
        const open = openIds.has(item.id)
        const buttonId = `${baseId}-btn-${item.id}`
        const panelId = `${baseId}-panel-${item.id}`
        return (
          <div key={item.id} className={`accordion__item ${open ? 'is-open' : ''}`.trim()}>
            <h3 className="accordion__heading">
              <button
                type="button"
                id={buttonId}
                className="accordion__trigger"
                aria-expanded={open}
                aria-controls={panelId}
                onClick={() => toggle(item.id)}
              >
                <span className="accordion__num" aria-hidden="true">
                  {String(idx + 1).padStart(2, '0')}
                </span>
                <span className="accordion__question">{item.question}</span>
                <span className="accordion__icon" aria-hidden="true">
                  <ChevronDown size={18} />
                </span>
              </button>
            </h3>
            <div id={panelId} role="region" aria-labelledby={buttonId} className="accordion__panel" aria-hidden={!open}>
              <div className="accordion__panel-inner">
                <p className="accordion__answer">{item.answer}</p>
              </div>
            </div>
          </div>
        )
      })}
    </div>
  )
}
