import { useEffect, useState } from 'react';
import {
  Image,
  Pressable,
  StyleSheet,
  Text,
  useColorScheme,
  View,
  type StyleProp,
  type TextStyle,
  type ViewStyle,
} from 'react-native';
import { open } from './api';
import { toQuickViewError, type QuickViewError } from './errors';
import {
  findLink,
  getLinkPreview,
  hostOf,
  type LinkPreview,
} from './linkPreview';

export type QuickViewLinkProps = {
  /** The address of a web page. */
  uri?: string;
  /**
   * Instead of `uri`: a message that may have a link in it. The first one is
   * shown, and nothing if there is none.
   */
  text?: string;
  /** Replaces the title of the page. */
  title?: string;
  /** Replaces opening the in-app browser. */
  onPress?: () => void;
  /** Shows a short message if the link can't be opened. Default: true. */
  showErrors?: boolean;
  onError?: (error: QuickViewError) => void;
  /** Added to the default look: a rounded card, as wide as its parent. */
  style?: StyleProp<ViewStyle>;
  titleStyle?: StyleProp<TextStyle>;
  hostStyle?: StyleProp<TextStyle>;
};

/**
 * A card with the image and title of a web page. It visits the page to get
 * them, and shows only the address if it has none.
 */
export function QuickViewLink({ uri, text, ...props }: QuickViewLinkProps) {
  const link = uri ?? (text ? findLink(text) : null);
  return link ? <LinkCard {...props} uri={link} /> : null;
}

function LinkCard({
  uri,
  title,
  onPress,
  showErrors,
  onError,
  style,
  titleStyle,
  hostStyle,
}: Omit<QuickViewLinkProps, 'uri' | 'text'> & { uri: string }) {
  const dark = useColorScheme() === 'dark';
  const [loaded, setLoaded] = useState<{ uri: string } & LinkPreview>();
  // Ignores what was loaded for an earlier uri.
  const preview = loaded?.uri === uri ? loaded : undefined;
  const host = hostOf(uri);

  useEffect(() => {
    let active = true;
    getLinkPreview(uri).then(
      (result) => active && setLoaded({ ...result, uri })
    );
    return () => {
      active = false;
    };
  }, [uri]);

  const openLink = async () => {
    try {
      await open({ uri, showErrors });
    } catch (error) {
      onError?.(toQuickViewError(error));
    }
  };

  const name = title ?? preview?.title ?? uri;
  return (
    <Pressable
      accessibilityRole="link"
      accessibilityLabel={`${name}, ${host}`}
      onPress={onPress ?? openLink}
      style={({ pressed }) => [
        styles.card,
        dark ? styles.darkCard : styles.lightCard,
        style,
        pressed && styles.pressed,
      ]}
    >
      {preview?.image && (
        <Image
          source={{ uri: preview.image }}
          resizeMode="cover"
          style={styles.image}
        />
      )}
      <View style={styles.texts}>
        <Text
          numberOfLines={2}
          style={[styles.title, dark && styles.darkTitle, titleStyle]}
        >
          {name}
        </Text>
        <Text
          numberOfLines={1}
          style={[styles.host, dark && styles.darkHost, hostStyle]}
        >
          {host}
        </Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: { width: '100%', borderRadius: 14, overflow: 'hidden' },
  lightCard: { backgroundColor: '#E9EEF2' },
  darkCard: { backgroundColor: '#2A353F' },
  pressed: { opacity: 0.7 },
  // The shape that pages make their images for.
  image: { width: '100%', aspectRatio: 1.91 },
  texts: { paddingHorizontal: 12, paddingVertical: 10, gap: 2 },
  title: { color: '#10161C', fontSize: 15, lineHeight: 20, fontWeight: '600' },
  darkTitle: { color: '#FFFFFF' },
  host: { color: '#51606D', fontSize: 13 },
  darkHost: { color: '#A9B7C3' },
});
