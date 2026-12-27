import type { OrderingRoute } from '@/features/ordering'
import { useRouter } from 'vue-router'

/** Translates ordering feature route intents into concrete router pushes. */
export function useOrderingNavigate() {
  const router = useRouter()

  function navigate(target: OrderingRoute): void {
    switch (target.name) {
      case 'stores':
        void router.push({ name: 'stores' })
        break
      case 'store':
        void router.push({ name: 'store', params: { id: String(target.storeId) } })
        break
      case 'checkout':
        void router.push({ name: 'checkout', query: { storeId: String(target.storeId) } })
        break
      case 'pay':
        void router.push({ name: 'pay', params: { orderId: String(target.orderId) } })
        break
      case 'orders':
        void router.push({ name: 'customer-orders' })
        break
    }
  }

  function openSignIn(redirect: string): void {
    void router.push({ path: '/login', query: { redirect } })
  }

  return { navigate, openSignIn }
}
