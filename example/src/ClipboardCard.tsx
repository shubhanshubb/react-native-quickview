import { useEffect, useRef, useState } from 'react';
import {
  Animated,
  AppState,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import QuickView from 'react-native-quickview';
import { useTheme } from './theme';

const VISIBLE_MS = 6000;

/** Slides in once for everything that is copied. */
export function ClipboardCard({ onPreview }: { onPreview: () => void }) {
  const theme = useTheme();
  const [visible, setVisible] = useState(false);
  const position = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const check = async () => {
      if (await QuickView.hasClipboardContent({ onlyNew: true })) {
        setVisible(true);
      }
    };
    check();
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        check();
      }
    });
    return () => subscription.remove();
  }, []);

  useEffect(() => {
    Animated.spring(position, {
      toValue: visible ? 1 : 0,
      damping: 18,
      stiffness: 220,
      useNativeDriver: true,
    }).start();
    if (!visible) {
      return;
    }
    const timer = setTimeout(() => setVisible(false), VISIBLE_MS);
    return () => clearTimeout(timer);
  }, [visible, position]);

  return (
    <Animated.View
      accessibilityLiveRegion="polite"
      accessibilityElementsHidden={!visible}
      importantForAccessibility={visible ? 'auto' : 'no-hide-descendants'}
      pointerEvents={visible ? 'auto' : 'none'}
      style={[
        styles.card,
        {
          backgroundColor: theme.ink,
          opacity: position,
          transform: [
            {
              translateY: position.interpolate({
                inputRange: [0, 1],
                outputRange: [80, 0],
              }),
            },
          ],
        },
      ]}
    >
      <View style={[styles.icon, { borderColor: theme.background }]} />
      <Text style={[styles.text, { color: theme.background }]}>
        You copied something
      </Text>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Preview clipboard"
        onPress={() => {
          setVisible(false);
          onPreview();
        }}
        style={({ pressed }) => [styles.button, pressed && styles.pressed]}
      >
        <Text style={[styles.buttonText, { color: theme.background }]}>
          Preview
        </Text>
      </Pressable>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  card: {
    position: 'absolute',
    left: 16,
    right: 16,
    bottom: 40,
    minHeight: 56,
    paddingLeft: 18,
    borderRadius: 16,
    flexDirection: 'row',
    alignItems: 'center',
  },
  icon: { width: 14, height: 18, borderWidth: 2, borderRadius: 3 },
  text: { flex: 1, marginLeft: 12, fontSize: 15, fontWeight: '500' },
  button: { minHeight: 56, paddingHorizontal: 18, justifyContent: 'center' },
  buttonText: {
    fontSize: 15,
    fontWeight: '700',
    textDecorationLine: 'underline',
  },
  pressed: { opacity: 0.55 },
});
