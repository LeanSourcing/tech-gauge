import { useEffect, useState } from 'react'

interface LiveStatusProps {
  message: string | null
  className?: string
}

/**
 * A status region whose message is filled in just after it is rendered. Screen readers often do not announce text
 * that is already in a region when the page appears, for example after a redirect; a change to it is announced.
 */
export function LiveStatus({ message, className }: LiveStatusProps) {
  const [shown, setShown] = useState<string | null>(null)

  useEffect(() => {
    const timer = setTimeout(() => setShown(message), 50)
    return () => clearTimeout(timer)
  }, [message])

  return (
    <p role="status" className={className}>
      {shown}
    </p>
  )
}
