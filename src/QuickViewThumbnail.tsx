import { useEffect, useRef, useState, type ReactNode } from 'react';
import {
  ActivityIndicator,
  Animated,
  Pressable,
  StyleSheet,
  View,
  type HostInstance,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import { canMakeThumbnail, getThumbnail, open } from './api';
import { toQuickViewError, type QuickViewError } from './errors';
import { baseName, kindOf } from './fileKind';
import type { OpenOptions } from './types';

const VIDEO = /\.(mp4|m4v|mov|3gp|webm)$/i;

export type QuickViewThumbnailProps = Omit<OpenOptions, 'sourceRect'> & {
  /** Your image. Without it, photos show themselves, and local files and videos get one. */
  thumbnail?: string;
  /** Defaults to true for videos. */
  playButton?: boolean;
  /** Added to the default look: full width, 16:9, with rounded corners. */
  style?: StyleProp<ViewStyle>;
  /** Added to the circle behind the play icon. */
  playButtonStyle?: StyleProp<ViewStyle>;
  /** Color of the play icon and the spinner. Default: white. */
  playIconColor?: string;
  /** Replaces the play button and the spinner with your own. */
  renderPlayButton?: (state: { opening: boolean }) => ReactNode;
  accessibilityLabel?: string;
  /** Called if the file can't be opened. */
  onError?: (error: QuickViewError) => void;
};

/** Shows a thumbnail, and opens the file in the native viewer when tapped. */
export function QuickViewThumbnail({
  thumbnail,
  playButton,
  style,
  playButtonStyle,
  playIconColor = '#FFFFFF',
  renderPlayButton,
  accessibilityLabel,
  onError,
  ...options
}: QuickViewThumbnailProps) {
  const { uri, fileName, title } = options;
  const box = useRef<HostInstance>(null);
  const [created, setCreated] = useState<{ uri: string; image: string }>();
  const [opening, setOpening] = useState(false);
  const pressed = useRef(new Animated.Value(0)).current;
  const fade = useRef(new Animated.Value(0)).current;

  const springTo = (toValue: number) =>
    Animated.spring(pressed, {
      toValue,
      speed: 40,
      bounciness: 6,
      useNativeDriver: true,
    }).start();

  const path = uri.split(/[?#]/)[0] ?? uri;
  const name = title ?? fileName ?? path.split('/').pop();
  const isVideo = playButton ?? VIDEO.test(fileName ?? path);
  // Ignores an image that was created for an earlier uri.
  const needsImage = !thumbnail && canMakeThumbnail(uri);
  const image =
    thumbnail ??
    (needsImage
      ? created?.uri === uri
        ? created.image
        : undefined
      : kindOf(fileName ?? baseName(uri)) === 'image'
        ? uri
        : undefined);
  useEffect(() => {
    if (!needsImage) {
      return;
    }
    let active = true;
    getThumbnail({ uri, width: 400, height: 400 }).then(
      (result) => active && setCreated({ uri, image: result }),
      // Some files have none. The background still shows.
      () => {}
    );
    return () => {
      active = false;
    };
  }, [needsImage, uri]);

  const onPress = () => {
    if (opening || !box.current) {
      return;
    }
    setOpening(true);
    box.current.measureInWindow(async (x, y, width, height) => {
      const radius = StyleSheet.flatten([styles.box, style])?.borderRadius;
      const borderRadius = typeof radius === 'number' ? radius : 0;
      try {
        await open({
          ...options,
          sourceRect: { x, y, width, height, borderRadius },
        });
      } catch (error) {
        onError?.(toQuickViewError(error));
      } finally {
        setOpening(false);
      }
    });
  };

  // The frame itself stays still, because the viewer zooms out of it.
  const scaleTo = (value: number) => ({
    transform: [
      {
        scale: pressed.interpolate({
          inputRange: [0, 1],
          outputRange: [1, value],
        }),
      },
    ],
  });

  return (
    <Pressable
      ref={box}
      accessibilityRole="button"
      accessibilityLabel={
        accessibilityLabel ?? `${isVideo ? 'Play' : 'Open'} ${name}`
      }
      accessibilityState={{ busy: opening }}
      onPress={onPress}
      onPressIn={() => springTo(1)}
      onPressOut={() => springTo(0)}
      style={[styles.box, style]}
    >
      {image && (
        <Animated.Image
          source={{
            uri: image,
            // Only for the server of the file itself.
            headers:
              image === uri ? options.downloadOptions?.headers : undefined,
          }}
          resizeMode="cover"
          onLoad={() =>
            Animated.timing(fade, {
              toValue: 1,
              duration: 220,
              useNativeDriver: true,
            }).start()
          }
          style={[StyleSheet.absoluteFill, { opacity: fade }, scaleTo(1.04)]}
        />
      )}
      {(isVideo || opening) && (
        <Animated.View style={scaleTo(0.9)}>
          {renderPlayButton?.({ opening }) ?? (
            <View style={[styles.badge, playButtonStyle]}>
              {opening ? (
                <ActivityIndicator color={playIconColor} />
              ) : (
                <View
                  style={[styles.triangle, { borderLeftColor: playIconColor }]}
                />
              )}
            </View>
          )}
        </Animated.View>
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  box: {
    width: '100%',
    aspectRatio: 16 / 9,
    borderRadius: 16,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#26313B',
  },
  badge: {
    width: 60,
    height: 60,
    borderRadius: 30,
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.35)',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(16, 22, 28, 0.55)',
  },
  // A right-pointing triangle, moved to look centered in the circle.
  triangle: {
    marginLeft: 5,
    borderTopWidth: 11,
    borderBottomWidth: 11,
    borderLeftWidth: 18,
    borderTopColor: 'transparent',
    borderBottomColor: 'transparent',
  },
});
