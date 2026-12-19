import { render } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, type Location } from 'react-router'
import { App } from '../app/App'
import { LocationSpy } from './LocationSpy'

/** Renders the whole application at the given path, as after a page load. `onLocation` sees every navigation. */
export function renderApp(path = '/', options: { onLocation?: (location: Location) => void } = {}) {
  const user = userEvent.setup()
  const view = render(
    <MemoryRouter initialEntries={[path]}>
      <App />
      {options.onLocation && <LocationSpy onLocation={options.onLocation} />}
    </MemoryRouter>,
  )
  return { user, ...view }
}
