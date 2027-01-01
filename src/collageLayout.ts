export const MAX_TILES = 5;

export type CollageLayout = {
  /** How the groups are placed. The tiles in a group go the other way. */
  direction: 'row' | 'column';
  /** The positions in `files`. */
  groups: number[][];
  /** Files that have no tile of their own. */
  hidden: number;
};

const LAYOUTS: Pick<CollageLayout, 'direction' | 'groups'>[] = [
  { direction: 'row', groups: [] },
  { direction: 'row', groups: [[0]] },
  { direction: 'row', groups: [[0], [1]] },
  { direction: 'row', groups: [[0], [1, 2]] },
  {
    direction: 'column',
    groups: [
      [0, 1],
      [2, 3],
    ],
  },
  {
    direction: 'column',
    groups: [
      [0, 1],
      [2, 3, 4],
    ],
  },
];

export function collageLayout(count: number, maxTiles: number): CollageLayout {
  const limit = Math.min(Math.max(Math.round(maxTiles) || 1, 1), MAX_TILES);
  const shown = Math.min(count, limit);
  return { ...LAYOUTS[shown]!, hidden: count - shown };
}
