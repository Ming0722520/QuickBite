import type { Review, ReviewCreateRequest } from '@/shared/api/generated/models'
import { createReview } from '@/shared/api/generated/endpoints/reviews/reviews'

export async function submitOrderReview(
  orderId: number,
  request: ReviewCreateRequest,
): Promise<Review> {
  const response = await createReview(orderId, request)
  return response.data
}
