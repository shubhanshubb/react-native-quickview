import { useMemo, useRef, useState } from 'react';
import type { ColorValue, StyleProp, ViewStyle } from 'react-native';
import { isRemote, openGallery } from './api';
import { toQuickViewError, type QuickViewError } from './errors';
import { baseName, extensionOf, kindOf, type FileKind } from './fileKind';
import {
  actionOf,
  menuEntries,
  runAction,
  type MenuAction,
  type MenuOptions,
} from './menu';
import NativeGridView from './QuickviewGridViewNativeComponent';
import type { GalleryFile, OpenGalleryOptions } from './types';

export type GridFilter = 'all' | FileKind;

export type GridFile = GalleryFile & {
  /**
   * A small image to show in the grid, local or remote. Without it, photos are
   * downloaded in full, and other remote files show their type.
   */
  thumbnail?: string;
  /** Needed if neither the uri nor fileName ends in an extension. */
  kind?: FileKind;
};

export type QuickViewGridProps = Pick<
  OpenGalleryOptions,
  'downloadOptions' | 'onIndexChange' | 'onClose' | 'onDownloadProgress'
> &
  MenuOptions & {
    files: GridFile[];
    /**
     * - 'grid': equal squares. Pinching changes the number of columns.
     * - 'mosaic': small squares mixed with tall and big tiles, 3 columns wide.
     * - 'list': rows with a small image, the title and the subtitle.
     */
    layout?: 'grid' | 'mosaic' | 'list';
    /** From 1 to 8. Default: 3. */
    columns?: number;
    /** Space between the tiles. Default: 2. */
    spacing?: number;
    cornerRadius?: number;
    /** Behind images that are still loading, and files that have none. */
    tileColor?: ColorValue;
    /** Shows only one type of file. Default: 'all'. */
    filter?: GridFilter;
    /** Lets the user choose, among the types that `files` contains. */
    showFilterBar?: boolean;
    /** Translations for the filter bar. */
    filterLabels?: Partial<Record<GridFilter, string>>;
    onFilterChange?: (filter: GridFilter) => void;
    /** Called near the end of the grid, to load more files. */
    onEndReached?: () => void;
    /** Replaces opening the gallery. The index is the position in `files`. */
    onFilePress?: (file: GridFile, index: number) => void;
    /** One of `menuItems` was chosen in the menu of a long press. */
    onMenuItemPress?: (id: string, file: GridFile, index: number) => void;
    /** Share, Save or Copy has finished, and the user didn't cancel it. */
    onMenuActionComplete?: (
      action: MenuAction,
      file: GridFile,
      index: number
    ) => void;
    /** Called if a file can't be opened. The index is the position in `files`. */
    onError?: (error: QuickViewError, index: number) => void;
    /** Needs a size, such as `flex: 1` or a height. */
    style?: StyleProp<ViewStyle>;
  };

const FILTERS: GridFilter[] = ['all', 'image', 'video', 'audio', 'document'];
const LABELS: Record<GridFilter, string> = {
  all: 'All',
  image: 'Photos',
  video: 'Videos',
  audio: 'Audio',
  document: 'Files',
};

/** A native grid of files. Tapping one opens the gallery at that file. */
export function QuickViewGrid({
  files,
  layout = 'grid',
  columns = 3,
  spacing = 2,
  cornerRadius = 0,
  tileColor,
  filter = 'all',
  showFilterBar = false,
  filterLabels,
  onFilterChange,
  onEndReached,
  onFilePress,
  menuActions,
  menuItems,
  menuLabels,
  onMenuItemPress,
  onMenuActionComplete,
  onError,
  style,
  downloadOptions,
  onIndexChange,
  onClose,
  onDownloadProgress,
}: QuickViewGridProps) {
  // What the user chose, until the app sets another filter.
  const [chosen, setChosen] = useState({ prop: filter, value: filter });
  const wanted = chosen.prop === filter ? chosen.value : filter;
  const opening = useRef(false);

  const described = useMemo(
    () =>
      files.map((file, index) => {
        const name = file.fileName ?? baseName(file.uri);
        return { file, index, name, kind: file.kind ?? kindOf(name) };
      }),
    [files]
  );
  const filters = FILTERS.filter(
    (item) => item === 'all' || described.some(({ kind }) => kind === item)
  );
  // The last file of a type may be gone.
  const active = showFilterBar && !filters.includes(wanted) ? 'all' : wanted;

  const visible = useMemo(
    () => described.filter(({ kind }) => active === 'all' || kind === active),
    [described, active]
  );
  const tiles = useMemo(
    () =>
      visible.map(({ file, name, kind }) => ({
        uri: file.uri,
        fileName: file.fileName ?? '',
        image:
          file.thumbnail ??
          (kind === 'image' || !isRemote(file.uri) ? file.uri : ''),
        name: file.title ?? name,
        detail: file.subtitle ?? extensionOf(name).toUpperCase(),
        label: extensionOf(name).toUpperCase(),
        video: kind === 'video',
      })),
    [visible]
  );
  const headers = useMemo(
    () =>
      Object.entries(downloadOptions?.headers ?? {}).map(([name, value]) => ({
        name,
        value,
      })),
    [downloadOptions?.headers]
  );

  const open = async (
    position: number,
    rect: { x: number; y: number; width: number; height: number }
  ) => {
    const pressed = visible[position];
    if (!pressed || opening.current) {
      return;
    }
    if (onFilePress) {
      onFilePress(pressed.file, pressed.index);
      return;
    }
    const original = (index: number) => visible[index]?.index ?? index;
    opening.current = true;
    try {
      await openGallery({
        files: visible.map(({ file }) => file),
        index: position,
        sourceRect: { ...rect, borderRadius: cornerRadius },
        downloadOptions,
        onDownloadProgress,
        onClose,
        onIndexChange: (index) => onIndexChange?.(original(index)),
        onError: (error, index) => onError?.(error, original(index)),
      });
    } catch (error) {
      onError?.(toQuickViewError(error), pressed.index);
    } finally {
      opening.current = false;
    }
  };

  const menu = useMemo(
    () => menuEntries({ menuActions, menuItems, menuLabels }),
    [menuActions, menuItems, menuLabels]
  );
  const selectInMenu = async (position: number, id: string) => {
    const pressed = visible[position];
    if (!pressed) {
      return;
    }
    const { file, index } = pressed;
    const action = actionOf(id);
    if (!action) {
      onMenuItemPress?.(id, file, index);
      return;
    }
    try {
      if (await runAction(action, file, downloadOptions)) {
        onMenuActionComplete?.(action, file, index);
      }
    } catch (error) {
      onError?.(toQuickViewError(error), index);
    }
  };

  return (
    <NativeGridView
      style={style}
      files={tiles}
      headers={headers}
      arrangement={layout}
      columns={Math.min(Math.max(Math.round(columns), 1), 8)}
      spacing={spacing}
      cornerRadius={cornerRadius}
      tileColor={tileColor}
      filters={
        showFilterBar
          ? filters.map((item) => filterLabels?.[item] ?? LABELS[item])
          : []
      }
      selectedFilter={Math.max(filters.indexOf(active), 0)}
      onTilePress={({ nativeEvent: { index, x, y, width, height } }) =>
        open(index, { x, y, width, height })
      }
      menu={menu}
      onMenuSelect={({ nativeEvent: { index, item } }) =>
        selectInMenu(index, item)
      }
      onFilterSelect={({ nativeEvent }) => {
        const next = filters[nativeEvent.index];
        if (next && next !== active) {
          setChosen({ prop: filter, value: next });
          onFilterChange?.(next);
        }
      }}
      onGridEnd={() => onEndReached?.()}
    />
  );
}
