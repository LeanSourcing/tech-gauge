import { useEffect } from 'react'
import { useLocation, type Location } from 'react-router'

/** Test support: reports every location the router moves to, including its state. */
export function LocationSpy({ onLocation }: { onLocation: (location: Location) => void }) {
  const location = useLocation()
  useEffect(() => {
    onLocation(location)
  }, [location, onLocation])
  return null
}
