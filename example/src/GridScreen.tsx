import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import QuickView, {
  QuickViewGrid,
  QuickViewMenu,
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
const SOURCES: MenuItem[] = [
  { id: 'file', title: 'Files', icon: 'folder' },
  { id: 'media', title: 'Photos and videos', icon: 'photo.on.rectangle' },
];
const SHAPES = ['square', 'rounded', 'circle'] as const;
const SHAPE_MENU: MenuItem[] = [
  { id: 'square', title: 'Square', icon: 'square' },
  { id: 'rounded', title: 'Rounded', icon: 'app' },
  { id: 'circle', title: 'Circle', icon: 'circle' },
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
  { uri: `${SERVER}/guide.docx` },
  { uri: `${SERVER}/data.json`, subtitle: 'With its own subtitle' },
  { uri: `${SERVER}/photos.zip` },
  { uri: 'https://shubhanshubb.dev' },
  { uri: 'https://reactnative.dev' },
  { uri: 'https://github.com/shubhanshubb/react-native-quickview' },
  // The password is "quickview".
  { uri: `${SERVER}/locked.zip` },
  { uri: `${SERVER}/locked.pdf` },
  // Broken on purpose.
  { uri: `${SERVER}/damaged.zip` },
  { uri: `${SERVER}/damaged.pdf` },
  { uri: `${SERVER}/damaged.png` },
  { uri: `${SERVER}/damaged.mp4` },
  // Not on the server, and not a type that anything can open.
  { uri: `${SERVER}/drawing.xyz` },
];

/** Lorem Picsum has free sample photos, in pages. */
async function fetchPhotos(page: number): Promise<GridFile[]> {
  const response = await fetch(
    `https://picsum.photos/v2/list?page=${page}&limit=${PAGE}`
  );
  if (!response.ok) {
    throw new Error(`The photos didn't load: ${response.status}`);
  }
  const photos: { id: string; author: string }[] = await response.json();
  return photos.map(({ id, author }, index) => ({
    uri: `https://picsum.photos/id/${id}/900/1200.jpg`,
    thumbnail: `https://picsum.photos/id/${id}/300/400.jpg`,
    kind: 'image',
    title: author,
    // They have no dates, so this is a new month every 25 photos.
    date: new Date(2026, 11 - Math.floor(((page - 1) * PAGE + index) / 25), 15),
  }));
}

export function GridScreen({ onBack }: { onBack: () => void }) {
  const theme = useTheme();
  const [layout, setLayout] = useState<(typeof LAYOUTS)[number]>('grid');
  const [files, setFiles] = useState(SAMPLES);
  const [pages, setPages] = useState(0);
  const [loading, setLoading] = useState(false);
  const [shape, setShape] = useState<(typeof SHAPES)[number]>('square');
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

  // Not a timer: Android pauses those while the gallery is open.
  const loadMore = async () => {
    if (loading || pages === PAGES) {
      return;
    }
    setLoading(true);
    try {
      const next = await fetchPhotos(pages + 1);
      setFiles((current) => [...current, ...next]);
      setPages(pages + 1);
    } catch (error) {
      setStatus(describeError(error).text);
    }
    setLoading(false);
  };

  return (
    <View style={[styles.flex, { backgroundColor: theme.background }]}>
      <ScreenHeader
        title="Grid"
        onBack={onBack}
        action={{
          title: 'Upload',
          items: SOURCES,
          onSelect: (id) => upload(id === 'media' ? 'media' : 'file'),
        }}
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
        <QuickViewMenu
          openOn="press"
          menuItems={SHAPE_MENU}
          onMenuItemPress={(id) =>
            setShape(SHAPES.find((item) => item === id) ?? 'square')
          }
          style={[styles.tab, { backgroundColor: theme.card }]}
        >
          <Text style={[styles.tabText, { color: theme.accent }]}>Shape</Text>
        </QuickViewMenu>
      </View>
      <Text numberOfLines={1} style={[styles.status, { color: theme.muted }]}>
        {status}
      </Text>
      <QuickViewGrid
        style={styles.flex}
        files={files}
        layout={layout}
        tileShape={shape}
        loadingMore={loading}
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
  status: { paddingHorizontal: 16, paddingBottom: 6, fontSize: 13 },
});
