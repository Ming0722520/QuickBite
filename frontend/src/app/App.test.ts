import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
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
})
