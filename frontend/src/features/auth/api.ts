import type { AuthUser, LoginRequest, RegisterRequest } from '@/shared/api/generated/models'
import {
  getCurrentUser,
  login,
  logout,
  registerCourier,
} from '@/shared/api/generated/endpoints/auth/auth'

export async function fetchCurrentUser(signal?: AbortSignal): Promise<AuthUser> {
  const response = await getCurrentUser({ signal })
  return response.data
}

export async function loginAccount(request: LoginRequest): Promise<AuthUser> {
  const response = await login(request)
  return response.data
}

export async function registerCourierAccount(request: RegisterRequest): Promise<AuthUser> {
  const response = await registerCourier(request)
  return response.data
}

export async function logoutAccount(): Promise<void> {
  await logout()
}
