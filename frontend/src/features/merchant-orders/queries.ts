import type { MerchantOrder, MerchantOrderFilterStatus } from '@/shared/api/generated/models'
import { useQuery, type QueryClient } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchMerchantOrders } from './api'

export const merchantOrderKeys = {
  all: ['merchant-orders'] as const,
  store: (storeId: number) => ['merchant-orders', storeId] as const,
  list: (storeId: number, status: MerchantOrderFilterStatus | null) =>
    ['merchant-orders', storeId, status ?? 'ALL'] as const,
}

export function useMerchantOrdersQuery(
  storeId: Ref<number | null>,
  status: Ref<MerchantOrderFilterStatus | null>,
) {
  return useQuery<MerchantOrder[]>({
    queryKey: computed(() => merchantOrderKeys.list(storeId.value ?? 0, status.value)),
    queryFn: ({ signal }) => {
      if (storeId.value === null) return Promise.resolve([])
      return fetchMerchantOrders(storeId.value, status.value, signal)
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 15_000,
  })
}

export async function refreshMerchantOrdersSnapshot(
  queryClient: QueryClient,
  storeId: number,
  status: MerchantOrderFilterStatus | null,
  signal?: AbortSignal,
): Promise<MerchantOrder[]> {
  const orders = await fetchMerchantOrders(storeId, status, signal)
  queryClient.setQueryData(merchantOrderKeys.list(storeId, status), orders)
  return orders
}
