import { useEffect, useRef, useState, type ComponentRef } from 'react';
import { Animated, Pressable, StyleSheet, Text, View } from 'react-native';
import QuickView, { type SourceRect } from 'react-native-quickview';
import { measure } from './measure';
import { useTheme } from './theme';

const WIDTH = 220;
const HEIGHT = 150;

type Props = {
  uri: string;
  name: string;
  /** From 0 to 1. Leave out when nothing is being uploaded. */
  uploaded?: number;
  onPress: (sourceRect: SourceRect) => void;
};

/** Shimmers until the thumbnail is ready, then fades it in. */
export function Attachment({ uri, name, uploaded, onPress }: Props) {
  const theme = useTheme();
  const box = useRef<ComponentRef<typeof View>>(null);
  const [thumbnail, setThumbnail] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  const [ratio, setRatio] = useState(1);
  const shimmer = useRef(new Animated.Value(0.4)).current;
  const fade = useRef(new Animated.Value(0)).current;
  const loading = !thumbnail && !failed;

  useEffect(() => {
    let active = true;
    QuickView.getThumbnail({ uri, width: WIDTH, height: HEIGHT * 2 }).then(
      (result) => active && setThumbnail(result),
      () => active && setFailed(true)
    );
    return () => {
      active = false;
    };
  }, [uri]);

  useEffect(() => {
    if (!loading) {
      return;
    }
    const step = (toValue: number) =>
      Animated.timing(shimmer, {
        toValue,
        duration: 650,
        useNativeDriver: true,
      });
    const loop = Animated.loop(Animated.sequence([step(1), step(0.4)]));
    loop.start();
    return () => loop.stop();
  }, [loading, shimmer]);

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`Open ${name}`}
      onPress={async () => onPress(await measure(box, 14))}
    >
      <View
        ref={box}
        style={[
          styles.box,
          { backgroundColor: theme.line, borderColor: theme.line },
        ]}
      >
        {loading && (
          <Animated.View
            style={[
              StyleSheet.absoluteFill,
              { backgroundColor: theme.background, opacity: shimmer },
            ]}
          />
        )}
        {thumbnail && (
          <Animated.Image
            source={{ uri: thumbnail }}
            resizeMode="cover"
            onLoad={({ nativeEvent }) => {
              const { width, height } = nativeEvent.source;
              setRatio(width / height);
              Animated.timing(fade, {
                toValue: 1,
                duration: 220,
                useNativeDriver: true,
              }).start();
            }}
            style={[styles.image, { opacity: fade, aspectRatio: ratio }]}
          />
        )}
        {failed && (
          <View style={styles.fallback}>
            <Text style={[styles.extension, { color: theme.accent }]}>
              {name.split('.').pop()?.toUpperCase()}
            </Text>
          </View>
        )}
        {uploaded !== undefined && uploaded < 1 && (
          <View style={styles.upload}>
            <View style={styles.track}>
              <View style={[styles.fill, { width: `${uploaded * 100}%` }]} />
            </View>
          </View>
        )}
      </View>
      <Text numberOfLines={1} style={[styles.name, { color: theme.muted }]}>
        {name}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  box: {
    width: WIDTH,
    height: HEIGHT,
    borderRadius: 14,
    borderWidth: 1,
    overflow: 'hidden',
  },
  // Fills the box from the top, so documents show their title.
  image: { width: '100%', minHeight: '100%' },
  fallback: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  extension: { fontSize: 24, fontWeight: '800' },
  upload: {
    ...StyleSheet.absoluteFill,
    justifyContent: 'flex-end',
    padding: 12,
    backgroundColor: 'rgba(0, 0, 0, 0.35)',
  },
  track: {
    height: 4,
    borderRadius: 2,
    overflow: 'hidden',
    backgroundColor: 'rgba(255, 255, 255, 0.4)',
  },
  fill: { height: '100%', backgroundColor: '#FFFFFF' },
  name: { width: WIDTH, marginTop: 6, fontSize: 13 },
});
