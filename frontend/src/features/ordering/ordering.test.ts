import { setLocale } from '@/shared/i18n'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import type { Component } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import CashierView from './CashierView.vue'
import CheckoutView from './CheckoutView.vue'
import StoreSearchView from './StoreSearchView.vue'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as unknown as Response
}

function createTestQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0 },
      mutations: { retry: false },
    },
  })
}

function mountWithQuery(component: Component, props: Record<string, unknown>) {
  const queryClient = createTestQueryClient()
  return mount(component, {
    props,
    global: {
      plugins: [[VueQueryPlugin, { queryClient }]],
    },
  })
}

const customer = {
  userId: 1,
  email: 'customer@quickbite.test',
  fullName: 'Alex Morgan',
  phone: '13800001001',
  role: 'CUSTOMER',
}

const storeSearchData = {
  cities: ['Shanghai', 'Beijing'],
  stores: [
    {
      storeId: 1,
      name: 'QuickBite Central Kitchen',
      cuisineType: 'Asian Fusion',
      description: 'Rice bowls and drinks.',
      logoUrl: null,
      city: 'Shanghai',
      address: '100 Century Avenue',
      openingHours: '10:00-22:00',
      isOpen: true,
      availableDishCount: 5,
      matchedDishes: [],
    },
    {
      storeId: 2,
      name: 'QuickBite Riverside',
      cuisineType: 'Noodles',
      description: 'Hand-pulled noodles.',
      logoUrl: null,
      city: 'Shanghai',
      address: '18 Riverside Walk',
      openingHours: '11:00-21:00',
      isOpen: false,
      availableDishCount: 3,
      matchedDishes: ['Black Pepper Beef Noodles'],
    },
  ],
}

const checkoutPreview = {
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  storeOpen: true,
  storeCity: 'Shanghai',
  storeAddress: '100 Century Avenue',
  openingHours: '10:00-22:00',
  items: [
    {
      cartItemId: 501,
      itemId: 1,
      itemName: 'Herb Chicken Rice',
      unitPrice: 32,
      quantity: 2,
      lineTotal: 64,
      available: true,
    },
  ],
  totalQuantity: 2,
  totalAmount: 64,
  hasUnavailableItems: false,
  addresses: [
    {
      addressId: 1,
      label: 'Home',
      recipientName: 'Alex Morgan',
      recipientPhone: '13800000001',
      city: 'Shanghai',
      addressLine: '123 Century Avenue',
      isDefault: true,
    },
  ],
  defaultAddressId: 1,
}

const pendingOrder = {
  orderId: 1016,
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  status: 'PENDING_PAYMENT',
  contactName: 'Alex Morgan',
  contactPhone: '13800000001',
  deliveryAddress: '123 Century Avenue, Shanghai',
  remark: 'Less spicy',
  totalAmount: 64,
  paymentMethod: null,
  paidAt: null,
  createdAt: '2026-12-27T10:00:00Z',
  updatedAt: '2026-12-27T10:00:00Z',
  items: [{ itemId: 1, itemName: 'Herb Chicken Rice', unitPrice: 32, quantity: 2, lineTotal: 64 }],
}

const paidOrder = {
  ...pendingOrder,
  status: 'PAID',
  paymentMethod: 'WALLET',
  paidAt: '2026-12-27T10:01:00Z',
  updatedAt: '2026-12-27T10:01:00Z',
}

beforeEach(() => {
  setLocale('en')
})

afterEach(() => {
  vi.unstubAllGlobals()
  setLocale('en')
  localStorage.clear()
})

describe('StoreSearchView', () => {
  it('lists matching stores and emits URL filter updates on submit', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url === '/api/stores') {
        return jsonResponse({ code: 0, message: 'ok', data: storeSearchData })
      }
      throw new Error(`Unexpected request: ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWithQuery(StoreSearchView, { city: '', keyword: '' })
    await flushPromises()

    expect(wrapper.text()).toContain('2 stores')
    expect(wrapper.text()).toContain('QuickBite Central Kitchen')
    expect(wrapper.text()).toContain('QuickBite Riverside')
    expect(wrapper.text()).toContain('Closed now')

    await wrapper.get('input[type="search"]').setValue('  chicken  ')
    await wrapper.get('form').trigger('submit')

    expect(wrapper.emitted('update:filters')).toEqual([[{ city: '', keyword: 'chicken' }]])

    const viewButton = wrapper.findAll('button').find((button) => button.text() === 'View menu')
    expect(viewButton).toBeDefined()
    await viewButton?.trigger('click')
    expect(wrapper.emitted('navigate')).toEqual([[{ name: 'store', storeId: 1 }]])
  })

  it('renders an error state with retry when the search request fails', async () => {
    const fetchMock = vi.fn(async () =>
      jsonResponse({ code: 50000, message: 'Server error', data: null }, 500),
    )
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWithQuery(StoreSearchView, { city: '', keyword: '' })
    await flushPromises()

    expect(wrapper.text()).toContain('Something went wrong')
    expect(wrapper.text()).toContain('The request could not be completed')
    expect(wrapper.text()).toContain('Retry')
  })
})

describe('CheckoutView', () => {
  it('locks the order with the default address and navigates to the cashier', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/auth/me') {
        return jsonResponse({ code: 0, message: 'ok', data: customer })
      }
      if (url === '/api/orders/checkout-preview?storeId=1') {
        return jsonResponse({ code: 0, message: 'ok', data: checkoutPreview })
      }
      if (url === '/api/orders' && init?.method === 'POST') {
        return jsonResponse({ code: 0, message: 'ok', data: pendingOrder }, 201)
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWithQuery(CheckoutView, { storeId: 1 })
    await flushPromises()
    await flushPromises()

    expect(wrapper.text()).toContain('Confirm your order')
    expect(wrapper.text()).toContain('Herb Chicken Rice')
    expect(wrapper.text()).toContain('Alex Morgan')
    expect(wrapper.text()).toContain('123 Century Avenue')

    await wrapper.get('textarea').setValue('Less spicy')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url) === '/api/orders' && init?.method === 'POST',
    )
    expect(postCall).toBeDefined()
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      storeId: 1,
      addressId: 1,
      remark: 'Less spicy',
    })
    expect(wrapper.emitted('navigate')).toEqual([[{ name: 'pay', orderId: 1016 }]])
  })

  it('refetches the preview before reporting a 409 conflict', async () => {
    let previewCalls = 0
    const emptyPreview = {
      ...checkoutPreview,
      items: [],
      totalQuantity: 0,
      totalAmount: 0,
    }
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/auth/me') {
        return jsonResponse({ code: 0, message: 'ok', data: customer })
      }
      if (url === '/api/orders/checkout-preview?storeId=1') {
        previewCalls += 1
        return jsonResponse({
          code: 0,
          message: 'ok',
          data: previewCalls === 1 ? checkoutPreview : emptyPreview,
        })
      }
      if (url === '/api/orders' && init?.method === 'POST') {
        return jsonResponse({ code: 40900, message: 'Cart changed', data: null }, 409)
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWithQuery(CheckoutView, { storeId: 1 })
    await flushPromises()
    await flushPromises()

    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await flushPromises()

    expect(previewCalls).toBeGreaterThanOrEqual(2)
    expect(wrapper.text()).toContain('Nothing to check out')
    expect(wrapper.emitted('navigate')).toBeUndefined()
  })
})

describe('CashierView', () => {
  it('pays a pending order with the selected method and shows the paid state', async () => {
    let paid = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/auth/me') {
        return jsonResponse({ code: 0, message: 'ok', data: customer })
      }
      if (url === '/api/orders/1016' && (init?.method ?? 'GET') === 'GET') {
        return jsonResponse({ code: 0, message: 'ok', data: paid ? paidOrder : pendingOrder })
      }
      if (url === '/api/orders/1016/pay' && init?.method === 'POST') {
        paid = true
        return jsonResponse({ code: 0, message: 'ok', data: paidOrder })
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWithQuery(CashierView, { orderId: 1016 })
    await flushPromises()
    await flushPromises()

    expect(wrapper.text()).toContain('Cashier')
    expect(wrapper.text()).toContain('Pending payment')
    expect(wrapper.text()).toContain('Herb Chicken Rice')

    const radios = wrapper.findAll('input[type="radio"]')
    expect(radios).toHaveLength(3)
    await radios[1].setValue(true)

    const payButton = wrapper.findAll('button').find((button) => button.text().startsWith('Pay '))
    expect(payButton).toBeDefined()
    await payButton?.trigger('click')
    await flushPromises()
    await flushPromises()

    const payCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url) === '/api/orders/1016/pay' && init?.method === 'POST',
    )
    expect(payCall).toBeDefined()
    expect(JSON.parse(String(payCall?.[1]?.body))).toEqual({ paymentMethod: 'WALLET' })
    expect(wrapper.text()).toContain('Payment received')
    expect(wrapper.text()).toContain('Wallet')
  })
})
