import type { CourierOrder, CourierProfile, DeliveryPoolItem } from '@/shared/api/generated/models'
import { useQuery, type QueryClient } from '@tanstack/vue-query'
import { fetchCourierOrders, fetchCourierProfile, fetchDeliveryPool } from './api'

export const courierQueryKeys = {
  profile: ['courier', 'profile'] as const,
  pool: ['courier', 'delivery-pool'] as const,
  orders: ['courier', 'orders'] as const,
}

export function useCourierProfileQuery() {
  return useQuery<CourierProfile>({
    queryKey: courierQueryKeys.profile,
    queryFn: ({ signal }) => fetchCourierProfile(signal),
    staleTime: 15_000,
  })
}

export function useDeliveryPoolQuery() {
  return useQuery<DeliveryPoolItem[]>({
    queryKey: courierQueryKeys.pool,
    queryFn: ({ signal }) => fetchDeliveryPool(signal),
    staleTime: 15_000,
  })
}

export function useCourierOrdersQuery() {
  return useQuery<CourierOrder[]>({
    queryKey: courierQueryKeys.orders,
    queryFn: ({ signal }) => fetchCourierOrders(signal),
    staleTime: 15_000,
  })
}

export async function refreshDeliveryPoolSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<DeliveryPoolItem[]> {
  const pool = await fetchDeliveryPool(signal)
  queryClient.setQueryData(courierQueryKeys.pool, pool)
  return pool
}

export async function refreshCourierOrdersSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<CourierOrder[]> {
  const orders = await fetchCourierOrders(signal)
  queryClient.setQueryData(courierQueryKeys.orders, orders)
  return orders
}

export async function refreshCourierProfileSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<CourierProfile> {
  const profile = await fetchCourierProfile(signal)
  queryClient.setQueryData(courierQueryKeys.profile, profile)
  return profile
}

export async function refreshCourierSnapshots(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<void> {
  await Promise.all([
    refreshDeliveryPoolSnapshot(queryClient, signal),
    refreshCourierOrdersSnapshot(queryClient, signal),
    refreshCourierProfileSnapshot(queryClient, signal),
  ])
}
