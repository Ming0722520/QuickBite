<script setup lang="ts">
import { CourierWorkspace } from '@/features/courier'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <CourierWorkspace @sign-in="openSignIn" />
  </div>
</template>
