import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useRef } from 'react'
import { describe, expect, it } from 'vitest'
import { useOrderedList } from './useOrderedList'

interface Item {
  id: number
  name: string
}

function List({ initial }: { initial: Item[] }) {
  const addButton = useRef<HTMLButtonElement>(null)
  const list = useOrderedList<Item>(() => initial, {
    keyOf: (item) => item.id,
    nameOf: (item) => item.name,
    focusAfterRemove: () => addButton.current?.focus(),
  })
  return (
    <>
      <p role="status">{list.announcement}</p>
      <ol>
        {list.items.map((item, index) => (
          <li key={item.id}>
            {item.name}
            <button ref={list.moveButtonRef(item.id, 'up')} disabled={index === 0} onClick={() => list.move(index, -1)}>
              Up {item.name}
            </button>
            <button
              ref={list.moveButtonRef(item.id, 'down')}
              disabled={index === list.items.length - 1}
              onClick={() => list.move(index, 1)}
            >
              Down {item.name}
            </button>
            <button onClick={() => list.update(item.id, { name: `${item.name}!` })}>Rename {item.name}</button>
            <button onClick={() => list.remove(item)}>Remove {item.name}</button>
          </li>
        ))}
      </ol>
      <button ref={addButton} onClick={() => list.add({ id: 99, name: 'Added' })}>
        Add
      </button>
    </>
  )
}

const ITEMS = [
  { id: 1, name: 'First' },
  { id: 2, name: 'Second' },
  { id: 3, name: 'Third' },
]

function names() {
  return screen.getAllByRole('listitem').map((item) => item.firstChild?.textContent)
}

describe('useOrderedList', () => {
  it('moves an item, announces its position and keeps the focus on its button', async () => {
    const user = userEvent.setup()
    render(<List initial={ITEMS} />)

    await user.click(screen.getByRole('button', { name: 'Down First' }))

    expect(names()).toEqual(['Second', 'First', 'Third'])
    expect(screen.getByRole('status')).toHaveTextContent('First moved to position 2 of 3.')
    expect(screen.getByRole('button', { name: 'Down First' })).toHaveFocus()
  })

  it('moves the focus to the other button when the item reaches an end of the list', async () => {
    const user = userEvent.setup()
    render(<List initial={ITEMS} />)

    await user.click(screen.getByRole('button', { name: 'Up Second' }))

    expect(names()).toEqual(['Second', 'First', 'Third'])
    expect(screen.getByRole('button', { name: 'Up Second' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Down Second' })).toHaveFocus()
  })

  it('adds at the end, changes and removes items, and focuses as asked after a removal', async () => {
    const user = userEvent.setup()
    render(<List initial={ITEMS} />)

    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(names()).toEqual(['First', 'Second', 'Third', 'Added'])
    expect(screen.getByRole('status')).toHaveTextContent('Added added at the end of the list.')

    await user.click(screen.getByRole('button', { name: 'Rename Second' }))
    expect(names()).toEqual(['First', 'Second!', 'Third', 'Added'])

    await user.click(screen.getByRole('button', { name: 'Remove First' }))
    expect(names()).toEqual(['Second!', 'Third', 'Added'])
    expect(screen.getByRole('status')).toHaveTextContent('First removed.')
    expect(screen.getByRole('button', { name: 'Add' })).toHaveFocus()
  })
})
