import { useMemo, type ReactNode } from 'react';
import type { StyleProp, ViewStyle } from 'react-native';
import { toQuickViewError, type QuickViewError } from './errors';
import {
  actionOf,
  menuEntries,
  runAction,
  type MenuAction,
  type MenuFile,
  type MenuOptions,
} from './menu';
import NativeMenuView from './QuickviewMenuViewNativeComponent';
import { showError } from './toast';
import type { OpenGalleryOptions } from './types';

export type QuickViewMenuProps = MenuOptions & {
  file: MenuFile;
  /** One of `menuItems` was chosen. */
  onMenuItemPress?: (id: string) => void;
  /** Share, Save or Copy has finished, and the user didn't cancel it. */
  onMenuActionComplete?: (action: MenuAction) => void;
  /** Shows a short message if something fails. Default: true. */
  showErrors?: boolean;
  onError?: (error: QuickViewError) => void;
  /** For remote files, which are downloaded when an action needs them. */
  downloadOptions?: OpenGalleryOptions['downloadOptions'];
  style?: StyleProp<ViewStyle>;
  children: ReactNode;
};

/** Shows the system's own menu when its content is pressed for longer. */
export function QuickViewMenu({
  file,
  menuActions,
  menuItems,
  menuLabels,
  onMenuItemPress,
  onMenuActionComplete,
  showErrors = true,
  onError,
  downloadOptions,
  style,
  children,
}: QuickViewMenuProps) {
  const menu = useMemo(
    () => menuEntries({ menuActions, menuItems, menuLabels }),
    [menuActions, menuItems, menuLabels]
  );
  const select = async (id: string) => {
    const action = actionOf(id);
    if (!action) {
      onMenuItemPress?.(id);
      return;
    }
    try {
      if (await runAction(action, file, downloadOptions)) {
        onMenuActionComplete?.(action);
      }
    } catch (error) {
      const known = toQuickViewError(error);
      if (showErrors) {
        showError(known);
      }
      onError?.(known);
    }
  };
  return (
    <NativeMenuView
      style={style}
      menu={menu}
      onMenuSelect={({ nativeEvent }) => select(nativeEvent.item)}
    >
      {children}
    </NativeMenuView>
  );
}
