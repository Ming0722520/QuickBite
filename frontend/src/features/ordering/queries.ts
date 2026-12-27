import type { OrderStatus } from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import * as api from './api'

/**
 * Hierarchical query keys for the ordering feature. Store-scoped keys always
 * embed the scope ID so carts, menus and checkout snapshots never bleed across
 * stores and never use cross-key placeholder data.
 */
export const orderingKeys = {
  all: ['ordering'] as const,
  // Shared with `features/auth` (`authQueryKeys.current`) so the shell header,
  // the /login page and the ordering sign-in card all observe one session cache.
  session: ['auth', 'current'] as const,
  storesRoot: ['ordering', 'stores'] as const,
  stores: (city: string, keyword: string) => ['ordering', 'stores', { city, keyword }] as const,
  storeMenuRoot: ['ordering', 'menu'] as const,
  storeMenu: (storeId: number) => ['ordering', 'menu', storeId] as const,
  cartRoot: ['ordering', 'cart'] as const,
  cart: (storeId: number) => ['ordering', 'cart', storeId] as const,
  checkoutRoot: ['ordering', 'checkout'] as const,
  checkoutPreview: (storeId: number) => ['ordering', 'checkout', storeId] as const,
  ordersRoot: ['ordering', 'orders'] as const,
  orderListsRoot: ['ordering', 'orders', 'list'] as const,
  orderList: (status: OrderStatus | 'ALL') => ['ordering', 'orders', 'list', status] as const,
  orderDetailRoot: ['ordering', 'orders', 'detail'] as const,
  orderDetail: (orderId: number) => ['ordering', 'orders', 'detail', orderId] as const,
}

export function useSessionQuery() {
  return useQuery({
    queryKey: orderingKeys.session,
    queryFn: ({ signal }) => api.fetchSession(signal),
    staleTime: 60_000,
  })
}

export function useStoreSearchQuery(city: () => string, keyword: () => string) {
  return useQuery({
    queryKey: computed(() => orderingKeys.stores(city(), keyword())),
    queryFn: ({ signal }) => api.fetchStores(city(), keyword(), signal),
  })
}

export function useStoreMenuQuery(storeId: () => number) {
  return useQuery({
    queryKey: computed(() => orderingKeys.storeMenu(storeId())),
    queryFn: ({ signal }) => api.fetchStoreMenu(storeId(), signal),
  })
}

export function useCartQuery(storeId: () => number, enabled: () => boolean) {
  return useQuery({
    queryKey: computed(() => orderingKeys.cart(storeId())),
    queryFn: ({ signal }) => api.fetchCart(storeId(), signal),
    enabled: computed(() => enabled()),
  })
}

export function useCheckoutPreviewQuery(storeId: () => number, enabled: () => boolean) {
  return useQuery({
    queryKey: computed(() => orderingKeys.checkoutPreview(storeId())),
    queryFn: ({ signal }) => api.fetchCheckoutPreview(storeId(), signal),
    enabled: computed(() => enabled()),
  })
}

export function useOrdersQuery(status: () => OrderStatus | undefined, enabled: () => boolean) {
  return useQuery({
    queryKey: computed(() => orderingKeys.orderList(status() ?? 'ALL')),
    queryFn: ({ signal }) => api.fetchOrders(status(), signal),
    enabled: computed(() => enabled()),
  })
}

export function useOrderQuery(orderId: () => number, enabled: () => boolean) {
  return useQuery({
    queryKey: computed(() => orderingKeys.orderDetail(orderId())),
    queryFn: ({ signal }) => api.fetchOrder(orderId(), signal),
    enabled: computed(() => enabled()),
  })
}
