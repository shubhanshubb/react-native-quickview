import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { QuickViewEmbed } from 'react-native-quickview';
import { ScreenHeader } from './ScreenHeader';
import { describeError } from './describeError';
import { SERVER } from './server';
import { useTheme } from './theme';

const FILES = [
  { label: 'PDF', path: 'report.pdf' },
  { label: 'Image', path: 'gradient.png' },
  { label: 'Video', path: 'clip.mp4' },
  { label: 'Text', path: 'notes.txt' },
  { label: 'Word', path: 'letter.docx' },
  { label: 'Missing', path: 'missing.pdf' },
];

/** An app's own screen around an embedded preview. */
export function DocumentScreen({ onBack }: { onBack: () => void }) {
  const theme = useTheme();
  const [selected, setSelected] = useState(FILES[0]!);
  const [status, setStatus] = useState('Loading');

  return (
    <View style={[styles.flex, { backgroundColor: theme.background }]}>
      <ScreenHeader title="Document" onBack={onBack} />
      <View style={styles.tabs}>
        {FILES.map((file) => {
          const active = file === selected;
          return (
            <Pressable
              key={file.path}
              accessibilityRole="tab"
              accessibilityState={{ selected: active }}
              onPress={() => {
                if (!active) {
                  setStatus('Loading');
                  setSelected(file);
                }
              }}
              style={[
                styles.tab,
                { backgroundColor: active ? theme.accent : theme.card },
              ]}
            >
              <Text
                style={[
                  styles.tabText,
                  { color: active ? '#FFFFFF' : theme.ink },
                ]}
              >
                {file.label}
              </Text>
            </Pressable>
          );
        })}
      </View>
      <ScrollView contentContainerStyle={styles.content}>
        <QuickViewEmbed
          uri={`${SERVER}/${selected.path}`}
          style={[styles.preview, { backgroundColor: theme.card }]}
          onLoad={() => setStatus(`Showing ${selected.path}`)}
          onError={(error) => setStatus(describeError(error).text)}
        />
        <Text style={[styles.status, { color: theme.ink }]}>{status}</Text>
        <Text style={[styles.note, { color: theme.muted }]}>
          This text and the tabs belong to the app. Only the preview above is
          QuickView. The page around it scrolls too.
        </Text>
        <View style={[styles.filler, { backgroundColor: theme.card }]} />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  tabs: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, padding: 16 },
  tab: { borderRadius: 18, paddingHorizontal: 14, paddingVertical: 9 },
  tabText: { fontSize: 14, fontWeight: '600' },
  content: { paddingHorizontal: 16, paddingBottom: 40 },
  preview: { height: 420, borderRadius: 16 },
  status: { marginTop: 16, fontSize: 16, fontWeight: '600' },
  note: { marginTop: 6, fontSize: 14, lineHeight: 20 },
  filler: { marginTop: 24, height: 320, borderRadius: 16 },
});
