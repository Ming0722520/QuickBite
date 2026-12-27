<script setup lang="ts">
import { Button } from '@ui-sdk/vue/button'
import { Input } from '@ui-sdk/vue/input'
import { ref, useId } from 'vue'
import { useLoginMutation } from './commands'
import { errorText, isApiError } from './errors'
import { useOrderingLabels } from './labels'

const emit = defineEmits<{ signedIn: [] }>()
const labels = useOrderingLabels()
const id = useId()
const email = ref('')
const password = ref('')
const errorMessage = ref('')
const { mutateAsync: login, isPending } = useLoginMutation()

async function submit(): Promise<void> {
  if (isPending.value) return
  errorMessage.value = ''
  const trimmedEmail = email.value.trim()
  if (!trimmedEmail || !password.value) {
    errorMessage.value = labels.value.signInMissing
    return
  }
  try {
    await login({ email: trimmedEmail, password: password.value })
    password.value = ''
    emit('signedIn')
  } catch (error) {
    errorMessage.value =
      isApiError(error) && error.status === 401
        ? labels.value.signInError
        : errorText(error, labels.value)
  }
}
</script>

<template>
  <section class="qb-card mx-auto w-full max-w-md" :aria-labelledby="`${id}-title`">
    <h2 :id="`${id}-title`" class="text-lg font-semibold">{{ labels.signInTitle }}</h2>
    <p class="mt-1 text-sm text-[#52675c]">{{ labels.signInDescription }}</p>

    <form class="mt-4 flex flex-col gap-3" @submit.prevent="submit">
      <div class="flex flex-col gap-1">
        <label :for="`${id}-email`" class="text-sm font-medium">{{ labels.emailLabel }}</label>
        <Input
          :id="`${id}-email`"
          v-model="email"
          type="email"
          autocomplete="username"
          :placeholder="labels.emailPlaceholder"
        />
      </div>
      <div class="flex flex-col gap-1">
        <label :for="`${id}-password`" class="text-sm font-medium">
          {{ labels.passwordLabel }}
        </label>
        <Input
          :id="`${id}-password`"
          v-model="password"
          type="password"
          autocomplete="current-password"
        />
      </div>
      <p v-if="errorMessage" class="text-sm text-[#8a3025]" role="alert">{{ errorMessage }}</p>
      <Button type="submit" data-variant="solid" :disabled="isPending">
        {{ isPending ? labels.signInPending : labels.signInAction }}
      </Button>
    </form>

    <p class="mt-3 text-xs text-[#52675c]">{{ labels.demoHint }}</p>
  </section>
</template>
