import type { CourierProfile, DeliveryState, VehicleType } from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import {
  claimCourierDelivery,
  deliverCourierDelivery,
  pickupCourierDelivery,
  saveCourierProfile,
} from './api'
import { courierQueryKeys, refreshCourierSnapshots } from './queries'

export async function updateCourierProfileCommand(
  queryClient: QueryClient,
  vehicleType?: VehicleType,
  isAvailable?: boolean,
): Promise<CourierProfile> {
  const profile = await saveCourierProfile(vehicleType, isAvailable)
  queryClient.setQueryData(courierQueryKeys.profile, profile)
  return profile
}

export async function claimDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = await claimCourierDelivery(orderId)
  await refreshCourierSnapshots(queryClient)
  return state
}

export async function pickupDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = await pickupCourierDelivery(orderId)
  await refreshCourierSnapshots(queryClient)
  return state
}

export async function deliverDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = await deliverCourierDelivery(orderId)
  await refreshCourierSnapshots(queryClient)
  return state
}
