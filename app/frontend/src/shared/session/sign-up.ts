import { useResource } from '../api/useResource';

export function useSignUp() {
  return useResource<{ mode: 'open' | 'invite' | 'closed' }>('/auth/sign-up');
}
