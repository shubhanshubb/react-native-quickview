import { useMemo, type ReactNode } from 'react';
import type { StyleProp, ViewStyle } from 'react-native';
import { toQuickViewError, type QuickViewError } from './errors';
import {
  ALL_ACTIONS,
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
  /** Without it, the menu has only your own `menuItems`. */
  file?: MenuFile;
  /** What opens the menu. Use 'press' for a button. Default: 'longPress'. */
  openOn?: 'press' | 'longPress';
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

/** Shows the system's own menu when its content is pressed, for longer or not. */
export function QuickViewMenu({
  file,
  openOn = 'longPress',
  menuActions = file ? ALL_ACTIONS : [],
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
    if (!action || !file) {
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
      opensOnPress={openOn === 'press'}
      accessible={openOn === 'press' || undefined}
      accessibilityRole={openOn === 'press' ? 'button' : undefined}
      onMenuSelect={({ nativeEvent }) => select(nativeEvent.item)}
    >
      {children}
    </NativeMenuView>
  );
}
