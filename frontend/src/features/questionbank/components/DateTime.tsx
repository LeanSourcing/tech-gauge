import { formatDateTime } from '../../../shared/format/date'

/** A backend instant, shown in the browser's language and time zone, with the exact value for assistive technology. */
export function DateTime({ value }: { value: string }) {
  return <time dateTime={value}>{formatDateTime(value)}</time>
}
