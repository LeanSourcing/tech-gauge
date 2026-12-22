import { FormField } from '../../../shared/components/FormField'
import { browserTimeZone, MAX_DURATION_MINUTES, MIN_DURATION_MINUTES, type TimeValues } from '../types'

interface TimeFieldsProps {
  values: TimeValues
  onChange: (changes: Partial<TimeValues>) => void
  errors: Record<string, string>
  /** A scheduled interview must keep a time; a draft may have none. */
  timeRequired: boolean
  durationHint?: string
}

/** The time, typed in the browser's time zone and named in the hint, and the duration in minutes. */
export function TimeFields({ values, onChange, errors, timeRequired, durationHint }: TimeFieldsProps) {
  const zone = `Your time zone: ${browserTimeZone()}.`
  return (
    <>
      <FormField
        label={timeRequired ? 'Time' : 'Time (optional)'}
        name="scheduledAt"
        type="datetime-local"
        hint={timeRequired ? `${zone} In the future, if you change it.` : `${zone} In the future; leave it empty if it is not planned yet.`}
        value={values.time}
        onChange={(event) => onChange({ time: event.target.value })}
        error={errors.scheduledAt}
      />
      <FormField
        label="Duration in minutes"
        name="durationMinutes"
        type="number"
        inputMode="numeric"
        min={MIN_DURATION_MINUTES}
        max={MAX_DURATION_MINUTES}
        step={1}
        hint={durationHint ?? `From ${MIN_DURATION_MINUTES} to ${MAX_DURATION_MINUTES}.`}
        value={values.duration}
        onChange={(event) => onChange({ duration: event.target.value })}
        error={errors.durationMinutes}
      />
    </>
  )
}
