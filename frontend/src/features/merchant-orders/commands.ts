import type { MerchantOrder, MerchantOrderFilterStatus } from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import { acceptOrder, markOrderReady } from './api'
import { merchantOrderKeys, refreshMerchantOrdersSnapshot } from './queries'

async function syncAfterMutation(
  queryClient: QueryClient,
  storeId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<void> {
  await queryClient.invalidateQueries({ queryKey: merchantOrderKeys.store(storeId) })
  await refreshMerchantOrdersSnapshot(queryClient, storeId, status)
}

export async function acceptMerchantOrderCommand(
  queryClient: QueryClient,
  storeId: number,
  orderId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<MerchantOrder> {
  const order = await acceptOrder(storeId, orderId)
  await syncAfterMutation(queryClient, storeId, status)
  return order
}

export async function readyMerchantOrderCommand(
  queryClient: QueryClient,
  storeId: number,
  orderId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<MerchantOrder> {
  const order = await markOrderReady(storeId, orderId)
  await syncAfterMutation(queryClient, storeId, status)
  return order
}
