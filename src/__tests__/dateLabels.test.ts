import { describe, expect, it } from '@jest/globals';
import { dateLabels } from '../dateLabels';

describe('dateLabels', () => {
  it('starts a group where the month changes', () => {
    const labels = dateLabels([
      new Date(2026, 4, 1),
      new Date(2026, 4, 30).getTime(),
      undefined,
      'not a date',
      new Date(2026, 7, 2),
      new Date(2025, 7, 2),
    ]);
    expect(labels.map(({ index }) => index)).toEqual([0, 4, 5]);
    expect(labels[0]!.title).toContain('2026');
  });

  it('groups by the text of the app', () => {
    const dates = [new Date(2026, 0, 1), new Date(2026, 5, 1)];
    expect(dateLabels(dates, (date) => `${date.getFullYear()}`)).toEqual([
      { index: 0, title: '2026' },
    ]);
  });
});
