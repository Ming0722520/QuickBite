import type {
  CourierOrder,
  CourierProfile,
  CourierUpdateRequest,
  DeliveryPoolItem,
  DeliveryState,
  VehicleType,
} from '@/shared/api/generated/models'
import {
  claimDelivery,
  deliverDelivery,
  getCourierProfile,
  getDeliveryPool,
  listCourierOrders,
  pickupDelivery,
  updateCourierProfile,
} from '@/shared/api/generated/endpoints/courier/courier'

export async function fetchCourierProfile(signal?: AbortSignal): Promise<CourierProfile> {
  const response = await getCourierProfile({ signal })
  return response.data
}

export async function patchCourierProfile(request: CourierUpdateRequest): Promise<CourierProfile> {
  const response = await updateCourierProfile(request)
  return response.data
}

export async function fetchDeliveryPool(signal?: AbortSignal): Promise<DeliveryPoolItem[]> {
  const response = await getDeliveryPool({ signal })
  return response.data
}

export async function fetchCourierOrders(signal?: AbortSignal): Promise<CourierOrder[]> {
  const response = await listCourierOrders({ signal })
  return response.data
}

export async function claimCourierDelivery(orderId: number): Promise<DeliveryState> {
  const response = await claimDelivery(orderId)
  return response.data
}

export async function pickupCourierDelivery(orderId: number): Promise<DeliveryState> {
  const response = await pickupDelivery(orderId)
  return response.data
}

export async function deliverCourierDelivery(orderId: number): Promise<DeliveryState> {
  const response = await deliverDelivery(orderId)
  return response.data
}

export async function saveCourierProfile(
  vehicleType?: VehicleType,
  isAvailable?: boolean,
): Promise<CourierProfile> {
  return patchCourierProfile({
    ...(vehicleType === undefined ? {} : { vehicleType }),
    ...(isAvailable === undefined ? {} : { isAvailable }),
  })
}

export function courierPoolEventUrl(): string {
  return '/api/couriers/me/delivery-pool/event'
}
