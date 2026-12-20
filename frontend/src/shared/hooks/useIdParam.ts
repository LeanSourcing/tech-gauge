import { useParams } from 'react-router'

const ID = /^[1-9][0-9]*$/

/**
 * Whether text from the address is a numeric ID, for example a filter value. Only whole numbers that JavaScript holds
 * exactly (up to 2^53 - 1), so that the ID sent is the ID in the address.
 */
export function isId(value: string): boolean {
  return ID.test(value) && Number.isSafeInteger(Number(value))
}

/**
 * A numeric ID from the address, for example `id` in `/competencies/:id`. Anything else becomes `NaN`, which the
 * backend rejects (400), so the page shows its error state as for any other request that failed.
 */
export function useIdParam(name = 'id'): number {
  const value = useParams()[name]
  return value !== undefined && isId(value) ? Number(value) : NaN
}
