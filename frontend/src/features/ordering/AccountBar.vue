<script setup lang="ts">
import { Button } from '@ui-sdk/vue/button'
import { computed } from 'vue'
import { useLogoutMutation } from './commands'
import { interpolate } from './format'
import { useOrderingLabels } from './labels'
import { useSessionQuery } from './queries'

const labels = useOrderingLabels()
const { data } = useSessionQuery()
const { mutateAsync: logout, isPending } = useLogoutMutation()
const user = computed(() => data.value ?? null)
const greeting = computed(() =>
  user.value ? interpolate(labels.value.signedInAs, { name: user.value.fullName }) : '',
)

async function signOut(): Promise<void> {
  try {
    await logout()
  } catch {
    // A failed logout leaves the session untouched; the user can retry.
  }
}
</script>

<template>
  <div v-if="user" class="flex flex-wrap items-center justify-end gap-2 text-sm text-[#52675c]">
    <span>{{ greeting }}</span>
    <Button type="button" data-variant="outline" :disabled="isPending" @click="signOut">
      {{ labels.signOut }}
    </Button>
  </div>
</template>
