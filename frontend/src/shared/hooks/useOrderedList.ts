import { useEffect, useRef, useState } from 'react'

type Key = number | string
type Direction = 'up' | 'down'

interface OrderedListOptions<T> {
  keyOf: (item: T) => Key
  /** How the item is named in announcements. */
  nameOf: (item: T) => string
  /** Called after a removal has been rendered, to move the focus somewhere useful, such as the control that adds items. */
  focusAfterRemove: () => void
}

/**
 * An ordered list edited in place: items are added at the end, removed, changed and moved one position up or down.
 * Every change is announced for screen readers (`announcement`, for a `role="status"` element). After a move, the
 * focus stays on the moved item's button, or goes to its other button when the item reached an end of the list.
 * Attach the move buttons with `moveButtonRef`.
 */
export function useOrderedList<T>(initial: () => T[], { keyOf, nameOf, focusAfterRemove }: OrderedListOptions<T>) {
  const [items, setItems] = useState(initial)
  const [announcement, setAnnouncement] = useState('')
  const buttons = useRef(new Map<string, HTMLButtonElement>())
  /** A move button (`key:up` or `key:down`), or `removed`. */
  const pendingFocus = useRef<string | null>(null)
  const afterRemove = useRef(focusAfterRemove)

  // Declared first, so that the effect below calls the latest callback
  useEffect(() => {
    afterRemove.current = focusAfterRemove
  })

  // The focus is moved after rendering, when the target exists and has its new disabled state
  useEffect(() => {
    const target = pendingFocus.current
    pendingFocus.current = null
    if (target === 'removed') {
      afterRemove.current()
    } else if (target) {
      const separator = target.lastIndexOf(':')
      const key = target.slice(0, separator)
      const direction = target.slice(separator + 1)
      const button = buttons.current.get(target)
      const other = buttons.current.get(`${key}:${direction === 'up' ? 'down' : 'up'}`)
      ;(button && !button.disabled ? button : other)?.focus()
    }
  }, [items])

  function update(key: Key, changes: Partial<T>) {
    setItems((current) => current.map((item) => (keyOf(item) === key ? { ...item, ...changes } : item)))
  }

  function add(item: T) {
    setItems((current) => [...current, item])
    setAnnouncement(`${nameOf(item)} added at the end of the list.`)
  }

  function remove(item: T) {
    pendingFocus.current = 'removed'
    setItems((current) => current.filter((candidate) => keyOf(candidate) !== keyOf(item)))
    setAnnouncement(`${nameOf(item)} removed.`)
  }

  function move(index: number, offset: -1 | 1) {
    const item = items[index]
    const next = [...items]
    next.splice(index, 1)
    next.splice(index + offset, 0, item)
    pendingFocus.current = `${keyOf(item)}:${offset < 0 ? 'up' : 'down'}`
    setItems(next)
    setAnnouncement(`${nameOf(item)} moved to position ${index + offset + 1} of ${items.length}.`)
  }

  function moveButtonRef(key: Key, direction: Direction) {
    return (element: HTMLButtonElement | null) => {
      if (element) {
        buttons.current.set(`${key}:${direction}`, element)
      } else {
        buttons.current.delete(`${key}:${direction}`)
      }
    }
  }

  return { items, update, add, remove, move, moveButtonRef, announcement }
}
