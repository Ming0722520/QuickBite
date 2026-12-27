import { ApiRequestError } from '@/shared/api/request'
import type { AuthUser, LoginRequest, RegisterRequest } from '@/shared/api/generated/models'
import { useQuery, type QueryClient } from '@tanstack/vue-query'
import { fetchCurrentUser, loginAccount, logoutAccount, registerCourierAccount } from './api'

export const authQueryKeys = {
  current: ['auth', 'current'] as const,
}

function isUnauthorized(error: unknown): boolean {
  return error instanceof ApiRequestError && error.status === 401
}

export function useCurrentUserQuery() {
  return useQuery<AuthUser | null>({
    queryKey: authQueryKeys.current,
    queryFn: async ({ signal }) => {
      try {
        return await fetchCurrentUser(signal)
      } catch (error) {
        if (isUnauthorized(error)) return null
        throw error
      }
    },
    staleTime: 15_000,
  })
}

export async function signInWithPassword(
  queryClient: QueryClient,
  request: LoginRequest,
): Promise<AuthUser> {
  const user = await loginAccount(request)
  queryClient.setQueryData(authQueryKeys.current, user)
  return user
}

export async function registerCourierAndSignIn(
  queryClient: QueryClient,
  request: RegisterRequest,
): Promise<AuthUser> {
  const user = await registerCourierAccount(request)
  queryClient.setQueryData(authQueryKeys.current, user)
  return user
}

export async function signOutCurrentUser(queryClient: QueryClient): Promise<void> {
  try {
    await logoutAccount()
  } finally {
    queryClient.setQueryData(authQueryKeys.current, null)
  }
}
