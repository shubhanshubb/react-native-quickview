import { useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';
import QuickView, {
  QuickViewGrid,
  type GridFile,
  type MenuItem,
} from 'react-native-quickview';
import { ScreenHeader } from './ScreenHeader';
import { describeError } from './describeError';
import { PICTURES, SERVER } from './server';
import { useTheme } from './theme';

const LAYOUTS = ['grid', 'mosaic', 'list'] as const;
const MENU: MenuItem[] = [
  { id: 'reply', title: 'Reply', icon: 'arrowshape.turn.up.left' },
  { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
];
const TITLES = { grid: 'Squares', mosaic: 'Mosaic', list: 'List' };
const PAGE = 40;
const PAGES = 5;

const SAMPLES: GridFile[] = [
  { uri: `${PICTURES}/og-image.jpg` },
  { uri: `${PICTURES}/SB_Avatar.png` },
  { uri: `${PICTURES}/quickview-card.webp` },
  { uri: `${PICTURES}/qa-logger-preview.webp` },
  { uri: `${PICTURES}/skelo-card.webp` },
  { uri: `${PICTURES}/About.png` },
  { uri: `${SERVER}/gradient.png` },
  { uri: `${SERVER}/clip.mp4`, thumbnail: `${SERVER}/gradient.png` },
  { uri: `${SERVER}/report.pdf` },
  { uri: `${SERVER}/tone.wav` },
  { uri: `${SERVER}/table.csv` },
  { uri: `${SERVER}/letter.docx` },
  { uri: `${SERVER}/data.json`, subtitle: 'With its own subtitle' },
  { uri: `${SERVER}/photos.zip` },
  { uri: 'https://shubhanshubb.dev' },
  { uri: 'https://reactnative.dev' },
  { uri: 'https://github.com/shubhanshubb/react-native-quickview' },
  // Broken on purpose.
  { uri: `${SERVER}/damaged.zip` },
  { uri: `${SERVER}/damaged.pdf` },
  { uri: `${SERVER}/damaged.png` },
  { uri: `${SERVER}/damaged.mp4` },
  // Not on the server, and not a type that anything can open.
  { uri: `${SERVER}/drawing.xyz` },
];

/** Lorem Picsum has free sample photos. */
function photos(page: number): GridFile[] {
  return Array.from({ length: PAGE }, (_, index) => {
    const seed = page * PAGE + index;
    return {
      uri: `https://picsum.photos/seed/quickview${seed}/900/1200`,
      thumbnail: `https://picsum.photos/seed/quickview${seed}/300/400`,
      kind: 'image',
      title: `Photo ${seed + 1}`,
    };
  });
}

export function GridScreen({ onBack }: { onBack: () => void }) {
  const theme = useTheme();
  const [layout, setLayout] = useState<(typeof LAYOUTS)[number]>('grid');
  const [files, setFiles] = useState(() => [...SAMPLES, ...photos(0)]);
  const [pages, setPages] = useState(1);
  const [status, setStatus] = useState('Tap a tile, or pinch the grid');

  const upload = async (type: 'file' | 'media') => {
    try {
      const picked = await QuickView.pick({ type, multiple: true });
      setFiles((current) => [
        ...picked.map(({ uri, name }) => ({ uri, fileName: name })),
        ...current,
      ]);
      setStatus(`${picked.length} added`);
    } catch (error) {
      setStatus(describeError(error).text);
    }
  };
  const chooseSource = () =>
    Alert.alert(
      'Upload from this device',
      undefined,
      [
        { text: 'Files', onPress: () => upload('file') },
        { text: 'Photos and videos', onPress: () => upload('media') },
      ],
      { cancelable: true }
    );

  const loadMore = () => {
    if (pages < PAGES) {
      setFiles((current) => [...current, ...photos(pages)]);
      setPages(pages + 1);
    }
  };

  return (
    <View style={[styles.flex, { backgroundColor: theme.background }]}>
      <ScreenHeader
        title="Grid"
        onBack={onBack}
        action={{ title: 'Upload', onPress: chooseSource }}
      />
      <View style={styles.bar}>
        {LAYOUTS.map((item) => (
          <Pressable
            key={item}
            accessibilityRole="tab"
            accessibilityState={{ selected: item === layout }}
            onPress={() => setLayout(item)}
            style={[
              styles.tab,
              { backgroundColor: item === layout ? theme.accent : theme.card },
            ]}
          >
            <Text
              style={[
                styles.tabText,
                { color: item === layout ? theme.onAccent : theme.ink },
              ]}
            >
              {TITLES[item]}
            </Text>
          </Pressable>
        ))}
        <Text numberOfLines={1} style={[styles.status, { color: theme.muted }]}>
          {status}
        </Text>
      </View>
      <QuickViewGrid
        style={styles.flex}
        files={files}
        layout={layout}
        showFilterBar
        onEndReached={loadMore}
        menuItems={MENU}
        onMenuItemPress={(id, file, index) => {
          if (id === 'delete') {
            setFiles((current) => current.filter((item) => item !== file));
          }
          setStatus(`${id}: file ${index + 1}`);
        }}
        onMenuActionComplete={(action, _file, index) =>
          setStatus(`${action} done: file ${index + 1}`)
        }
        onIndexChange={(index) => setStatus(`On file ${index + 1}`)}
        onClose={() => setStatus('Closed')}
        onError={(error) => setStatus(describeError(error).text)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  bar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingHorizontal: 12,
    paddingVertical: 8,
  },
  tab: {
    minHeight: 44,
    paddingHorizontal: 16,
    borderRadius: 12,
    justifyContent: 'center',
  },
  tabText: { fontSize: 15, fontWeight: '600' },
  status: { flex: 1, textAlign: 'right', fontSize: 13 },
});
