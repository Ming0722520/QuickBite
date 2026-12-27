export { default as AuthPanel } from './components/AuthPanel.vue'
export { authLabels, type AuthLabels } from './labels'
export type { AuthUser } from '@/shared/api/generated/models'
export { UserRole } from '@/shared/api/generated/models/userRole'
export {
  authQueryKeys,
  registerCourierAndSignIn,
  signInWithPassword,
  signOutCurrentUser,
  useCurrentUserQuery,
} from './queries'
