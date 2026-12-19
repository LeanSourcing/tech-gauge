import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, test, vi } from 'vitest'
import { ApiError } from '../api/problem'
import { ConflictMessage } from './ConflictMessage'
import { EmptyState } from './EmptyState'
import { ErrorState } from './ErrorState'
import { FormField } from './FormField'
import { LoadingState } from './LoadingState'
import { Pagination } from './Pagination'

describe('Pagination', () => {
  test('moves between pages and disables the ends', async () => {
    const onChange = vi.fn()
    const { rerender } = render(<Pagination page={0} totalPages={3} onChange={onChange} />)

    expect(screen.getByRole('navigation', { name: 'Pagination' })).toHaveTextContent('Page 1 of 3')
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(onChange).toHaveBeenCalledWith(1)

    rerender(<Pagination page={2} totalPages={3} onChange={onChange} />)
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(onChange).toHaveBeenLastCalledWith(1)
  })

  test('is hidden when everything fits on one page', () => {
    render(<Pagination page={0} totalPages={1} onChange={vi.fn()} />)

    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })
})

describe('FormField', () => {
  test('links the label, the hint and the error to the input', () => {
    render(<FormField label="Name" hint="At most 100 characters." error="must not be blank" />)

    const input = screen.getByRole('textbox', { name: 'Name' })
    expect(input).toHaveAttribute('aria-invalid', 'true')
    expect(input).toHaveAccessibleDescription('At most 100 characters. must not be blank')
  })

  test('is valid without an error', () => {
    render(<FormField label="Name" />)

    const input = screen.getByRole('textbox', { name: 'Name' })
    expect(input).not.toHaveAttribute('aria-invalid')
    expect(input).not.toHaveAttribute('aria-describedby')
  })
})

describe('states', () => {
  test('announce loading and errors', async () => {
    const onRetry = vi.fn()
    render(
      <>
        <LoadingState label="Loading levels" />
        <ErrorState error={new ApiError(0, null)} onRetry={onRetry} />
        <EmptyState message="Nothing here." />
      </>,
    )

    expect(screen.getByRole('status')).toHaveTextContent('Loading levels…')
    expect(screen.getByRole('alert')).toHaveTextContent('The server cannot be reached.')
    expect(screen.getByText('Nothing here.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(onRetry).toHaveBeenCalledOnce()
  })

  test('offer to load the latest version after a conflict', async () => {
    const onReload = vi.fn()
    render(<ConflictMessage onReload={onReload} />)

    expect(screen.getByRole('alert')).toHaveTextContent('Your changes were not saved.')
    await userEvent.click(screen.getByRole('button', { name: 'Load the latest version' }))
    expect(onReload).toHaveBeenCalledOnce()
  })
})
