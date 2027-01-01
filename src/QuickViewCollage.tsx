import { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  StyleSheet,
  Text,
  View,
  type ColorValue,
  type HostInstance,
  type StyleProp,
  type TextStyle,
  type ViewStyle,
} from 'react-native';
import { canMakeThumbnail, getThumbnail, openMany } from './api';
import { collageLayout } from './collageLayout';
import { toQuickViewError, type QuickViewError } from './errors';
import { baseName, extensionOf, kindOf } from './fileKind';
import type { MenuAction, MenuOptions } from './menu';
import { QuickViewMenu } from './QuickViewMenu';
import { showError } from './toast';
import type { GalleryFile, OpenGalleryOptions, SourceRect } from './types';

export type QuickViewCollageProps = Pick<
  OpenGalleryOptions,
  | 'downloadOptions'
  | 'showThumbnails'
  | 'menuPlacement'
  | 'onIndexChange'
  | 'onEndReached'
  | 'onClose'
  | 'onDownloadProgress'
> &
  MenuOptions & {
    files: GalleryFile[];
    /** From 1 to 5. The last tile shows how many more there are. Default: 4. */
    maxTiles?: number;
    /** Between the tiles. Default: 2. */
    spacing?: number;
    /** Behind images that are still loading, and files that have none. */
    tileColor?: ColorValue;
    /** Added to the default look: full width, 4:3, with rounded corners. */
    style?: StyleProp<ViewStyle>;
    /** Added to each tile, such as a border or rounded corners. */
    tileStyle?: StyleProp<ViewStyle>;
    /** Added to the number on the last tile. */
    moreTextStyle?: StyleProp<TextStyle>;
    /** Replaces opening the gallery. */
    onFilePress?: (file: GalleryFile, index: number) => void;
    /** One of `menuItems` was chosen in the menu of a long press. */
    onMenuItemPress?: (id: string, file: GalleryFile, index: number) => void;
    /** Share, Save or Copy has finished, and the user didn't cancel it. */
    onMenuActionComplete?: (
      action: MenuAction,
      file: GalleryFile,
      index: number
    ) => void;
    /** Shows a short message if something fails. Default: true. */
    showErrors?: boolean;
    /** Called if a file can't be opened. */
    onError?: (error: QuickViewError, index: number) => void;
  };

/** A few photos and videos in one box. Tapping one opens the gallery there. */
export function QuickViewCollage({
  files,
  maxTiles = 4,
  spacing = 2,
  tileColor = '#26313B',
  style,
  tileStyle,
  moreTextStyle,
  onFilePress,
  menuActions,
  menuItems,
  menuLabels,
  onMenuItemPress,
  onMenuActionComplete,
  showErrors = true,
  onError,
  ...gallery
}: QuickViewCollageProps) {
  const [opening, setOpening] = useState<number>();
  // The state changes too late for two quick taps.
  const busy = useRef(false);
  const { direction, groups, hidden } = collageLayout(files.length, maxTiles);
  const last = files.length - hidden - 1;

  const open = async (index: number, rect: SourceRect) => {
    if (busy.current) {
      return;
    }
    busy.current = true;
    setOpening(index);
    // Only a single tile has all of the corners of the box.
    const radius =
      StyleSheet.flatten(tileStyle)?.borderRadius ??
      (last === 0 && StyleSheet.flatten([styles.box, style])?.borderRadius);
    try {
      await openMany({
        ...gallery,
        files,
        index,
        menuActions,
        menuItems,
        menuLabels,
        onMenuItemPress,
        onMenuActionComplete,
        onError,
        sourceRect: {
          ...rect,
          borderRadius: typeof radius === 'number' ? radius : 0,
        },
      });
    } catch (error) {
      const known = toQuickViewError(error);
      if (showErrors) {
        showError(known);
      }
      onError?.(known, index);
    } finally {
      busy.current = false;
      setOpening(undefined);
    }
  };

  if (files.length === 0) {
    return null;
  }
  return (
    <View
      style={[styles.box, { flexDirection: direction, gap: spacing }, style]}
    >
      {groups.map((group) => (
        <View
          key={group[0]}
          style={[
            styles.group,
            direction === 'row' ? styles.stacked : styles.sideBySide,
            { gap: spacing },
          ]}
        >
          {group.map((index) => (
            <QuickViewMenu
              key={index}
              file={files[index]!}
              menuActions={menuActions}
              menuItems={menuItems}
              menuLabels={menuLabels}
              onMenuItemPress={(id) =>
                onMenuItemPress?.(id, files[index]!, index)
              }
              onMenuActionComplete={(action) =>
                onMenuActionComplete?.(action, files[index]!, index)
              }
              showErrors={showErrors}
              onError={(error) => onError?.(error, index)}
              downloadOptions={gallery.downloadOptions}
              style={styles.group}
            >
              <Tile
                file={files[index]!}
                position={`${index + 1} / ${files.length}`}
                more={index === last ? hidden : 0}
                opening={opening === index}
                color={tileColor}
                headers={gallery.downloadOptions?.headers}
                style={tileStyle}
                moreTextStyle={moreTextStyle}
                onPress={(rect) =>
                  onFilePress
                    ? onFilePress(files[index]!, index)
                    : open(index, rect)
                }
              />
            </QuickViewMenu>
          ))}
        </View>
      ))}
    </View>
  );
}

function Tile({
  file,
  position,
  more,
  opening,
  color,
  headers,
  style,
  moreTextStyle,
  onPress,
}: {
  file: GalleryFile;
  position: string;
  more: number;
  opening: boolean;
  color: ColorValue;
  headers?: Record<string, string>;
  style?: StyleProp<ViewStyle>;
  moreTextStyle?: StyleProp<TextStyle>;
  onPress: (rect: SourceRect) => void;
}) {
  const { uri, thumbnail } = file;
  const box = useRef<HostInstance>(null);
  const [created, setCreated] = useState<{ uri: string; image: string }>();
  const [failed, setFailed] = useState<string>();
  const name = file.fileName ?? baseName(uri);
  const kind = kindOf(name);

  // React Native can't show some photos itself, such as HEIC on old Androids.
  const needsImage = !thumbnail && canMakeThumbnail(uri);
  useEffect(() => {
    if (!needsImage) {
      return;
    }
    let active = true;
    getThumbnail({ uri, width: 400, height: 400 }).then(
      (image) => active && setCreated({ uri, image }),
      // Some files have none. Their type still shows.
      () => {}
    );
    return () => {
      active = false;
    };
  }, [needsImage, uri]);

  const image =
    thumbnail ??
    // Ignores an image that was created for an earlier uri.
    (needsImage
      ? created?.uri === uri
        ? created.image
        : undefined
      : kind === 'image'
        ? uri
        : undefined);
  const hasImage = image !== undefined && failed !== image;

  return (
    <Pressable
      ref={box}
      accessibilityRole="button"
      accessibilityLabel={`${file.title ?? name}, ${position}`}
      accessibilityState={{ busy: opening }}
      onPress={() =>
        box.current?.measureInWindow((x, y, width, height) =>
          onPress({ x, y, width, height })
        )
      }
      style={({ pressed }) => [
        styles.tile,
        { backgroundColor: color },
        style,
        pressed && styles.pressed,
      ]}
    >
      {hasImage ? (
        <Image
          // The headers are only for the server of the file itself.
          source={{ uri: image, headers: image === uri ? headers : undefined }}
          resizeMode="cover"
          onError={() => setFailed(image)}
          style={StyleSheet.absoluteFill}
        />
      ) : (
        kind !== 'video' &&
        more === 0 &&
        !opening && (
          <Text style={styles.type}>{extensionOf(name).toUpperCase()}</Text>
        )
      )}
      {more > 0 && (
        <View style={[StyleSheet.absoluteFill, styles.shade]}>
          {!opening && (
            <Text style={[styles.more, moreTextStyle]}>+{more}</Text>
          )}
        </View>
      )}
      {opening ? (
        <ActivityIndicator color="#FFFFFF" />
      ) : (
        kind === 'video' &&
        more === 0 && (
          <View style={styles.badge}>
            <View style={styles.triangle} />
          </View>
        )
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  box: {
    width: '100%',
    aspectRatio: 4 / 3,
    borderRadius: 16,
    overflow: 'hidden',
  },
  group: { flex: 1 },
  stacked: { flexDirection: 'column' },
  sideBySide: { flexDirection: 'row' },
  tile: {
    flex: 1,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
  },
  pressed: { opacity: 0.8 },
  shade: {
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(0, 0, 0, 0.5)',
  },
  more: { color: '#FFFFFF', fontSize: 26, fontWeight: '600' },
  type: { color: '#FFFFFF', fontSize: 15, fontWeight: '600' },
  badge: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(16, 22, 28, 0.55)',
  },
  // A right-pointing triangle, moved to look centered in the circle.
  triangle: {
    marginLeft: 4,
    borderTopWidth: 8,
    borderBottomWidth: 8,
    borderLeftWidth: 13,
    borderTopColor: 'transparent',
    borderBottomColor: 'transparent',
    borderLeftColor: '#FFFFFF',
  },
});
