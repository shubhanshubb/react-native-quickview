export function formatBytes(bytes: number) {
  if (bytes < 1000) {
    return { value: String(Math.round(bytes)), unit: 'bytes' };
  }
  return bytes < 1_000_000
    ? { value: String(Math.round(bytes / 1000)), unit: 'KB' }
    : { value: (bytes / 1_000_000).toFixed(1), unit: 'MB' };
}
