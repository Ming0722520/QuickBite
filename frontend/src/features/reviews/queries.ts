import type { Review, ReviewCreateRequest } from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import { submitOrderReview } from './api'

export async function submitReviewCommand(
  _queryClient: QueryClient,
  orderId: number,
  request: ReviewCreateRequest,
): Promise<Review> {
  return submitOrderReview(orderId, request)
}
