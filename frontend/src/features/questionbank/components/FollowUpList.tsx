import { useEffect, useRef, useState } from 'react'
import { TextAreaField } from '../../../shared/components/FormField'
import styles from '../../../shared/styles/pages.module.css'
import { FOLLOW_UP_MAX_LENGTH, MAX_FOLLOW_UPS } from '../types'
import listStyles from './FollowUpList.module.css'
import { followUp, followUpField, type FollowUp, type FormErrors } from './questionValues'

interface FollowUpListProps {
  items: FollowUp[]
  errors: FormErrors
  onChange: (items: FollowUp[]) => void
}

/**
 * Optional follow-up questions in the order they are asked. Like the role competency editor, the focus follows a
 * moved question, goes to a new one, and goes to "Add follow-up question" after a removal; each change is announced.
 */
export function FollowUpList({ items, errors, onChange }: FollowUpListProps) {
  const list = useRef<HTMLDivElement>(null)
  /** `<key>:up`, `<key>:down`, `<key>:text` or `add`, focused after the next render. */
  const pendingFocus = useRef<string | null>(null)
  const [announcement, setAnnouncement] = useState('')

  useEffect(() => {
    const target = pendingFocus.current
    pendingFocus.current = null
    const container = list.current
    if (!target || !container) {
      return
    }
    if (target === 'add') {
      container.querySelector<HTMLButtonElement>('[data-action="add"]')?.focus()
      return
    }
    const [key, action] = target.split(':')
    const row = container.querySelector(`[data-key="${key}"]`)
    if (action === 'text') {
      row?.querySelector('textarea')?.focus()
      return
    }
    const button = row?.querySelector<HTMLButtonElement>(`[data-action="${action}"]`)
    const other = row?.querySelector<HTMLButtonElement>(`[data-action="${action === 'up' ? 'down' : 'up'}"]`)
    ;(button && !button.disabled ? button : other)?.focus()
  }, [items])

  function add() {
    const item = followUp()
    pendingFocus.current = `${item.key}:text`
    onChange([...items, item])
    setAnnouncement(`Follow-up question ${items.length + 1} added.`)
  }

  function remove(index: number) {
    pendingFocus.current = 'add'
    onChange(items.filter((_, position) => position !== index))
    setAnnouncement(`Follow-up question ${index + 1} removed.`)
  }

  function move(index: number, offset: -1 | 1) {
    const next = [...items]
    const [item] = next.splice(index, 1)
    next.splice(index + offset, 0, item)
    pendingFocus.current = `${item.key}:${offset < 0 ? 'up' : 'down'}`
    onChange(next)
    setAnnouncement(`Follow-up question moved to position ${index + offset + 1} of ${items.length}.`)
  }

  return (
    <div ref={list}>
      <h3>Follow-up questions (optional)</h3>
      <p className={styles.muted}>
        At most {MAX_FOLLOW_UPS}, in the order they are asked, each up to {FOLLOW_UP_MAX_LENGTH} characters.
      </p>
      <p role="status" className="visually-hidden">
        {announcement}
      </p>
      {errors.followUpQuestions && (
        <p role="alert" className={styles.error}>
          {errors.followUpQuestions}
        </p>
      )}
      {items.length === 0 ? (
        <p className={styles.muted}>No follow-up questions.</p>
      ) : (
        <ol className={listStyles.list}>
          {items.map((item, index) => (
            <li key={item.key} data-key={item.key} className={listStyles.item}>
              <TextAreaField
                label={`Follow-up question ${index + 1}`}
                name={`followUpQuestions[${index}]`}
                rows={2}
                value={item.text}
                onChange={(event) => onChange(items.map((other) => (other.key === item.key ? { ...other, text: event.target.value } : other)))}
                error={errors[followUpField(item.key)]}
              />
              <div className={styles.actions}>
                <button
                  type="button"
                  className="secondary"
                  data-action="up"
                  aria-label={`Move follow-up question ${index + 1} up`}
                  disabled={index === 0}
                  onClick={() => move(index, -1)}
                >
                  ↑
                </button>
                <button
                  type="button"
                  className="secondary"
                  data-action="down"
                  aria-label={`Move follow-up question ${index + 1} down`}
                  disabled={index === items.length - 1}
                  onClick={() => move(index, 1)}
                >
                  ↓
                </button>
                <button type="button" className="secondary" aria-label={`Remove follow-up question ${index + 1}`} onClick={() => remove(index)}>
                  Remove
                </button>
              </div>
            </li>
          ))}
        </ol>
      )}
      <button type="button" className="secondary" data-action="add" onClick={add} disabled={items.length >= MAX_FOLLOW_UPS}>
        Add follow-up question
      </button>
      {items.length >= MAX_FOLLOW_UPS && <p className={styles.muted}>A question can have at most {MAX_FOLLOW_UPS} follow-up questions.</p>}
    </div>
  )
}
