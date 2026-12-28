import type { ReactNode } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTheme } from './theme';

export type Result = { ok: boolean; text: string };

export function Section({
  title,
  children,
}: {
  title: string;
  children: ReactNode;
}) {
  const theme = useTheme();
  return (
    <View style={styles.section}>
      <Text
        accessibilityRole="header"
        style={[styles.sectionTitle, { color: theme.ink }]}
      >
        {title}
      </Text>
      <View style={[styles.card, { backgroundColor: theme.card }]}>
        {children}
      </View>
    </View>
  );
}

export function ResultText({ result }: { result?: Result }) {
  const theme = useTheme();
  if (!result) {
    return null;
  }
  return (
    <Text
      accessibilityLiveRegion="polite"
      style={[styles.result, { color: result.ok ? theme.good : theme.bad }]}
    >
      {result.text}
    </Text>
  );
}

export function Button({
  title,
  onPress,
}: {
  title: string;
  onPress: () => void;
}) {
  const theme = useTheme();
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        { backgroundColor: theme.accent },
        pressed && styles.pressed,
      ]}
    >
      <Text style={[styles.buttonText, { color: theme.onAccent }]}>
        {title}
      </Text>
    </Pressable>
  );
}

type RowProps = {
  title: string;
  detail: string;
  action: string;
  first?: boolean;
  result?: Result;
  onPress: () => void;
};

export function Row({
  title,
  detail,
  action,
  first,
  result,
  onPress,
}: RowProps) {
  const theme = useTheme();
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.row,
        !first && {
          borderTopWidth: StyleSheet.hairlineWidth,
          borderTopColor: theme.line,
        },
        pressed && styles.pressed,
      ]}
    >
      <View style={styles.rowText}>
        <Text style={[styles.rowTitle, { color: theme.ink }]}>{title}</Text>
        <Text style={[styles.rowDetail, { color: theme.muted }]}>{detail}</Text>
        <ResultText result={result} />
      </View>
      <Text style={[styles.action, { color: theme.accent }]}>{action}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  section: { marginTop: 28 },
  sectionTitle: {
    marginBottom: 10,
    marginLeft: 4,
    fontSize: 20,
    fontWeight: '700',
  },
  card: { borderRadius: 16, overflow: 'hidden' },
  result: { marginTop: 6, fontSize: 13, fontWeight: '500' },
  button: {
    minHeight: 44,
    paddingHorizontal: 18,
    borderRadius: 12,
    justifyContent: 'center',
  },
  buttonText: { fontSize: 15, fontWeight: '600' },
  pressed: { opacity: 0.55 },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    padding: 16,
  },
  rowText: { flex: 1 },
  rowTitle: { fontSize: 16, fontWeight: '600' },
  rowDetail: { marginTop: 2, fontSize: 14, lineHeight: 19 },
  action: { fontSize: 15, fontWeight: '600' },
});
