import { fetchOverview } from './api'
import { useResource } from './useResource'

export function useOverview() {
  const { data: overview, error: failed, load } = useResource(fetchOverview)
  return { overview, failed, load }
}
