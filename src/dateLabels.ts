export type DateLabel = { index: number; title: string };

const monthOf = (date: Date) =>
  date.toLocaleDateString(undefined, { month: 'short', year: 'numeric' });

/** Where each month, or group of `format`, begins. Skips files without a date. */
export function dateLabels(
  dates: (Date | number | string | undefined)[],
  format?: (date: Date) => string
): DateLabel[] {
  const labels: DateLabel[] = [];
  let previous: string | null = null;
  dates.forEach((value, index) => {
    const date = value === undefined ? null : new Date(value);
    if (!date || Number.isNaN(date.getTime())) {
      return;
    }
    // Formatting every file of a long list would be slow.
    const group = format
      ? format(date)
      : `${date.getFullYear()}-${date.getMonth()}`;
    if (group !== previous) {
      previous = group;
      labels.push({ index, title: format ? group : monthOf(date) });
    }
  });
  return labels;
}
