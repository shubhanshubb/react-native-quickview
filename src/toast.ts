import Native from './NativeQuickview';
import type { QuickViewError, QuickViewErrorCode } from './errors';

const MESSAGES: Partial<Record<QuickViewErrorCode, string>> = {
  E_FILE_NOT_FOUND: "This file isn't there anymore.",
  E_HTTP: 'This file could not be downloaded.',
  E_NETWORK: 'Check your internet connection and try again.',
  E_PASSWORD: 'This file is protected with a password.',
  E_UNSUPPORTED: "This type of file can't be opened here.",
  E_TOO_LARGE: 'This file is too large.',
};

/** Tells the user what went wrong, in a short message on the screen. */
export function showError(
  { code, message }: QuickViewError,
  messages?: Partial<Record<QuickViewErrorCode, string>>
) {
  // The user did this, so they know.
  if (code !== 'E_CANCELLED' && code !== 'E_BUSY') {
    Native.showToast(messages?.[code] ?? MESSAGES[code] ?? message);
  }
}
