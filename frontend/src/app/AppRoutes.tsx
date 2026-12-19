import { Route, Routes } from 'react-router'
import { LoginPage } from '../features/auth/pages/LoginPage'
import { ChangePasswordPage } from '../features/auth/pages/ChangePasswordPage'
import { APPLICATION_ROLES } from '../features/auth/types'
import { SeniorityLevelCreatePage } from '../features/seniority/pages/SeniorityLevelCreatePage'
import { SeniorityLevelDetailsPage } from '../features/seniority/pages/SeniorityLevelDetailsPage'
import { SeniorityLevelEditPage } from '../features/seniority/pages/SeniorityLevelEditPage'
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
            <Route path="seniority-levels/:id" element={<SeniorityLevelDetailsPage />} />
          </Route>
          <Route element={<RequireRole roles={['TECHNICAL_ADMIN']} />}>
            <Route path="seniority-levels/new" element={<SeniorityLevelCreatePage />} />
            <Route path="seniority-levels/:id/edit" element={<SeniorityLevelEditPage />} />
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  )
}
