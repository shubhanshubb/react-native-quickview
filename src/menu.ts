import { QuickViewError } from './errors';
import { copy, download, isRemote, save, share } from './api';
import type { DownloadOptions } from './types';

/** What QuickView can do with a file by itself. */
export type MenuAction = 'share' | 'save' | 'copy';

/** An option of your own. */
export type MenuItem = {
  /** Passed to onMenuItemPress. */
  id: string;
  title: string;
  /**
   * The name of an SF Symbol, such as 'trash'. On Android it is only used in
   * the footer of the viewer, where the common ones have an icon and the others
   * show their title.
   */
  icon?: string;
  /** Shown in red, for something like Delete. */
  destructive?: boolean;
  /**
   * In the viewer: closes it first, for something that opens a screen of your
   * app, such as Comment.
   */
  closesViewer?: boolean;
};

export type MenuFile = {
  uri: string;
  fileName?: string;
};

export type MenuOptions = {
  /** Default: share, save and copy. Use an empty array for none of them. */
  menuActions?: MenuAction[];
  /** Your own options, below the ones of QuickView. */
  menuItems?: MenuItem[];
  /** Translations of Share, Save and Copy. */
  menuLabels?: Partial<Record<MenuAction, string>>;
};

export const ALL_ACTIONS: MenuAction[] = ['share', 'save', 'copy'];

const ACTIONS: Record<MenuAction, { title: string; icon: string }> = {
  share: { title: 'Share', icon: 'square.and.arrow.up' },
  save: { title: 'Save', icon: 'square.and.arrow.down' },
  copy: { title: 'Copy', icon: 'doc.on.doc' },
};

// Keeps our ids apart from the ones of the app.
const PREFIX = 'quickview:';

export function menuEntries({
  menuActions = ALL_ACTIONS,
  menuItems = [],
  menuLabels,
}: MenuOptions) {
  return [
    ...menuActions.map((action) => ({
      id: PREFIX + action,
      title: menuLabels?.[action] ?? ACTIONS[action].title,
      icon: ACTIONS[action].icon,
      destructive: false,
      group: 0,
    })),
    ...menuItems.map(({ id, title, icon = '', destructive = false }) => ({
      id,
      title,
      icon,
      destructive,
      group: 1,
    })),
  ];
}

/** Null if it is an option of the app. */
export const actionOf = (id: string): MenuAction | null =>
  ALL_ACTIONS.find((action) => PREFIX + action === id) ?? null;

/** Downloads the file first if needed. False if the user changed their mind. */
export async function runAction(
  action: MenuAction,
  { uri, fileName }: MenuFile,
  downloadOptions?: Omit<DownloadOptions, 'uri' | 'fileName' | 'onProgress'>
): Promise<boolean> {
  if (!/^(file|content|https?):|^\//i.test(uri)) {
    throw new QuickViewError('E_UNSUPPORTED', 'This works for files only.');
  }
  const local = isRemote(uri)
    ? await download({ ...downloadOptions, uri, fileName })
    : uri;
  switch (action) {
    case 'share':
      return share({ uri: local });
    case 'save':
      return save({ uri: local });
    case 'copy':
      await copy({ uri: local });
      return true;
  }
}
