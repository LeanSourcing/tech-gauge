import { render } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, type Location, type NavigateFunction } from 'react-router'
import { App } from '../app/App'
import { LocationSpy, NavigateCapture } from './LocationSpy'

/**
 * Renders the whole application at the given path, as after a page load. `onLocation` sees every navigation;
 * `onNavigate` receives the router's navigate function, for moves the user makes outside the page, such as typing an
 * address or using the browser's back button.
 */
export function renderApp(
  path = '/',
  options: { onLocation?: (location: Location) => void; onNavigate?: (navigate: NavigateFunction) => void } = {},
) {
  const user = userEvent.setup()
  const view = render(
    <MemoryRouter initialEntries={[path]}>
      <App />
      {options.onLocation && <LocationSpy onLocation={options.onLocation} />}
      {options.onNavigate && <NavigateCapture onNavigate={options.onNavigate} />}
    </MemoryRouter>,
  )
  return { user, ...view }
}
