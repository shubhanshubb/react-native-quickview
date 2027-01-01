import { useRef, type ComponentRef } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  QuickViewMenu,
  type MenuAction,
  type QuickViewError,
  type SourceRect,
} from 'react-native-quickview';
import { measure } from './measure';
import { SERVER } from './server';
import { useTheme } from './theme';

/** Each one is drawn in the SVG next to it, and exported at 1x, 2x and 3x. */
const ICONS = {
  pdf: require('./icons/pdf.png'),
  docx: require('./icons/docx.png'),
  rtf: require('./icons/rtf.png'),
  png: require('./icons/png.png'),
  wav: require('./icons/wav.png'),
  csv: require('./icons/csv.png'),
  json: require('./icons/json.png'),
  mp4: require('./icons/mp4.png'),
  txt: require('./icons/txt.png'),
};

export type SampleFile = {
  /** Path on the sample server. */
  path: string;
  name: string;
  detail: string;
  icon: keyof typeof ICONS;
};

type Props = {
  file: SampleFile;
  busy: boolean;
  disabled: boolean;
  onPress: (sourceRect: SourceRect) => void;
  onMenuAction: (action: MenuAction) => void;
  onMenuError: (error: QuickViewError) => void;
};

export function FileTile({
  file,
  busy,
  disabled,
  onPress,
  onMenuAction,
  onMenuError,
}: Props) {
  const theme = useTheme();
  const page = useRef<ComponentRef<typeof View>>(null);
  return (
    <QuickViewMenu
      style={styles.tile}
      file={{ uri: `${SERVER}/${file.path}`, fileName: file.name }}
      onMenuActionComplete={onMenuAction}
      onError={onMenuError}
    >
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={`Open ${file.name}`}
        accessibilityState={{ busy, disabled }}
        disabled={disabled}
        onPress={async () => onPress(await measure(page, 6))}
        style={({ pressed }) => [styles.press, pressed && styles.pressed]}
      >
        <View ref={page} style={styles.page}>
          <Image source={ICONS[file.icon]} style={styles.icon} />
          {busy && (
            <View style={styles.busy}>
              <ActivityIndicator color="#14202B" />
            </View>
          )}
        </View>
        <Text numberOfLines={1} style={[styles.name, { color: theme.ink }]}>
          {file.name}
        </Text>
        <Text numberOfLines={1} style={[styles.detail, { color: theme.muted }]}>
          {file.detail}
        </Text>
      </Pressable>
    </QuickViewMenu>
  );
}

const styles = StyleSheet.create({
  tile: { width: '33.33%' },
  press: {
    alignItems: 'center',
    paddingVertical: 12,
    paddingHorizontal: 4,
  },
  pressed: { opacity: 0.55 },
  page: { width: 66, height: 84, borderRadius: 7, overflow: 'hidden' },
  icon: { width: 66, height: 84 },
  busy: {
    ...StyleSheet.absoluteFill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(255, 255, 255, 0.8)',
  },
  name: { marginTop: 8, fontSize: 13, fontWeight: '600' },
  detail: { marginTop: 1, fontSize: 12 },
});
