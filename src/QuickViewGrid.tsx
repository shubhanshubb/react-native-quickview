import { useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  StyleSheet,
  View,
  type ColorValue,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import {
  download,
  isRemote,
  open as openFile,
  openGallery,
  unzip,
} from './api';
import { toQuickViewError, type QuickViewError } from './errors';
import {
  baseName,
  extensionOf,
  isLink,
  kindOf,
  type FileKind,
} from './fileKind';
import { GridFolder } from './GridFolder';
import { getLinkPreview, hostOf, type LinkPreview } from './linkPreview';
import {
  actionOf,
  menuEntries,
  runAction,
  type MenuAction,
  type MenuOptions,
} from './menu';
import NativeGridView from './QuickviewGridViewNativeComponent';
import { showError } from './toast';
import type { GalleryFile, OpenGalleryOptions, ZipEntry } from './types';
import { topLevel, type ZipFile } from './zipFolder';

export type GridFilter = 'all' | FileKind;

export type GridFile = GalleryFile & {
  /**
   * A small image to show in the grid, local or remote. Without it, photos are
   * downloaded in full, and other remote files show their type.
   */
  thumbnail?: string;
  /**
   * Needed if neither the uri nor fileName ends in an extension. Web addresses
   * without one are shown as links.
   */
  kind?: FileKind;
};

export type QuickViewGridProps = Pick<
  OpenGalleryOptions,
  | 'downloadOptions'
  | 'showThumbnails'
  | 'onIndexChange'
  | 'onClose'
  | 'onDownloadProgress'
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
    /** Loads the title and image of links from their pages. Default: true. */
    linkPreviews?: boolean;
    /** Shows a short message if something fails. Default: true. */
    showErrors?: boolean;
    /** For screen readers, on the button that leaves a ZIP. Default: 'Back'. */
    backLabel?: string;
    /** Called if a file can't be opened. The index is the position in `files`. */
    onError?: (error: QuickViewError, index: number) => void;
    /** Needs a size, such as `flex: 1` or a height. */
    style?: StyleProp<ViewStyle>;
  };

const FILTERS: GridFilter[] = [
  'all',
  'image',
  'video',
  'audio',
  'link',
  'document',
];
const LABELS: Record<GridFilter, string> = {
  all: 'All',
  image: 'Photos',
  video: 'Videos',
  audio: 'Audio',
  link: 'Links',
  document: 'Files',
};

/** The previews of the links that have loaded. */
function useLinkPreviews(uris: string[]) {
  const [previews, setPreviews] = useState<Record<string, LinkPreview>>({});
  const key = uris.join('\n');
  useEffect(() => {
    let mounted = true;
    for (const uri of key ? key.split('\n') : []) {
      getLinkPreview(uri).then((preview) => {
        if (mounted) {
          setPreviews((current) =>
            current[uri] === preview ? current : { ...current, [uri]: preview }
          );
        }
      });
    }
    return () => {
      mounted = false;
    };
  }, [key]);
  return previews;
}

/**
 * A native grid of files. Tapping one opens the gallery at that file. A ZIP
 * opens as a folder, and a link in the in-app browser.
 */
export function QuickViewGrid(props: QuickViewGridProps) {
  const {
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
    linkPreviews = true,
    showErrors = true,
    backLabel = 'Back',
    onError,
    style,
    downloadOptions,
    showThumbnails,
    onIndexChange,
    onClose,
    onDownloadProgress,
  } = props;
  const [folder, setFolder] = useState<{
    title: string;
    index: number;
    entries: ZipEntry[];
  } | null>(null);
  const [unpacking, setUnpacking] = useState(false);
  // What the user chose, until the app sets another filter.
  const [chosen, setChosen] = useState({ prop: filter, value: filter });
  const wanted = chosen.prop === filter ? chosen.value : filter;
  const opening = useRef(false);

  const described = useMemo(
    () =>
      files.map((file, index) => {
        const { entries } = file as ZipFile;
        const link = file.kind
          ? file.kind === 'link'
          : !file.fileName && isLink(file.uri);
        const name =
          file.fileName ?? (link ? hostOf(file.uri) : baseName(file.uri));
        const kind = file.kind ?? (link ? 'link' : kindOf(name));
        const label = entries
          ? 'FOLDER'
          : link
            ? 'LINK'
            : extensionOf(name).toUpperCase();
        return { file, index, name, kind, label, entries };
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
  const previews = useLinkPreviews(
    linkPreviews
      ? described.flatMap(({ file, kind }) =>
          kind === 'link' && !(file.thumbnail && file.title) ? file.uri : []
        )
      : []
  );
  const tiles = useMemo(
    () =>
      visible.map(({ file, name, kind, label, entries }) => ({
        uri: file.uri,
        fileName: file.fileName ?? '',
        image:
          file.thumbnail ??
          (kind === 'link'
            ? (previews[file.uri]?.image ?? '')
            : !entries &&
                label !== 'ZIP' &&
                (kind === 'image' || !isRemote(file.uri))
              ? file.uri
              : ''),
        name: file.title ?? previews[file.uri]?.title ?? name,
        detail: file.subtitle ?? (kind === 'link' ? hostOf(file.uri) : label),
        label,
        video: kind === 'video',
      })),
    [visible, previews]
  );
  const headers = useMemo(
    () =>
      Object.entries(downloadOptions?.headers ?? {}).map(([name, value]) => ({
        name,
        value,
      })),
    [downloadOptions?.headers]
  );

  const fail = (error: unknown, index: number) => {
    const known = toQuickViewError(error);
    if (showErrors) {
      showError(known);
    }
    onError?.(known, index);
  };

  /** Resolves once the files are known. */
  const openZip = async (file: GridFile, title: string, index: number) => {
    setUnpacking(true);
    try {
      const uri = isRemote(file.uri)
        ? await download({
            ...downloadOptions,
            uri: file.uri,
            fileName: file.fileName,
            onProgress: onDownloadProgress,
          })
        : file.uri;
      setFolder({ title, index, entries: await unzip({ uri }) });
    } finally {
      setUnpacking(false);
    }
  };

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
    const { file, index: pressedIndex, name, kind, label, entries } = pressed;
    const title = file.title ?? name;
    if (entries) {
      setFolder({ title, index: pressedIndex, entries });
      return;
    }
    const sourceRect = { ...rect, borderRadius: cornerRadius };
    opening.current = true;
    try {
      if (label === 'ZIP') {
        await openZip(file, title, pressedIndex);
        return;
      }
      if (kind === 'link') {
        // open() also handles a link that turns out to be a file.
        await openFile({
          showErrors: false,
          uri: file.uri,
          downloadOptions,
          onDownloadProgress,
          onClose,
          sourceRect,
        });
        return;
      }
      // Links and folders can't be swiped to.
      const shown = visible.filter(
        (item) => item.kind !== 'link' && !item.entries && item.label !== 'ZIP'
      );
      const original = (index: number) => shown[index]?.index ?? index;
      await openGallery({
        showErrors: false,
        files: shown.map((item) => item.file),
        index: shown.indexOf(pressed),
        showThumbnails,
        sourceRect,
        downloadOptions,
        onDownloadProgress,
        onClose,
        onIndexChange: (index) => onIndexChange?.(original(index)),
        // The gallery itself says that this file can't be shown.
        onError: (error, index) => onError?.(error, original(index)),
      });
    } catch (error) {
      fail(error, pressedIndex);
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
      fail(error, index);
    }
  };

  const inFolder = useMemo(
    () => (folder ? topLevel(folder.entries) : []),
    [folder]
  );

  return (
    <View style={style}>
      <NativeGridView
        style={[styles.fill, folder && styles.hidden]}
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
      {unpacking && (
        <View pointerEvents="none" style={styles.loading}>
          <ActivityIndicator size="large" />
        </View>
      )}
      {folder && (
        <GridFolder
          title={folder.title}
          backLabel={backLabel}
          onBack={() => setFolder(null)}
        >
          {/* Everything in a ZIP has the index of the ZIP in `files`. */}
          <QuickViewGrid
            {...props}
            files={inFolder}
            filter="all"
            style={styles.fill}
            onFilterChange={undefined}
            onEndReached={undefined}
            onIndexChange={undefined}
            onFilePress={
              onFilePress && ((file) => onFilePress(file, folder.index))
            }
            onMenuItemPress={(id, file) =>
              onMenuItemPress?.(id, file, folder.index)
            }
            onMenuActionComplete={(action, file) =>
              onMenuActionComplete?.(action, file, folder.index)
            }
            onError={(error) => onError?.(error, folder.index)}
          />
        </GridFolder>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  // Stays where it was scrolled to.
  hidden: { opacity: 0 },
  loading: {
    ...StyleSheet.absoluteFill,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
