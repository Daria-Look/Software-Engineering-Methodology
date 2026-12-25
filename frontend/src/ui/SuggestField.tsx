import { useId, useLayoutEffect, useRef, useState } from 'react'

type Props = {
  label: string
  choices: string[]
  value: string
  onChange: (value: string) => void
  maxLength: number
  required?: boolean
  placeholder?: string
}

export function SuggestField({ label, choices, value, onChange, ...props }: Props) {
  const id = useId()
  const input = useRef<HTMLInputElement>(null)
  const list = useRef<HTMLUListElement>(null)
  const [query, setQuery] = useState<string | null>(null)
  const [active, setActive] = useState(-1)
  const items = choices.filter(choice => choice.toLowerCase().includes(query?.trim().toLowerCase() ?? ''))
  const open = query !== null && items.length > 0

  function close() {
    setQuery(null)
    setActive(-1)
  }

  function choose(choice: string) {
    onChange(choice)
    close()
    input.current?.focus()
  }

  useLayoutEffect(() => {
    if (!open) return
    const menu = list.current!
    function position() {
      const field = menu.parentElement!.getBoundingClientRect()
      const below = window.innerHeight - field.bottom
      const above = field.top > below && below < menu.scrollHeight + 8
      Object.assign(menu.style, {
        left: field.left + 'px', width: field.width + 'px',
        top: above ? 'auto' : field.bottom + 'px',
        bottom: above ? window.innerHeight - field.top + 'px' : 'auto',
        maxHeight: Math.min(300, (above ? field.top : below) - 6) + 'px',
      })
    }
    position()
    window.addEventListener('resize', position)
    window.addEventListener('scroll', position, true)
    return () => {
      window.removeEventListener('resize', position)
      window.removeEventListener('scroll', position, true)
    }
  }, [open, items.length])

  useLayoutEffect(() => {
    list.current?.children[active]?.scrollIntoView({ block: 'nearest' })
  }, [active])

  return <div className="field">
    <label htmlFor={id}>{label}</label>
    <div className="suggest">
      <input {...props} type="text" id={id} ref={input} value={value} role="combobox" autoComplete="off"
        aria-autocomplete="list" aria-expanded={open} aria-controls={open ? id + '-list' : undefined}
        aria-activedescendant={open && active >= 0 ? id + '-' + active : undefined}
        onBlur={close} onChange={event => {
          onChange(event.target.value)
          setQuery(event.target.value)
          setActive(-1)
        }} onKeyDown={event => {
          if (event.nativeEvent.isComposing) return
          if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault()
            if (!open) setQuery('')
            const last = (open ? items : choices).length - 1
            if (event.key === 'ArrowDown') setActive(active === last ? 0 : active + 1)
            else setActive(active <= 0 ? last : active - 1)
          } else if (open && event.key === 'Escape') {
            event.preventDefault()
            close()
          } else if (open && event.key === 'Enter' && active >= 0) {
            event.preventDefault()
            choose(items[active])
          }
        }} />
      <button type="button" className="suggest-toggle" tabIndex={-1} aria-expanded={open}
        aria-label={'Варианты поля «' + label + '»'} onMouseDown={event => event.preventDefault()}
        onClick={() => {
          input.current?.focus()
          if (open) close()
          else { setQuery(''); setActive(choices.indexOf(value)) }
        }} />
      {open && <ul id={id + '-list'} ref={list} className="suggestions" role="listbox" aria-label={label}>
        {items.map((choice, index) => <li key={choice} id={id + '-' + index} role="option"
          aria-selected={index === active} onMouseDown={event => event.preventDefault()}
          onMouseMove={() => setActive(index)} onClick={() => choose(choice)}>{choice}</li>)}
      </ul>}
    </div>
  </div>
}
