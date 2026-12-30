const CODES = [
  'E_BUSY',
  'E_CANCELLED',
  'E_FILE_NOT_FOUND',
  'E_HTTP',
  'E_INVALID_URI',
  'E_IO',
  'E_NETWORK',
  'E_NO_VIEW_CONTROLLER',
  'E_PASSWORD',
  'E_PERMISSION',
  'E_TOO_LARGE',
  'E_UNSUPPORTED',
] as const;

export type QuickViewErrorCode = (typeof CODES)[number] | 'E_UNKNOWN';

export class QuickViewError extends Error {
  readonly code: QuickViewErrorCode;

  constructor(code: QuickViewErrorCode, message: string) {
    super(message);
    this.name = 'QuickViewError';
    this.code = code;
  }
}

export function toQuickViewError(error: unknown): QuickViewError {
  if (error instanceof QuickViewError) {
    return error;
  }
  const { code, message } = (error ?? {}) as {
    code?: unknown;
    message?: unknown;
  };
  return new QuickViewError(
    CODES.find((known) => known === code) ?? 'E_UNKNOWN',
    typeof message === 'string' ? message : String(error)
  );
}
