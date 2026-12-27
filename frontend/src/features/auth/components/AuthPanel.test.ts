import type { AuthUser } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AuthPanel from './AuthPanel.vue'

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

describe('AuthPanel', () => {
  it('submits credentials and emits the authenticated user', async () => {
    const user: AuthUser = {
      userId: 9,
      email: 'courier@quickbite.test',
      fullName: 'Drew Chen',
      phone: null,
      role: 'COURIER',
    }
    const fetchMock = vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: user }))
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(AuthPanel, {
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

    await wrapper.get('input[type="email"]').setValue('courier@quickbite.test')
    await wrapper.get('input[type="password"]').setValue('demo1234')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/auth/login',
      expect.objectContaining({ method: 'POST' }),
    )
    expect(wrapper.emitted('authenticated')).toEqual([[user]])
    expect(wrapper.text()).not.toContain('The email or password is incorrect.')
  })

  it('finds the registration tab and explains the courier-only registration rule', async () => {
    const wrapper = mount(AuthPanel, {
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

    const registerTab = wrapper
      .findAll('button')
      .find((button) => button.text() === 'Courier registration')
    expect(registerTab).toBeDefined()
    await registerTab?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain(
      'Self-service registration is currently available for couriers only.',
    )
    expect(wrapper.text()).toContain('Create courier account')
  })
})
