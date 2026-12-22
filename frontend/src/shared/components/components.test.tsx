import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import userEvent from '@testing-library/user-event'
import { describe, expect, test, vi } from 'vitest'
import { ApiError } from '../api/problem'
import { ConfirmDialog } from './ConfirmDialog'
import { ConflictMessage } from './ConflictMessage'
import { EmptyState } from './EmptyState'
import { ErrorState } from './ErrorState'
import { CheckboxGroupField, FormField, RadioGroupField, SelectField, TextAreaField } from './FormField'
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

describe('TextAreaField and SelectField', () => {
  test('are labelled like FormField', () => {
    render(
      <>
        <TextAreaField label="Description" hint="Optional." error="is too long" />
        <SelectField label="Category" error="is required">
          <option value="">Choose</option>
        </SelectField>
      </>,
    )

    const textarea = screen.getByRole('textbox', { name: 'Description' })
    expect(textarea).toHaveAttribute('aria-invalid', 'true')
    expect(textarea).toHaveAccessibleDescription('Optional. is too long')
    expect(screen.getByRole('combobox', { name: 'Category' })).toHaveAccessibleDescription('is required')
  })
})

describe('RadioGroupField', () => {
  const options = [
    { value: '', label: 'No score yet' },
    { value: '1', label: '1' },
    { value: '2', label: '2' },
  ]

  function Group({ error }: { error?: string }) {
    const [value, setValue] = useState('')
    return <RadioGroupField label="Score" name="score" hint="1 is the lowest." error={error} options={options} value={value} onChange={setValue} />
  }

  test('groups the radio buttons under the legend; one is chosen, also with the keyboard', async () => {
    render(<Group />)

    const group = screen.getByRole('group', { name: 'Score' })
    expect(screen.getByRole('radio', { name: 'No score yet' })).toBeChecked()
    await userEvent.click(screen.getByRole('radio', { name: '1' }))
    expect(screen.getByRole('radio', { name: '1' })).toBeChecked()
    expect(screen.getByRole('radio', { name: 'No score yet' })).not.toBeChecked()
    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('radio', { name: '2' })).toBeChecked()
    expect(group).toContainElement(screen.getByRole('radio', { name: '2' }))
    expect(screen.getByRole('radio', { name: '2' })).toHaveAccessibleDescription('1 is the lowest.')
    expect(screen.getByRole('radio', { name: '2' })).not.toHaveAttribute('aria-invalid')
  })

  test('marks every radio button invalid and describes it with the error', () => {
    render(<Group error="must be between 1 and 5" />)

    for (const name of ['No score yet', '1', '2']) {
      const radio = screen.getByRole('radio', { name })
      expect(radio).toHaveAttribute('aria-invalid', 'true')
      expect(radio).toHaveAccessibleDescription('1 is the lowest. must be between 1 and 5')
    }
  })
})

describe('CheckboxGroupField', () => {
  const options = [
    { value: 'a', label: 'Senior' },
    { value: 'b', label: 'Lead' },
  ]

  function Group({ error }: { error?: string }) {
    const [selected, setSelected] = useState<string[]>(['a'])
    return (
      <CheckboxGroupField
        label="Seniority levels"
        name="levels"
        hint="Choose at least one."
        error={error}
        options={options}
        selected={selected}
        onChange={setSelected}
      />
    )
  }

  test('groups the checkboxes under the legend and changes the selection', async () => {
    render(<Group />)

    const group = screen.getByRole('group', { name: 'Seniority levels' })
    expect(screen.getByRole('checkbox', { name: 'Senior' })).toBeChecked()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Lead' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Senior' }))
    expect(screen.getByRole('checkbox', { name: 'Lead' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Senior' })).not.toBeChecked()
    expect(group).toContainElement(screen.getByRole('checkbox', { name: 'Lead' }))
    expect(screen.getByRole('checkbox', { name: 'Lead' })).toHaveAccessibleDescription('Choose at least one.')
    expect(screen.getByRole('checkbox', { name: 'Lead' })).not.toHaveAttribute('aria-invalid')
  })

  test('marks every checkbox invalid and describes it with the error', () => {
    render(<Group error="Choose a level." />)

    for (const name of ['Senior', 'Lead']) {
      const checkbox = screen.getByRole('checkbox', { name })
      expect(checkbox).toHaveAttribute('aria-invalid', 'true')
      expect(checkbox).toHaveAccessibleDescription('Choose at least one. Choose a level.')
    }
  })
})

describe('ConfirmDialog', () => {
  function Example({ onConfirm }: { onConfirm: () => void }) {
    const [open, setOpen] = useState(false)
    return (
      <>
        <button type="button" onClick={() => setOpen(true)}>
          Deactivate
        </button>
        <ConfirmDialog
          open={open}
          title="Deactivate this item?"
          message="It can be activated again."
          confirmLabel="Yes, deactivate"
          onConfirm={onConfirm}
          onCancel={() => setOpen(false)}
        />
      </>
    )
  }

  test('asks first, focusing Cancel, and returns the focus when cancelled', async () => {
    const onConfirm = vi.fn()
    render(<Example onConfirm={onConfirm} />)

    await userEvent.click(screen.getByRole('button', { name: 'Deactivate' }))
    const dialog = screen.getByRole('dialog', { name: 'Deactivate this item?' })
    expect(dialog).toHaveAccessibleDescription('It can be activated again.')
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus()
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Deactivate' })).toHaveFocus()
    expect(onConfirm).not.toHaveBeenCalled()
  })

  test('Escape cancels', async () => {
    render(<Example onConfirm={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Deactivate' }))
    fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('confirms', async () => {
    const onConfirm = vi.fn()
    render(<Example onConfirm={onConfirm} />)

    await userEvent.click(screen.getByRole('button', { name: 'Deactivate' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, deactivate' }))

    expect(onConfirm).toHaveBeenCalledOnce()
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
