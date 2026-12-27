<script setup lang="ts">
import { AuthPanel, UserRole, type AuthUser } from '@/features/auth'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

function safeRedirect(value: unknown): string | null {
  const raw = Array.isArray(value) ? value[0] : value
  if (
    typeof raw === 'string' &&
    raw.startsWith('/') &&
    !raw.startsWith('//') &&
    !raw.startsWith('/login')
  ) {
    return raw
  }
  return null
}

function destinationForRole(user: AuthUser): string {
  if (user.role === UserRole.MERCHANT) return '/merchant/orders'
  if (user.role === UserRole.COURIER) return '/courier'
  return '/orders'
}

function handleAuthenticated(user: AuthUser): void {
  void router.replace(safeRedirect(route.query.redirect) ?? destinationForRole(user))
}
</script>

<template>
  <div class="qb-page">
    <AuthPanel @authenticated="handleAuthenticated" />
  </div>
</template>
