<script setup lang="ts">
import type { OrderStatus } from '@/shared/api/generated/models'
import { QbBadge } from '@/shared/ui'
import { computed } from 'vue'
import { useOrderingLabels } from './labels'
import { orderStatusText, orderStatusTone } from './status'

const props = defineProps<{ status: OrderStatus }>()
const labels = useOrderingLabels()
const tone = computed(() => orderStatusTone(props.status))
const text = computed(() => orderStatusText(props.status, labels.value))
</script>

<template>
  <QbBadge :tone="tone">{{ text }}</QbBadge>
</template>
