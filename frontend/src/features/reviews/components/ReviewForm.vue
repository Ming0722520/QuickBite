<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { Review } from '@/shared/api/generated/models'
import { formatDateTime } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldDescription, FieldError, FieldLabel } from '@ui-sdk/vue/field'
import { Rating, RatingItem } from '@ui-sdk/vue/rating'
import { Textarea } from '@ui-sdk/vue/textarea'
import { useQueryClient } from '@tanstack/vue-query'
import { LoaderCircle, Star } from '@lucide/vue'
import { computed, ref } from 'vue'
import { reviewLabels } from '../labels'
import { submitReviewCommand } from '../queries'

const props = defineProps<{
  orderId: number
  canReview: boolean
  reviewSubmitted: boolean
}>()

const emit = defineEmits<{
  submitted: [review: Review, submittedAt: string]
  'sign-in': []
}>()

const labels = computed(() => reviewLabels[locale.value])
const queryClient = useQueryClient()
const rating = ref<number | null>(null)
const comment = ref('')
const pending = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const localSubmittedAt = ref<string | null>(null)

const submitted = computed(() => props.reviewSubmitted || localSubmittedAt.value !== null)
const showForm = computed(() => props.canReview && !submitted.value)

async function submitReview(): Promise<void> {
  if (pending.value || submitted.value) return
  errorMessage.value = ''
  successMessage.value = ''

  if (rating.value === null) {
    errorMessage.value = labels.value.ratingRequired
    return
  }

  pending.value = true
  try {
    const review = await submitReviewCommand(queryClient, props.orderId, {
      rating: rating.value,
      comment: comment.value.trim() || null,
      imageUrls: [],
    })
    localSubmittedAt.value = review.createdAt
    successMessage.value = labels.value.success
    emit('submitted', review, review.createdAt)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && error.status === 409) {
      localSubmittedAt.value = new Date().toISOString()
      errorMessage.value = labels.value.alreadySubmitted
      emit(
        'submitted',
        {
          orderId: props.orderId,
          rating: rating.value,
          comment: comment.value.trim() || null,
          imageUrls: [],
          createdAt: localSubmittedAt.value,
        },
        localSubmittedAt.value,
      )
    } else {
      errorMessage.value = labels.value.failed
    }
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <div v-if="submitted" class="qb-card qb-review-submitted">
    <QbState
      kind="empty"
      :title="labels.success"
      :description="localSubmittedAt ? formatDateTime(localSubmittedAt, locale) : undefined"
    />
  </div>

  <div v-else-if="!canReview" class="qb-card qb-review-submitted">
    <QbState kind="empty" :title="labels.unavailable" />
  </div>

  <form v-else-if="showForm" class="qb-card qb-form-stack" @submit.prevent="submitReview">
    <header>
      <p class="qb-eyebrow">{{ labels.title }}</p>
      <h2 class="qb-review__title">{{ labels.title }}</h2>
      <p class="qb-review__subtitle">{{ labels.subtitle }}</p>
    </header>

    <Field
      name="review-rating"
      :invalid="errorMessage === labels.ratingRequired ? true : undefined"
    >
      <FieldLabel>{{ labels.rating }}</FieldLabel>
      <Rating v-model:value="rating" :aria-label="labels.ratingLabel" :max="5" required>
        <RatingItem v-slot="{ state }">
          <Star :size="25" :fill="state.fill === 1 ? 'currentColor' : 'none'" aria-hidden="true" />
        </RatingItem>
      </Rating>
      <FieldError match="valueMissing">{{ labels.ratingRequired }}</FieldError>
    </Field>

    <Field name="review-comment">
      <FieldLabel>
        {{ labels.comment }}
        <span class="qb-field-hint">{{ labels.optional }}</span>
      </FieldLabel>
      <Textarea
        v-model:value="comment"
        auto-resize
        :maxlength="500"
        :placeholder="labels.commentPlaceholder"
      />
      <FieldDescription>{{ comment.length }} {{ labels.commentCount }}</FieldDescription>
    </Field>

    <p class="qb-note">{{ labels.photoNotice }}</p>
    <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage && !submitted" class="qb-alert qb-alert--success" role="status">
      {{ successMessage }}
    </p>

    <div>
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
        <Star v-else :size="16" aria-hidden="true" />
        <span>{{ pending ? labels.submitting : labels.submit }}</span>
      </Button>
    </div>
  </form>
</template>

<style scoped>
.qb-review__title {
  margin: 0.25rem 0 0;
  font-size: 1.05rem;
}

.qb-review__subtitle {
  margin: 0.35rem 0 0;
  color: #52675c;
  font-size: 0.85rem;
  line-height: 1.6;
}

.qb-review-submitted :deep(.qb-state) {
  padding: 1rem 0;
}

:deep([data-slot='rating']) {
  display: flex;
  width: fit-content;
  gap: 0.15rem;
}

:deep([data-slot='rating-item']) {
  cursor: pointer;
  color: #bcc9c1;
}

:deep([data-slot='rating-item'][data-filled]),
:deep([data-slot='rating-item'][data-highlighted]) {
  color: #b56b08;
}

:deep([data-slot='rating-item'][data-disabled]) {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
