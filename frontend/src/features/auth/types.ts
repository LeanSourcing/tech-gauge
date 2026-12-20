export const APPLICATION_ROLES = ['HR', 'INTERVIEWER', 'TECHNICAL_ADMIN', 'HIRING_MANAGER'] as const

export type ApplicationRole = (typeof APPLICATION_ROLES)[number]

export const ROLE_LABELS: Record<ApplicationRole, string> = {
  HR: 'HR',
  INTERVIEWER: 'Interviewer',
  TECHNICAL_ADMIN: 'Technical administrator',
  HIRING_MANAGER: 'Hiring manager',
}

/** `GET /api/v1/me`, and the `user` of every token response. */
export interface CurrentUser {
  id: number
  email: string
  firstName: string
  lastName: string
  /** Empty while the user must change a temporary password. */
  roles: ApplicationRole[]
  mustChangePassword: boolean
}

/** Login, refresh and password change. The refresh token is never in the body: it is an HttpOnly cookie. */
export interface TokenResponse {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
  user: CurrentUser
}

export interface LoginRequest {
  email: string
  password: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

/** The backend's password rules for new passwords. */
export const PASSWORD_MIN_LENGTH = 12
export const PASSWORD_MAX_LENGTH = 64
