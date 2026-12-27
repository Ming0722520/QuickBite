<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { AuthUser } from '@/shared/api/generated/models'
import { UserRole } from '@/shared/api/generated/models/userRole'
import { VehicleType } from '@/shared/api/generated/models/vehicleType'
import { locale } from '@/shared/i18n'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldDescription, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import {
  PasswordInput,
  PasswordInputControl,
  PasswordInputToggle,
} from '@ui-sdk/vue/password-input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectItemIndicator,
  SelectTrigger,
  SelectValue,
} from '@ui-sdk/vue/select'
import { Tabs, TabsIndicator, TabsList, TabsPanel, TabsTab } from '@ui-sdk/vue/tabs'
import { useQueryClient } from '@tanstack/vue-query'
import { Check, ChevronDown, Eye, LoaderCircle, LockKeyhole } from '@lucide/vue'
import { computed, ref } from 'vue'
import { authLabels } from '../labels'
import { registerCourierAndSignIn, signInWithPassword } from '../queries'

type AuthMode = 'login' | 'register'

const props = withDefaults(defineProps<{ initialMode?: AuthMode }>(), {
  initialMode: 'login',
})
const emit = defineEmits<{ authenticated: [user: AuthUser] }>()

const labels = computed(() => authLabels[locale.value])
const queryClient = useQueryClient()
const mode = ref<AuthMode>(props.initialMode)

const email = ref('')
const password = ref('')
const fullName = ref('')
const phone = ref('')
const vehicleType = ref<VehicleType>(VehicleType.EBIKE)

const pending = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const vehicleItems = computed(() => [
  { value: VehicleType.BICYCLE, label: labels.value.vehicleBicycle },
  { value: VehicleType.EBIKE, label: labels.value.vehicleEbike },
  { value: VehicleType.MOTORCYCLE, label: labels.value.vehicleMotorcycle },
])

function resetFeedback(): void {
  errorMessage.value = ''
  successMessage.value = ''
}

async function submitLogin(): Promise<void> {
  if (pending.value) return
  resetFeedback()
  pending.value = true
  try {
    const user = await signInWithPassword(queryClient, {
      email: email.value.trim(),
      password: password.value,
    })
    emit('authenticated', user)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      errorMessage.value = labels.value.loginInvalid
    } else {
      errorMessage.value = labels.value.loginFailed
    }
  } finally {
    pending.value = false
  }
}

async function submitRegistration(): Promise<void> {
  if (pending.value) return
  resetFeedback()
  pending.value = true
  try {
    const user = await registerCourierAndSignIn(queryClient, {
      email: email.value.trim(),
      password: password.value,
      fullName: fullName.value.trim(),
      phone: phone.value.trim() || null,
      role: UserRole.COURIER,
      vehicleType: vehicleType.value,
    })
    successMessage.value = labels.value.registrationSuccess
    emit('authenticated', user)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 409) {
      errorMessage.value = labels.value.registrationConflict
    } else {
      errorMessage.value = labels.value.registrationFailed
    }
  } finally {
    pending.value = false
  }
}

function handleModeChange(next: AuthMode | null): void {
  if (next === 'login' || next === 'register') mode.value = next
  resetFeedback()
}
</script>

<template>
  <section class="qb-auth-panel">
    <header class="qb-page-heading">
      <div>
        <p class="qb-eyebrow">QuickBite</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
    </header>

    <div class="qb-card qb-auth-panel__card">
      <Tabs :value="mode" @value-change="handleModeChange">
        <TabsList class="qb-tabs-list" :aria-label="labels.title">
          <TabsTab value="login">{{ labels.signInTab }}</TabsTab>
          <TabsTab value="register">{{ labels.registerTab }}</TabsTab>
          <TabsIndicator class="qb-tabs-indicator" />
        </TabsList>

        <TabsPanel value="login" class="qb-auth-panel__panel">
          <form class="qb-form-stack" @submit.prevent="submitLogin">
            <Field name="login-email">
              <FieldLabel>{{ labels.email }}</FieldLabel>
              <Input
                v-model:value="email"
                type="email"
                autocomplete="email"
                :placeholder="labels.emailPlaceholder"
                required
              />
            </Field>

            <Field name="login-password">
              <FieldLabel>{{ labels.password }}</FieldLabel>
              <PasswordInput
                v-model:value="password"
                name="password"
                auto-complete="current-password"
              >
                <PasswordInputControl required />
                <PasswordInputToggle :aria-label="labels.showPassword">
                  <Eye :size="16" aria-hidden="true" />
                </PasswordInputToggle>
              </PasswordInput>
              <FieldDescription>{{ labels.passwordHint }}</FieldDescription>
            </Field>

            <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">
              {{ errorMessage }}
            </p>

            <Button
              type="submit"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="pending"
            >
              <LoaderCircle
                v-if="pending"
                :size="16"
                class="animate-spin motion-reduce:animate-none"
                aria-hidden="true"
              />
              <LockKeyhole v-else :size="16" aria-hidden="true" />
              <span>{{ pending ? labels.signingIn : labels.signIn }}</span>
            </Button>
          </form>
        </TabsPanel>

        <TabsPanel value="register" class="qb-auth-panel__panel">
          <p class="qb-note">{{ labels.courierOnlyNote }}</p>
          <form class="qb-form-stack" @submit.prevent="submitRegistration">
            <Field name="register-name">
              <FieldLabel>{{ labels.fullName }}</FieldLabel>
              <Input
                v-model:value="fullName"
                autocomplete="name"
                :placeholder="labels.namePlaceholder"
                maxlength="80"
                required
              />
            </Field>

            <Field name="register-email">
              <FieldLabel>{{ labels.email }}</FieldLabel>
              <Input
                v-model:value="email"
                type="email"
                autocomplete="email"
                :placeholder="labels.emailPlaceholder"
                maxlength="120"
                required
              />
            </Field>

            <Field name="register-phone">
              <FieldLabel>
                {{ labels.phone }}
                <span class="qb-field-hint">{{ labels.phoneOptional }}</span>
              </FieldLabel>
              <Input
                v-model:value="phone"
                type="tel"
                autocomplete="tel"
                :placeholder="labels.phonePlaceholder"
                maxlength="30"
              />
            </Field>

            <Field name="register-vehicle">
              <FieldLabel>{{ labels.vehicle }}</FieldLabel>
              <Select v-model:value="vehicleType" :items="vehicleItems">
                <SelectTrigger class="qb-select-trigger">
                  <SelectValue />
                  <ChevronDown :size="16" aria-hidden="true" />
                </SelectTrigger>
                <SelectContent class="qb-select-content">
                  <SelectItem
                    v-for="option in vehicleItems"
                    :key="option.value"
                    :value="option.value"
                  >
                    {{ option.label }}
                    <SelectItemIndicator>
                      <Check :size="14" aria-hidden="true" />
                    </SelectItemIndicator>
                  </SelectItem>
                </SelectContent>
              </Select>
            </Field>

            <Field name="register-password">
              <FieldLabel>{{ labels.password }}</FieldLabel>
              <PasswordInput v-model:value="password" name="password" auto-complete="new-password">
                <PasswordInputControl minlength="8" maxlength="72" required />
                <PasswordInputToggle :aria-label="labels.showPassword">
                  <Eye :size="16" aria-hidden="true" />
                </PasswordInputToggle>
              </PasswordInput>
              <FieldDescription>{{ labels.passwordHint }}</FieldDescription>
            </Field>

            <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">
              {{ errorMessage }}
            </p>
            <p v-if="successMessage" class="qb-alert qb-alert--success" role="status">
              {{ successMessage }}
            </p>

            <Button
              type="submit"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="pending"
            >
              <LoaderCircle
                v-if="pending"
                :size="16"
                class="animate-spin motion-reduce:animate-none"
                aria-hidden="true"
              />
              <span>{{ pending ? labels.creatingAccount : labels.createCourierAccount }}</span>
            </Button>
          </form>
        </TabsPanel>
      </Tabs>
    </div>
  </section>
</template>

<style scoped>
.qb-auth-panel {
  width: min(100%, 34rem);
  margin-inline: auto;
}

.qb-auth-panel__card {
  overflow: visible;
}

.qb-auth-panel__panel {
  padding-top: 1.25rem;
}
</style>
