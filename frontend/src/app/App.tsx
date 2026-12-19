import { AuthProvider } from '../features/auth/AuthProvider'
import { AppRoutes } from './AppRoutes'
import { ErrorBoundary } from './ErrorBoundary'

/** The application inside a router: `BrowserRouter` in the browser, `MemoryRouter` in tests. */
export function App() {
  return (
    <ErrorBoundary>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </ErrorBoundary>
  )
}
