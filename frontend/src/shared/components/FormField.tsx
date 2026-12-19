import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'
import styles from './FormField.module.css'

interface FieldProps {
  label: string
  hint?: string
  error?: string
}

interface ControlProps {
  id: string
  'aria-invalid': true | undefined
  'aria-describedby': string | undefined
}

/** The label, hint and error around a form control, linked to it so that they are announced with it. */
function Field({ label, hint, error, control }: FieldProps & { control: (props: ControlProps) => ReactNode }) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(' ') || undefined
  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      {hint && (
        <p id={hintId} className={styles.hint}>
          {hint}
        </p>
      )}
      {control({ id, 'aria-invalid': error ? true : undefined, 'aria-describedby': describedBy })}
      {error && (
        <p id={errorId} className={styles.error}>
          {error}
        </p>
      )}
    </div>
  )
}

type FormFieldProps = FieldProps & Omit<InputHTMLAttributes<HTMLInputElement>, 'id'>

/** A labelled input whose hint and error are announced with it. */
export function FormField({ label, hint, error, ...input }: FormFieldProps) {
  return <Field label={label} hint={hint} error={error} control={(control) => <input {...control} {...input} />} />
}

type TextAreaFieldProps = FieldProps & Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'id'>

/** A labelled multi-line text field. */
export function TextAreaField({ label, hint, error, ...textarea }: TextAreaFieldProps) {
  return (
    <Field label={label} hint={hint} error={error} control={(control) => <textarea rows={4} {...control} {...textarea} />} />
  )
}

type SelectFieldProps = FieldProps & Omit<SelectHTMLAttributes<HTMLSelectElement>, 'id'>

/** A labelled drop-down list; the options are its children. */
export function SelectField({ label, hint, error, children, ...select }: SelectFieldProps) {
  return (
    <Field
      label={label}
      hint={hint}
      error={error}
      control={(control) => (
        <select {...control} {...select}>
          {children}
        </select>
      )}
    />
  )
}
