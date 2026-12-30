import { describe, expect, it } from '@jest/globals';
import { collageLayout } from '../collageLayout';

describe('collageLayout', () => {
  it('has one tile for each file, in order', () => {
    for (let count = 0; count <= 5; count++) {
      const { groups, hidden } = collageLayout(count, 5);
      expect(groups.flat()).toEqual(Array.from({ length: count }, (_, i) => i));
      expect(hidden).toBe(0);
    }
  });

  it('counts the files that have no tile', () => {
    const { groups, hidden } = collageLayout(12, 4);
    expect(groups.flat()).toHaveLength(4);
    expect(hidden).toBe(8);
  });

  it('keeps the number of tiles between 1 and 5', () => {
    expect(collageLayout(9, 0).groups).toEqual([[0]]);
    expect(collageLayout(9, 20).groups.flat()).toHaveLength(5);
    expect(collageLayout(9, NaN).hidden).toBe(8);
  });
});
