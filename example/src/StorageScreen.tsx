import { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Animated,
  Easing,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import QuickView from 'react-native-quickview';
import { describeError } from './describeError';
import { formatBytes } from './formatBytes';
import { ScreenHeader } from './ScreenHeader';
import { useTheme } from './theme';
import { ResultText, type Result } from './ui';

export function StorageScreen({ onBack }: { onBack: () => void }) {
  const theme = useTheme();
  const [size, setSize] = useState<number | null>(null);
  const [shown, setShown] = useState(0);
  const [result, setResult] = useState<Result>();
  const count = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    QuickView.getCacheSize().then(setSize, (error) =>
      setResult(describeError(error))
    );
  }, []);

  // Counts to the new size, up when the screen opens and down when cleared.
  useEffect(() => {
    if (size === null) {
      return;
    }
    const listener = count.addListener(({ value }) => setShown(value));
    Animated.timing(count, {
      toValue: size,
      duration: 700,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: false,
    }).start();
    return () => count.removeListener(listener);
  }, [size, count]);

  const clear = async () => {
    try {
      await QuickView.clearCache();
      setSize(await QuickView.getCacheSize());
      setResult({ ok: true, text: 'Downloads deleted from this device' });
    } catch (error) {
      setResult(describeError(error));
    }
  };

  const confirm = () =>
    Alert.alert(
      'Clear downloads?',
      'Files will download again the next time you open them.',
      [
        { text: 'Cancel', style: 'cancel' },
        { text: 'Clear', style: 'destructive', onPress: clear },
      ]
    );

  const { value, unit } = formatBytes(shown);
  const total = formatBytes(size ?? 0);
  const empty = !size;

  return (
    <View style={[styles.screen, { backgroundColor: theme.background }]}>
      <ScreenHeader title="Storage" onBack={onBack} />
      <View style={styles.content}>
        <View style={[styles.card, { backgroundColor: theme.card }]}>
          <View
            accessible
            accessibilityLabel={`${total.value} ${total.unit} used by downloads`}
            style={styles.size}
          >
            <Text style={[styles.value, { color: theme.ink }]}>{value}</Text>
            <Text style={[styles.unit, { color: theme.muted }]}>{unit}</Text>
          </View>
          <Text style={[styles.detail, { color: theme.muted }]}>
            {empty
              ? 'Nothing is stored on this device.'
              : 'Downloads, pasted files and thumbnails kept on this device so they open faster.'}
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityState={{ disabled: empty }}
            disabled={empty}
            onPress={confirm}
            style={({ pressed }) => [
              styles.button,
              { borderColor: empty ? theme.line : theme.bad },
              pressed && styles.pressed,
            ]}
          >
            <Text
              style={[
                styles.buttonText,
                { color: empty ? theme.muted : theme.bad },
              ]}
            >
              Clear downloads
            </Text>
          </Pressable>
          <ResultText result={result} />
        </View>
        <Text style={[styles.note, { color: theme.muted }]}>
          Your own files and photos are never deleted.
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: 16 },
  card: { padding: 24, borderRadius: 20 },
  size: { flexDirection: 'row', alignItems: 'baseline', gap: 8 },
  value: { fontSize: 64, fontWeight: '800', fontVariant: ['tabular-nums'] },
  unit: { fontSize: 24, fontWeight: '600' },
  detail: { marginTop: 4, fontSize: 16, lineHeight: 23 },
  button: {
    minHeight: 50,
    marginTop: 24,
    borderWidth: 1.5,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  buttonText: { fontSize: 16, fontWeight: '700' },
  pressed: { opacity: 0.55 },
  note: { marginTop: 14, marginHorizontal: 8, fontSize: 14, lineHeight: 20 },
});
