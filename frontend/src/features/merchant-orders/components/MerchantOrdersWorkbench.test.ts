import type { MerchantOrder } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MerchantOrdersWorkbench from './MerchantOrdersWorkbench.vue'

class FakeEventSource {
  static instances: FakeEventSource[] = []
  readonly url: string
  readonly listeners = new Map<string, Set<(event: MessageEvent) => void>>()
  readyState = 0
  onerror: ((event: Event) => void) | null = null

  constructor(url: string) {
    this.url = url
    FakeEventSource.instances.push(this)
  }

  addEventListener(type: string, listener: (event: MessageEvent) => void): void {
    const listeners = this.listeners.get(type) ?? new Set<(event: MessageEvent) => void>()
    listeners.add(listener)
    this.listeners.set(type, listeners)
  }

  removeEventListener(type: string, listener: (event: MessageEvent) => void): void {
    this.listeners.get(type)?.delete(listener)
  }

  close(): void {
    this.readyState = 2
  }

  emit(type: string): void {
    const event = new MessageEvent(type, { data: '{}' })
    for (const listener of [...(this.listeners.get(type) ?? [])]) listener(event)
  }
}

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

const order: MerchantOrder = {
  orderId: 1024,
  storeId: 1,
  status: 'PAID',
  contactName: 'Ada Lovelace',
  contactPhone: '13800000000',
  deliveryAddress: '12 Market Street',
  remark: 'No cutlery',
  totalAmount: 24.5,
  paymentMethod: 'CARD',
  paidAt: '2026-12-26T06:00:00Z',
  createdAt: '2026-12-26T05:50:00Z',
  updatedAt: '2026-12-26T06:00:00Z',
  items: [{ itemId: 1, itemName: 'Chicken bowl', unitPrice: 12.25, quantity: 2 }],
}

afterEach(() => {
  FakeEventSource.instances = []
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('MerchantOrdersWorkbench', () => {
  it('requires a store before opening the live order stream', async () => {
    const wrapper = mount(MerchantOrdersWorkbench, {
      props: { storeId: null, status: null },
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

    expect(wrapper.text()).toContain('Choose a store')
    await wrapper.get('input[type="number"]').setValue('18')
    await wrapper.get('form').trigger('submit')

    expect(wrapper.emitted('update:storeId')).toEqual([[18]])
  })

  it('loads a snapshot, waits for connected compensation and renders payable orders', async () => {
    vi.stubGlobal('EventSource', FakeEventSource)
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/accept') && init?.method === 'POST') {
        return jsonResponse({ code: 0, message: 'ok', data: { ...order, status: 'PREPARING' } })
      }
      return jsonResponse({ code: 0, message: 'ok', data: [order] })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(MerchantOrdersWorkbench, {
      props: { storeId: 1, status: null },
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

    await vi.waitFor(() => expect(FakeEventSource.instances).toHaveLength(1))
    expect(FakeEventSource.instances[0]?.url).toBe('/api/merchant/stores/1/orders/event')
    FakeEventSource.instances[0]?.emit('connected')
    await flushPromises()
    await flushPromises()

    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('Ada Lovelace')
      expect(wrapper.text()).toContain('Chicken bowl')
      expect(wrapper.text()).toContain('Live updates connected')
    })
  })
})
