import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
import type { OrderDetail } from '@/shared/api/generated/models'
import { setLocale } from '@/shared/i18n'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as unknown as Response
}

const storeSearchData = {
  cities: ['Shanghai'],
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
  ],
}

function stubOrderingApi(): void {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url === '/api/stores') {
        return jsonResponse({ code: 0, message: 'ok', data: storeSearchData })
      }
      if (url === '/api/auth/me') {
        return jsonResponse({ code: 40100, message: 'Unauthorized', data: null }, 401)
      }
      throw new Error(`Unexpected request: ${url}`)
    }),
  )
}

async function mountApp(initialPath = '/') {
  const router = createAppRouter(createMemoryHistory())
  await router.push(initialPath)
  await router.isReady()

  const wrapper = mount(App, {
    global: {
      plugins: [router, [VueQueryPlugin, { queryClient: createAppQueryClient() }]],
    },
  })
  await flushPromises()
  return { router, wrapper }
}

afterEach(() => {
  vi.unstubAllGlobals()
  setLocale('en')
  localStorage.clear()
})

describe('application shell and routing', () => {
  it('renders the store search home page and switches it from English to Chinese', async () => {
    localStorage.clear()
    setLocale('en')
    stubOrderingApi()

    const { wrapper } = await mountApp('/')

    expect(wrapper.text()).toContain('Order fresh meals from nearby kitchens')
    expect(wrapper.text()).toContain('QuickBite Central Kitchen')
    expect(wrapper.get('a').attributes('href')).toBe('#main-content')

    const englishButton = wrapper.findAll('button').find((button) => button.text() === 'EN')
    const chineseButton = wrapper.findAll('button').find((button) => button.text() === '中文')

    expect(englishButton).toBeDefined()
    expect(chineseButton).toBeDefined()
    expect(englishButton?.attributes('aria-pressed')).toBe('true')
    expect(chineseButton?.attributes('aria-pressed')).toBe('false')

    await chineseButton?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('附近好店，现点现做')
    expect(wrapper.text()).toContain('QuickBite Central Kitchen')
    expect(englishButton?.attributes('aria-pressed')).toBe('false')
    expect(chineseButton?.attributes('aria-pressed')).toBe('true')
    expect(document.documentElement.lang).toBe('zh-CN')
  })

  it('keeps the runtime health check on /health and localizes it', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url.endsWith('/api/auth/me')) {
          return jsonResponse({ code: 40101, message: 'Login is required.', data: null }, 401)
        }
        if (url.endsWith('/api/health')) {
          return jsonResponse({ code: 0, message: 'ok', data: { status: 'UP', database: 'UP' } })
        }
        return jsonResponse({ code: 0, message: 'ok', data: null })
      }),
    )

    const { wrapper } = await mountApp('/health')

    expect(wrapper.text()).toContain('API and database reachable')
    expect(wrapper.text()).toContain('MySQL 8.4')
  })

  it('redirects an unknown path to the shell home route', async () => {
    const router = createAppRouter(createMemoryHistory())

    await router.push('/nonexistent')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/')
    expect(router.currentRoute.value.name).toBe('home')
  })

  it('guards each member-two route with explicit empty states for missing parameters', async () => {
    stubOrderingApi()
    const { router, wrapper } = await mountApp('/')

    await router.push('/orders')
    await flushPromises()
    expect(wrapper.text()).toContain('My orders')
    expect(wrapper.text()).toContain('Sign in to order')

    await router.push('/checkout')
    await flushPromises()
    expect(wrapper.text()).toContain('Choose a store first')

    await router.push('/stores/not-a-number')
    await flushPromises()
    expect(wrapper.text()).toContain('Store not found')

    await router.push('/pay/not-a-number')
    await flushPromises()
    expect(wrapper.text()).toContain('Order not found')
  })

  it('opens the signed-in customer order history from the shell navigation', async () => {
    const order: OrderDetail = {
      orderId: 1010,
      storeId: 1,
      storeName: 'QuickBite Central Kitchen',
      status: 'READY',
      contactName: 'Alex Morgan',
      contactPhone: '13800001001',
      deliveryAddress: '88 West Nanjing Road, Apt 602, Shanghai',
      remark: null,
      totalAmount: 50,
      paymentMethod: 'WALLET',
      paidAt: '2026-12-27T04:58:00Z',
      createdAt: '2026-12-27T04:55:00Z',
      updatedAt: '2026-12-27T05:00:00Z',
      items: [
        {
          itemId: 1,
          itemName: 'Herb Chicken Rice',
          unitPrice: 25,
          quantity: 2,
          lineTotal: 50,
        },
      ],
    }
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url === '/api/auth/me') {
          return jsonResponse({
            code: 0,
            message: 'ok',
            data: {
              userId: 1,
              email: null,
              fullName: 'Alex Morgan',
              phone: '13800001001',
              role: 'CUSTOMER',
            },
          })
        }
        if (url === '/api/stores') {
          return jsonResponse({ code: 0, message: 'ok', data: storeSearchData })
        }
        if (url === '/api/orders') {
          return jsonResponse({ code: 0, message: 'ok', data: [order] })
        }
        throw new Error(`Unexpected request: ${url}`)
      }),
    )

    const { router, wrapper } = await mountApp('/')
    await flushPromises()

    expect(wrapper.text()).toContain('Alex Morgan')
    const ordersLink = wrapper.findAll('a').find((link) => link.attributes('href') === '/orders')
    expect(ordersLink).toBeDefined()

    await router.push('/orders')
    await flushPromises()

    await vi.waitFor(() => {
      expect(router.currentRoute.value.name).toBe('orders')
      expect(wrapper.text()).toContain('#1010')
      expect(wrapper.text()).toContain('QuickBite Central Kitchen')
      expect(wrapper.text()).toContain('Herb Chicken Rice')
    })
  })
})
