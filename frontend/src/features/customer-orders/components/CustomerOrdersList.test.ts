/*
 * 测试数据：
 * - 当前顾客接口返回订单 1010：READY、总额 50.00、2 件菜品、QuickBite Central Kitchen。
 * - 空列表场景返回 data: []。
 * - 未登录场景返回 HTTP 401 / code 40100。
 *
 * 期望结果：
 * - 页面自动请求 /api/orders，渲染订单摘要，并支持点击进入该订单追踪。
 * - 空列表显示“No orders yet”。
 * - 401 显示登录提示，点击后发出 sign-in 事件。
 * - 未支付订单展示去支付与取消订单操作，并发出对应事件。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 模拟当前顾客订单、空结果和未登录响应。
 * 2. 挂载 CustomerOrdersList 并等待 Vue Query 完成请求。
 * 3. 断言请求地址、渲染内容、按钮事件和错误状态。
 */
import type { CustomerOrderSummary } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CustomerOrdersList from './CustomerOrdersList.vue'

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

function mountOrdersList() {
  return mount(CustomerOrdersList, {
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
}

const order: CustomerOrderSummary = {
  orderId: 1010,
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  status: 'READY',
  totalAmount: 50,
  itemCount: 2,
  deliveryAddress: '88 West Nanjing Road, Apt 602, Shanghai',
  paidAt: '2026-12-27T04:58:00Z',
  createdAt: '2026-12-27T04:55:00Z',
  updatedAt: '2026-12-27T05:00:00Z',
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('CustomerOrdersList', () => {
  it('loads current customer orders and opens one for tracking', async () => {
    const fetchMock = vi.fn(async (_input: RequestInfo | URL) =>
      jsonResponse({ code: 0, message: 'ok', data: [order] }),
    )
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mountOrdersList()

    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('#1010')
      expect(wrapper.text()).toContain('QuickBite Central Kitchen')
      expect(wrapper.text()).toContain('Ready for pickup')
      expect(wrapper.text()).toContain('¥50.00')
    })
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/orders')

    const trackButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Track order')
    if (!trackButton) throw new Error('Track order button was not found')
    await trackButton.trigger('click')

    expect(wrapper.emitted('open-order')).toEqual([[1010]])
  })

  it('shows the empty state when the customer has no orders', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: [] })),
    )
    const wrapper = mountOrdersList()

    await vi.waitFor(() => expect(wrapper.text()).toContain('No orders yet'))

    expect(wrapper.text()).toContain(
      'Orders placed with this account will appear here automatically.',
    )
  })

  it('asks an unauthenticated visitor to sign in', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        jsonResponse({ code: 40100, message: 'Login is required.', data: null }, 401),
      ),
    )
    const wrapper = mountOrdersList()

    await vi.waitFor(() => expect(wrapper.text()).toContain('Sign in to view orders'))
    const signInButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Sign in')
    if (!signInButton) throw new Error('Sign in button was not found')
    await signInButton.trigger('click')
    await flushPromises()

    expect(wrapper.emitted('sign-in')).toEqual([[]])
  })

  it('offers pay and cancel actions for pending orders', async () => {
    const pendingOrder: CustomerOrderSummary = {
      ...order,
      orderId: 1016,
      status: 'PENDING_PAYMENT',
      paidAt: null,
    }
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: [pendingOrder] })),
    )
    const wrapper = mountOrdersList()

    await vi.waitFor(() => expect(wrapper.text()).toContain('#1016'))
    const payButton = wrapper.findAll('button').find((button) => button.text().trim() === 'Pay now')
    const cancelButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Cancel order')
    if (!payButton || !cancelButton) throw new Error('Pending order actions were not found')
    await payButton.trigger('click')
    await cancelButton.trigger('click')

    expect(wrapper.emitted('pay-order')).toEqual([[1016]])
    expect(wrapper.emitted('cancel-order')).toEqual([[1016]])
  })
})
