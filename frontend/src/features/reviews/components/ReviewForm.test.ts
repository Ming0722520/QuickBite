import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ReviewForm from './ReviewForm.vue'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function createTestQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('ReviewForm', () => {
  it('explains that reviews unlock after delivery', () => {
    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: false, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })

    expect(wrapper.text()).toContain('Reviews can be submitted after the order is delivered.')
  })

  it('submits a rating and comment and emits the created review', async () => {
    const review = {
      orderId: 1024,
      rating: 5,
      comment: 'Hot and fast.',
      imageUrls: [],
      createdAt: '2026-12-26T06:30:00Z',
    }
    const fetchMock = vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: review }, 201))
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: true, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })

    const ratingButtons = wrapper.findAll('[role="radio"]')
    expect(ratingButtons.length).toBeGreaterThanOrEqual(5)
    await ratingButtons[4]?.trigger('click')
    await wrapper.get('textarea').setValue('Hot and fast.')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/orders/1024/reviews',
      expect.objectContaining({ method: 'POST' }),
    )
    expect(wrapper.emitted('submitted')?.[0]?.[0]).toEqual(review)
    expect(wrapper.text()).toContain('Review submitted. Thank you.')
  })
})
