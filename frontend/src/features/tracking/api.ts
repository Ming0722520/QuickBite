import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { getOrderTracking } from '@/shared/api/generated/endpoints/customer-tracking/customer-tracking'

export async function fetchOrderTracking(
  orderId: number,
  signal?: AbortSignal,
): Promise<TrackingSnapshot> {
  const response = await getOrderTracking(orderId, { signal })
  return response.data
}

export function orderTrackingEventUrl(orderId: number): string {
  return `/api/orders/${orderId}/tracking/event`
}
