import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { useQuery, type QueryClient } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchOrderTracking } from './api'

export const trackingQueryKeys = {
  all: ['order-tracking'] as const,
  forOrder: (orderId: number) => ['order-tracking', orderId] as const,
}

export function useOrderTrackingQuery(orderId: Ref<number | null>) {
  return useQuery<TrackingSnapshot>({
    queryKey: computed(() => trackingQueryKeys.forOrder(orderId.value ?? 0)),
    queryFn: ({ signal }) => {
      if (orderId.value === null) return Promise.reject(new Error('Invalid order ID'))
      return fetchOrderTracking(orderId.value, signal)
    },
    enabled: computed(() => orderId.value !== null),
    staleTime: 15_000,
  })
}

export async function refreshOrderTrackingSnapshot(
  queryClient: QueryClient,
  orderId: number,
  signal?: AbortSignal,
): Promise<TrackingSnapshot> {
  const snapshot = await fetchOrderTracking(orderId, signal)
  queryClient.setQueryData(trackingQueryKeys.forOrder(orderId), snapshot)
  return snapshot
}
