import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, test } from 'vitest'
import { AuthProvider } from '../features/auth/AuthProvider'
import { startSession } from '../features/auth/session'
import type { ApplicationRole } from '../features/auth/types'
import { tokens } from '../test/fixtures'
import { RequireRole } from './RequireRole'

function renderAdminPageAs(roles: ApplicationRole[]) {
  startSession(tokens('token-1', { roles }))
  render(
    <MemoryRouter initialEntries={['/admin']}>
      <AuthProvider>
        <Routes>
          <Route element={<RequireRole roles={['TECHNICAL_ADMIN']} />}>
            <Route path="/admin" element={<h1>Administration</h1>} />
          </Route>
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('RequireRole', () => {
  test('shows the page to users with the role', () => {
    renderAdminPageAs(['HR', 'TECHNICAL_ADMIN'])

    expect(screen.getByRole('heading', { name: 'Administration' })).toBeInTheDocument()
  })

  test('shows a no-access page to other users', () => {
    renderAdminPageAs(['HR', 'INTERVIEWER'])

    expect(screen.getByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Administration' })).not.toBeInTheDocument()
  })
})
