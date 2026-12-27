import { ApiRequestError } from '@/shared/api/request'
import type { OrderingLabels } from './labels'

export function isApiError(error: unknown): error is ApiRequestError {
  return error instanceof ApiRequestError
}

export function isUnauthorized(error: unknown): boolean {
  return isApiError(error) && error.status === 401
}

export function isForbidden(error: unknown): boolean {
  return isApiError(error) && error.status === 403
}

export function isNotFound(error: unknown): boolean {
  return isApiError(error) && error.status === 404
}

export function isConflict(error: unknown): boolean {
  return isApiError(error) && error.status === 409
}

/** Maps an API failure to a localized, user-facing sentence. */
export function errorText(error: unknown, labels: OrderingLabels): string {
  if (isApiError(error)) {
    if (error.status === 401) return labels.sessionExpired
    if (error.status === 403) return labels.customerOnlyDescription
    if (error.status === 404) return labels.notFoundDescription
    if (error.status === 409) return labels.conflictDescription
    if (error.status === 400) return error.message || labels.errorDescription
  }
  return labels.errorDescription
}
