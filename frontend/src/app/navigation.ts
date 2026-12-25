import { APPLICATION_ROLES, type ApplicationRole } from '../features/auth/types'

export interface NavigationItem {
  to: string
  label: string
  /** Shown to users with at least one of these roles. The backend enforces the same rule. */
  roles: readonly ApplicationRole[]
}

export const NAVIGATION: readonly NavigationItem[] = [
  { to: '/seniority-levels', label: 'Seniority levels', roles: APPLICATION_ROLES },
  { to: '/competencies', label: 'Competencies', roles: APPLICATION_ROLES },
  { to: '/engineering-roles', label: 'Engineering roles', roles: APPLICATION_ROLES },
  // Questions contain expected answers and rubrics
  { to: '/questions', label: 'Question bank', roles: ['TECHNICAL_ADMIN'] },
  // Read access for HR comes with the interviews (TPL D6)
  { to: '/interview-templates', label: 'Interview templates', roles: ['TECHNICAL_ADMIN'] },
  // Personal data: HR only until the interviews give hiring managers and interviewers their access (CAN C4)
  { to: '/candidates', label: 'Candidates', roles: ['HR'] },
  // HR's views never show question content; interviewers see it in "My interviews" (I44)
  { to: '/interviews', label: 'Interviews', roles: ['HR'] },
  { to: '/my-interviews', label: 'My interviews', roles: ['INTERVIEWER'] },
  // The reports of the interviews HR assigned them to; HR opens a report from the interview (RPT P5)
  { to: '/reports', label: 'Reports', roles: ['HIRING_MANAGER'] },
  // Who did what and when; no personal data or content (AUD O1)
  { to: '/audit-log', label: 'Audit log', roles: ['TECHNICAL_ADMIN'] },
]

export function navigationFor(
  roles: readonly ApplicationRole[],
  items: readonly NavigationItem[] = NAVIGATION,
): NavigationItem[] {
  return items.filter((item) => item.roles.some((role) => roles.includes(role)))
}
