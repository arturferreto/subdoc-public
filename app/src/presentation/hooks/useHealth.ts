import { useQuery } from '@tanstack/react-query';

import { fetchHealth } from '@/data/api/health';
import { appConfig } from '@/services/config';

export const healthQueryKey = ['health'] as const;

export function useHealth(apiUrl: string | null = appConfig.apiUrl) {
  return useQuery({
    queryKey: [...healthQueryKey, apiUrl],
    queryFn: () => fetchHealth({ apiUrl }),
    retry: false,
    gcTime: 0,
    staleTime: 0,
  });
}
