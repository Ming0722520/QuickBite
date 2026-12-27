import type { CustomerOrderSummary } from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { fetchCustomerOrders } from './api'

export const customerOrderKeys = {
  all: ['customer-orders'] as const,
}

export function useCustomerOrdersQuery() {
  return useQuery<CustomerOrderSummary[]>({
    queryKey: customerOrderKeys.all,
    queryFn: ({ signal }) => fetchCustomerOrders(signal),
    staleTime: 0,
    refetchOnMount: 'always',
  })
}
