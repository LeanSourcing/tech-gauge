import { useEffect } from 'react'
import { useLocation, useNavigate, type Location, type NavigateFunction } from 'react-router'

/** Test support: reports every location the router moves to, including its state. */
export function LocationSpy({ onLocation }: { onLocation: (location: Location) => void }) {
  const location = useLocation()
  useEffect(() => {
    onLocation(location)
  }, [location, onLocation])
  return null
}

/** Test support: hands over the router's navigate function. */
export function NavigateCapture({ onNavigate }: { onNavigate: (navigate: NavigateFunction) => void }) {
  const navigate = useNavigate()
  useEffect(() => {
    onNavigate(navigate)
  }, [navigate, onNavigate])
  return null
}
