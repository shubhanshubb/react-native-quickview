import { AppState, Platform } from 'react-native';
import Native from './NativeQuickview';
import { toQuickViewError } from './errors';
import {
  actionOf,
  menuEntries,
  runAction,
  type MenuAction,
  type MenuOptions,
} from './menu';
import { showError } from './toast';

export type ViewerMenuOptions = MenuOptions & {
  /**
   * Where the options are while a file is open. Default: 'menu'.
   * - 'menu': behind a button with three dots.
   * - 'footer': as buttons at the bottom, as in Apple's Photos.
   */
  menuPlacement?: 'menu' | 'footer';
};

const SAVE_LABELS = { media: 'Save to Gallery', other: 'Save to Files' };

/** What the native viewers show. They pick `media` for photos and videos. */
export function viewerMenu({
  menuPlacement,
  // The viewers have their own buttons for the rest.
  menuActions = Platform.OS === 'ios' ? ['save', 'copy'] : [],
  menuItems,
  menuLabels,
}: ViewerMenuOptions) {
  const entries = (save: string) =>
    menuEntries({
      menuActions,
      menuItems,
      menuLabels: { save, ...menuLabels },
    }).map((entry) => ({
      ...entry,
      closes:
        menuItems?.some((item) => item.closesViewer && item.id === entry.id) ??
        false,
    }));
  return {
    footer: menuPlacement === 'footer',
    media: entries(SAVE_LABELS.media),
    other: entries(SAVE_LABELS.other),
  };
}

/**
 * On Android, the viewer is a screen of its own, and React Native loses alerts
 * that are shown before the app's screen is back.
 */
function whenAppIsBack(work: () => void) {
  if (Platform.OS !== 'android' || AppState.currentState === 'active') {
    work();
    return;
  }
  const subscription = AppState.addEventListener('change', (state) => {
    if (state === 'active') {
      subscription.remove();
      work();
    }
  });
}

/** Runs what the user chooses, until the viewer closes. */
export function followViewerMenu(
  viewerId: string,
  {
    menuItems,
    showErrors = true,
  }: ViewerMenuOptions & { showErrors?: boolean },
  onItem: (id: string, index: number) => void,
  onAction: (action: MenuAction, index: number) => void
) {
  let afterClose: (() => void) | undefined;
  const subscription = Native.onViewerMenuSelect(
    async ({ id, index, item, uri }) => {
      if (id !== viewerId) {
        return;
      }
      const action = actionOf(item);
      if (!action) {
        const select = () => onItem(item, index);
        if (menuItems?.some((own) => own.closesViewer && own.id === item)) {
          afterClose = select;
        } else {
          select();
        }
        return;
      }
      try {
        if (await runAction(action, { uri })) {
          if (action !== 'share') {
            Native.showToast(action === 'save' ? 'Saved' : 'Copied');
          }
          onAction(action, index);
        }
      } catch (error) {
        if (showErrors) {
          showError(toQuickViewError(error));
        }
      }
    }
  );
  return {
    remove: () => subscription.remove(),
    /** Call it once the viewer is gone. */
    closed: () => {
      if (afterClose) {
        whenAppIsBack(afterClose);
      }
    },
  };
}
