import {
  Platform,
  Pressable,
  StatusBar,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { QuickViewMenu, type MenuItem } from 'react-native-quickview';
import { useTheme } from './theme';

export function ScreenHeader({
  title,
  onBack,
  action,
}: {
  title: string;
  onBack: () => void;
  /** A button with a menu. */
  action?: {
    title: string;
    items: MenuItem[];
    onSelect: (id: string) => void;
  };
}) {
  const theme = useTheme();
  return (
    <View style={[styles.header, { backgroundColor: theme.card }]}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Back"
        onPress={onBack}
        style={({ pressed }) => [styles.side, pressed && styles.pressed]}
      >
        <Text style={[styles.back, { color: theme.accent }]}>Back</Text>
      </Pressable>
      <Text
        accessibilityRole="header"
        style={[styles.title, { color: theme.ink }]}
      >
        {title}
      </Text>
      {action ? (
        <QuickViewMenu
          openOn="press"
          menuItems={action.items}
          onMenuItemPress={action.onSelect}
          style={styles.side}
        >
          <Text style={[styles.back, { color: theme.accent }]}>
            {action.title}
          </Text>
        </QuickViewMenu>
      ) : (
        <View style={styles.side} />
      )}
    </View>
  );
}

const TOP = Platform.OS === 'android' ? (StatusBar.currentHeight ?? 0) : 60;

const styles = StyleSheet.create({
  header: {
    paddingTop: TOP,
    minHeight: TOP + 52,
    flexDirection: 'row',
    alignItems: 'center',
  },
  side: { width: 76, minHeight: 48, paddingLeft: 16, justifyContent: 'center' },
  back: { fontSize: 16, fontWeight: '600' },
  title: { flex: 1, textAlign: 'center', fontSize: 17, fontWeight: '700' },
  pressed: { opacity: 0.55 },
});
