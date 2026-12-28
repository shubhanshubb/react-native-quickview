import { QuickViewError } from 'react-native-quickview';
import type { Result } from './ui';

export function describeError(error: unknown): Result {
  if (error instanceof QuickViewError) {
    const text =
      error.code === 'E_NETWORK'
        ? 'E_NETWORK: Is the sample server running? Start it with "yarn example samples".'
        : `${error.code}: ${error.message}`;
    return { ok: false, text };
  }
  return { ok: false, text: String(error) };
}
