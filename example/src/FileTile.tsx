import { useRef, type ComponentRef } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import type { SourceRect } from 'react-native-quickview';
import { measure } from './measure';
import { useTheme } from './theme';

export type FileKind = 'text' | 'table' | 'code' | 'image' | 'audio';

export type SampleFile = {
  /** Path on the sample server. */
  path: string;
  name: string;
  detail: string;
  kind: FileKind;
  tint: string;
};

type Props = {
  file: SampleFile;
  busy: boolean;
  disabled: boolean;
  onPress: (sourceRect: SourceRect) => void;
};

export function FileTile({ file, busy, disabled, onPress }: Props) {
  const theme = useTheme();
  const page = useRef<ComponentRef<typeof View>>(null);
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`Open ${file.name}`}
      accessibilityState={{ busy, disabled }}
      disabled={disabled}
      onPress={async () => onPress(await measure(page, 6))}
      style={({ pressed }) => [styles.tile, pressed && styles.pressed]}
    >
      <View ref={page} style={styles.page}>
        <Miniature kind={file.kind} tint={file.tint} />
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
  );
}

const TEXT_LINES = [70, 100, 92, 100, 58];
const CODE_LINES = [
  [0, 20],
  [14, 62],
  [14, 80],
  [14, 48],
  [0, 20],
] as const;
const BARS = [10, 22, 34, 18, 42, 28, 38, 14, 24, 10];
const CELLS = Array.from({ length: 12 }, (_, i) => i);

// Pages stay white in dark mode, like paper.
function Miniature({ kind, tint }: { kind: FileKind; tint: string }) {
  switch (kind) {
    case 'text':
      return (
        <View style={styles.lines}>
          {TEXT_LINES.map((width, i) => (
            <View
              key={i}
              style={[
                i === 0 ? styles.heading : styles.line,
                { width: `${width}%` },
                i === 0 && { backgroundColor: tint },
              ]}
            />
          ))}
        </View>
      );
    case 'code':
      return (
        <View style={styles.lines}>
          {CODE_LINES.map(([indent, width], i) => (
            <View
              key={i}
              style={[
                styles.line,
                { marginLeft: `${indent}%`, width: `${width}%` },
                i % 2 === 1 && { backgroundColor: tint },
              ]}
            />
          ))}
        </View>
      );
    case 'table':
      return (
        <View style={styles.table}>
          {CELLS.map((i) => (
            <View
              key={i}
              style={[styles.cell, i < 3 && { backgroundColor: tint }]}
            />
          ))}
        </View>
      );
    case 'image':
      return (
        <View style={[styles.picture, { backgroundColor: tint }]}>
          <View style={styles.sun} />
          <View style={styles.hill} />
        </View>
      );
    case 'audio':
      return (
        <View style={styles.wave}>
          {BARS.map((height, i) => (
            <View
              key={i}
              style={[styles.bar, { height, backgroundColor: tint }]}
            />
          ))}
        </View>
      );
  }
}

const styles = StyleSheet.create({
  tile: {
    width: '33.33%',
    alignItems: 'center',
    paddingVertical: 12,
    paddingHorizontal: 4,
  },
  pressed: { opacity: 0.55 },
  page: {
    width: 66,
    height: 84,
    borderRadius: 6,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: '#C3CCD4',
    backgroundColor: '#FFFFFF',
    overflow: 'hidden',
  },
  busy: {
    ...StyleSheet.absoluteFill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(255, 255, 255, 0.8)',
  },
  name: { marginTop: 8, fontSize: 13, fontWeight: '600' },
  detail: { marginTop: 1, fontSize: 12 },
  lines: { flex: 1, padding: 10, gap: 8 },
  heading: { height: 6, borderRadius: 2 },
  line: { height: 4, borderRadius: 2, backgroundColor: '#CBD3DA' },
  table: {
    flex: 1,
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignContent: 'center',
    justifyContent: 'center',
    gap: 3,
  },
  cell: { width: 16, height: 13, borderRadius: 1, backgroundColor: '#DDE3E8' },
  picture: { flex: 1, overflow: 'hidden' },
  sun: {
    position: 'absolute',
    top: 14,
    right: 13,
    width: 14,
    height: 14,
    borderRadius: 7,
    backgroundColor: '#FFE08A',
  },
  hill: {
    position: 'absolute',
    bottom: -34,
    left: -14,
    width: 74,
    height: 74,
    borderRadius: 14,
    backgroundColor: 'rgba(255, 255, 255, 0.55)',
    transform: [{ rotate: '45deg' }],
  },
  wave: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  bar: { width: 3, borderRadius: 1.5 },
});
