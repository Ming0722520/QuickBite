<script setup lang="ts">
import { QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed } from 'vue'
import { useLogoutMutation } from './commands'
import { errorText } from './errors'
import { useOrderingLabels } from './labels'
import { useSessionQuery } from './queries'
import SignInCard from './SignInCard.vue'

/**
 * Renders the default slot only for authenticated customer accounts. Guests
 * get the inline sign-in form, and non-customer roles can switch accounts.
 */
const labels = useOrderingLabels()
const { data, isPending, isError, error, refetch } = useSessionQuery()
const { mutateAsync: logout, isPending: loggingOut } = useLogoutMutation()
const user = computed(() => data.value ?? null)
const isCustomer = computed(() => user.value?.role === 'CUSTOMER')

async function switchAccount(): Promise<void> {
  try {
    await logout()
  } catch {
    // Keep the current account when logout fails.
  }
}
</script>

<template>
  <slot v-if="isCustomer" />

  <p v-else-if="isPending" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

  <QbState
    v-else-if="isError"
    kind="error"
    :title="labels.errorTitle"
    :description="errorText(error, labels)"
    :action-label="labels.retry"
    @action="refetch()"
  />

  <div v-else-if="user" class="qb-card mx-auto max-w-md text-center">
    <h2 class="text-lg font-semibold">{{ labels.customerOnlyTitle }}</h2>
    <p class="mt-1 text-sm text-[#52675c]">{{ labels.customerOnlyDescription }}</p>
    <Button
      class="mt-4"
      type="button"
      data-variant="outline"
      :disabled="loggingOut"
      @click="switchAccount"
    >
      {{ labels.switchAccount }}
    </Button>
  </div>

  <SignInCard v-else />
</template>
