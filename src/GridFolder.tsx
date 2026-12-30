import {
  createContext,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  BackHandler,
  Pressable,
  StyleSheet,
  Text,
  useColorScheme,
  View,
} from 'react-native';

/** Tells a folder that one inside it has opened, or closed. */
const InnerFolder = createContext<(open: boolean) => void>(() => {});

/** Covers the grid with the files of a folder, and a way back. */
export function GridFolder({
  title,
  backLabel,
  onBack,
  children,
}: {
  title: string;
  backLabel: string;
  onBack: () => void;
  children: ReactNode;
}) {
  const color = useColorScheme() === 'dark' ? '#FFFFFF' : '#10161C';
  // Only the innermost folder shows its header.
  const [covered, setCovered] = useState(false);
  const tellParent = useContext(InnerFolder);
  useEffect(() => {
    tellParent(true);
    return () => tellParent(false);
  }, [tellParent]);
  const back = useRef(onBack);
  useEffect(() => {
    back.current = onBack;
  });
  useEffect(() => {
    // Android's own back gesture leaves the folder first.
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        back.current();
        return true;
      }
    );
    return () => subscription.remove();
  }, []);

  return (
    <View style={StyleSheet.absoluteFill}>
      <View style={[styles.header, covered && styles.covered]}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={backLabel}
          hitSlop={8}
          onPress={onBack}
          style={({ pressed }) => [styles.back, pressed && styles.pressed]}
        >
          <View style={[styles.chevron, { borderColor: color }]} />
        </Pressable>
        <Text
          accessibilityRole="header"
          ellipsizeMode="middle"
          numberOfLines={1}
          style={[styles.title, { color }]}
        >
          {title}
        </Text>
      </View>
      <InnerFolder.Provider value={setCovered}>{children}</InnerFolder.Provider>
    </View>
  );
}

const styles = StyleSheet.create({
  header: { height: 48, flexDirection: 'row', alignItems: 'center' },
  covered: { display: 'none' },
  back: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pressed: { opacity: 0.5 },
  chevron: {
    width: 12,
    height: 12,
    marginLeft: 5,
    borderLeftWidth: 2.5,
    borderBottomWidth: 2.5,
    transform: [{ rotate: '45deg' }],
  },
  title: { flex: 1, marginRight: 16, fontSize: 17, fontWeight: '600' },
});
