import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, test } from 'vitest'
import { isId, useIdParam } from './useIdParam'

function ShowId() {
  return <p>{String(useIdParam())}</p>
}

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/items/:id" element={<ShowId />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('isId', () => {
  test.each(['1', '42', '9007199254740991'])('accepts %s', (value) => {
    expect(isId(value)).toBe(true)
  })

  test.each(['', '0', '007', '-1', '1.5', '1e3', ' 1', 'abc', '00000000-0000-0000-0000-000000000001', '9007199254740992', '9223372036854775807'])(
    'rejects "%s"',
    (value) => {
      expect(isId(value)).toBe(false)
    },
  )
})

describe('useIdParam', () => {
  test('reads a numeric ID from the address', () => {
    renderAt('/items/42')
    expect(screen.getByText('42')).toBeInTheDocument()
  })

  test('gives NaN for anything else, so that the request fails', () => {
    renderAt('/items/abc')
    expect(screen.getByText('NaN')).toBeInTheDocument()
  })
})
