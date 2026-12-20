import { render, screen } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { ActiveBadge, StatusBadge } from './StatusBadge'

describe('StatusBadge', () => {
  test('shows its text, so that the meaning does not depend on the colour', () => {
    render(<StatusBadge tone="warning">Draft</StatusBadge>)
    expect(screen.getByText('Draft')).toBeInTheDocument()
  })

  test.each([
    [true, 'Active'],
    [false, 'Inactive'],
  ])('says whether a record is active (%s)', (active, text) => {
    render(<ActiveBadge active={active} />)
    expect(screen.getByText(text)).toBeInTheDocument()
  })
})
