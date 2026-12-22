import { inject } from '@vercel/analytics'

export default defineNuxtPlugin(() => {
  // The script only exists on sites hosted by Vercel; anywhere else it is a 404.
  if (useRuntimeConfig().public.vercelAnalytics) inject()
})
