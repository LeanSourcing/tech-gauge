import { Route, Routes } from 'react-router'
import { LoginPage } from '../features/auth/pages/LoginPage'
import { ChangePasswordPage } from '../features/auth/pages/ChangePasswordPage'
import { APPLICATION_ROLES } from '../features/auth/types'
import { SeniorityLevelListPage } from '../features/seniority/pages/SeniorityLevelListPage'
import { AppLayout } from './AppLayout'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { RequireAuth } from './RequireAuth'
import { RequireRole } from './RequireRole'

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<HomePage />} />
          <Route path="change-password" element={<ChangePasswordPage />} />
          <Route element={<RequireRole roles={APPLICATION_ROLES} />}>
            <Route path="seniority-levels" element={<SeniorityLevelListPage />} />
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  )
}
