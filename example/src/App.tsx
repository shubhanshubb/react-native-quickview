import { useEffect, useState } from 'react';
import {
  BackHandler,
  Platform,
  ScrollView,
  StatusBar,
  StyleSheet,
  Text,
  View,
  Alert,
} from 'react-native';
import QuickView, {
  QuickViewThumbnail,
  type DownloadProgress,
  type SourceRect,
} from 'react-native-quickview';
import { ChatScreen } from './ChatScreen';
import { ClipboardCard } from './ClipboardCard';
import { DocumentScreen } from './DocumentScreen';
import { describeError } from './describeError';
import { formatBytes } from './formatBytes';
import { GridScreen } from './GridScreen';
import { HAS_SAMPLE_SERVER, SERVER } from './server';
import { StorageScreen } from './StorageScreen';
import { FileTile, type SampleFile } from './FileTile';
import { Button, ResultText, Row, Section, type Result } from './ui';
import { useTheme } from './theme';

const FILES: SampleFile[] = [
  file('report.pdf', 'PDF', 'pdf'),
  file('letter.docx', 'Word', 'docx'),
  file('letter.rtf', 'Rich text', 'rtf'),
  file('gradient.png', 'Image', 'png'),
  file('tone.wav', 'Audio', 'wav'),
  file('table.csv', 'Table', 'csv'),
  file('data.json', 'JSON', 'json'),
  file('clip.mp4', 'Video', 'mp4'),
  // GitHub doesn't say what a file without an extension is.
  HAS_SAMPLE_SERVER
    ? file('no-extension', 'PDF, no suffix', 'pdf')
    : file('notes.txt', 'Text', 'txt'),
];

const TYPES = [
  'pdf',
  'jpg',
  'docx',
  'xlsx',
  'zip',
  'mp4',
  'usdz',
  'mkv',
  'xyz',
];

function file(
  path: string,
  detail: string,
  icon: SampleFile['icon']
): SampleFile {
  return { path, name: path, detail, icon };
}

const ACTION_DONE = { share: 'Shared', save: 'Saved', copy: 'Copied' };

const megabytes = (bytes: number) => (bytes / 1_000_000).toFixed(1);

export default function App() {
  const theme = useTheme();
  const [opening, setOpening] = useState<string | null>(null);
  const [results, setResults] = useState<Record<string, Result | undefined>>(
    {}
  );
  const [types, setTypes] = useState<Record<string, boolean> | null>(null);
  const [progress, setProgress] = useState<DownloadProgress | null>(null);
  const [controller, setController] = useState<AbortController | null>(null);
  const [screen, setScreen] = useState<
    'home' | 'chat' | 'storage' | 'document' | 'grid'
  >('home');
  const [stored, setStored] = useState(0);
  const downloading = controller !== null;

  const setResult = (key: string, result?: Result) =>
    setResults((current) => ({ ...current, [key]: result }));

  /** Runs an action and shows its outcome next to whatever started it. */
  const run = async (key: string, action: () => Promise<string>) => {
    setResult(key);
    try {
      setResult(key, { ok: true, text: await action() });
    } catch (error) {
      setResult(key, describeError(error));
    }
  };

  useEffect(() => {
    if (screen === 'home') {
      return;
    }
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        setScreen('home');
        return true;
      }
    );
    return () => subscription.remove();
  }, [screen]);

  // Every action here can add or remove files, and each one ends in a result.
  useEffect(() => {
    if (screen === 'home') {
      QuickView.getCacheSize().then(setStored, () => {});
    }
  }, [screen, results, opening]);

  const previewClipboard = () =>
    run('clipboard', async () =>
      (await QuickView.openClipboard()) ? 'Opened' : 'Nothing to preview'
    );

  const openFile = async (path: string, sourceRect: SourceRect) => {
    setOpening(path);
    setResult('files');
    try {
      await QuickView.open({
        uri: `${SERVER}/${path}`,
        sourceRect,
        onClose: () => setResult('files', { ok: true, text: `Closed ${path}` }),
      });
    } catch (error) {
      setResult('files', describeError(error));
    } finally {
      setOpening(null);
    }
  };

  const openGallery = () =>
    run('gallery', async () => {
      let last = 0;
      let chosen = '';
      await QuickView.openGallery({
        files: [
          'gradient.png',
          'clip.mp4',
          'report.pdf',
          'missing.pdf',
          'letter.docx',
          'data.json',
        ].map((path) => ({
          uri: `${SERVER}/${path}`,
          title: path,
          caption: path === 'gradient.png' ? 'Swipe for more files' : undefined,
        })),
        menuPlacement: 'footer',
        menuItems: [
          { id: 'favourite', title: 'Favourite', icon: 'heart' },
          {
            id: 'comment',
            title: 'Comment',
            icon: 'text.bubble',
            closesViewer: true,
          },
          { id: 'edit', title: 'Edit', icon: 'pencil' },
          { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
        ],
        onMenuItemPress: (id, { title }) => {
          if (id === 'comment') {
            Alert.alert('Comment', `Write about ${title}`);
          } else {
            chosen = `${id}: ${title}`;
          }
        },
        onIndexChange: (index) => {
          last = index;
        },
        onError: (error, index) =>
          console.log(`Gallery file ${index + 1}: ${error.code}`),
        onClose: () =>
          setResult('gallery', {
            ok: true,
            text: chosen || `Closed on file ${last + 1} of 6`,
          }),
      });
      return 'Opened';
    });

  const pickFiles = () =>
    run('pick', async () => {
      const files = await QuickView.pick({ multiple: true });
      if (files.length === 0) {
        return 'Nothing picked';
      }
      await QuickView.openGallery({
        files: files.map(({ uri, name }) => ({ uri, title: name })),
      });
      return files.map(({ name }) => name).join(', ');
    });

  const downloadLargeFile = async () => {
    const next = new AbortController();
    setController(next);
    setProgress(null);
    await run('download', async () => {
      await QuickView.download({
        uri: `${SERVER}/slow.txt`,
        cacheFile: false,
        signal: next.signal,
        onProgress: setProgress,
      });
      return 'Download complete';
    });
    setController(null);
  };

  const checkTypes = () =>
    run('types', async () => {
      const answers = await Promise.all(
        TYPES.map((type) => QuickView.canPreview({ uri: `/file.${type}` }))
      );
      setTypes(
        Object.fromEntries(TYPES.map((type, i) => [type, answers[i] ?? false]))
      );
      const count = answers.filter(Boolean).length;
      return `${count} of ${TYPES.length} can be previewed on this device`;
    });

  if (screen === 'chat') {
    return <ChatScreen onBack={() => setScreen('home')} />;
  }
  if (screen === 'grid') {
    return <GridScreen onBack={() => setScreen('home')} />;
  }
  if (screen === 'document') {
    return <DocumentScreen onBack={() => setScreen('home')} />;
  }
  if (screen === 'storage') {
    return <StorageScreen onBack={() => setScreen('home')} />;
  }

  const size = formatBytes(stored);

  return (
    <View style={styles.flex}>
      <ScrollView
        contentInsetAdjustmentBehavior="automatic"
        style={{ backgroundColor: theme.background }}
        contentContainerStyle={styles.content}
      >
        <StatusBar barStyle="default" />
        <Text
          accessibilityRole="header"
          style={[styles.title, { color: theme.ink }]}
        >
          QuickView
        </Text>
        <Text style={[styles.subtitle, { color: theme.muted }]}>
          Tap a file to download it and open the native preview.
        </Text>

        <View style={[styles.grid, { backgroundColor: theme.card }]}>
          {FILES.map((item) => (
            <FileTile
              key={item.path}
              file={item}
              busy={opening === item.path}
              disabled={opening !== null}
              onPress={(rect) => openFile(item.path, rect)}
              onMenuAction={(action) =>
                setResult('files', {
                  ok: true,
                  text: `${ACTION_DONE[action]} ${item.name}`,
                })
              }
              onMenuError={(error) => setResult('files', describeError(error))}
            />
          ))}
          <View style={styles.gridResult}>
            <ResultText result={results.files} />
          </View>
        </View>

        <Section title="In your app">
          <Row
            first
            title="Chat"
            detail="Thumbnails, uploads and pasted files"
            action="Open"
            onPress={() => setScreen('chat')}
          />
          <Row
            title="Grid"
            detail="Photos and files, with filters and a mosaic"
            action="Open"
            onPress={() => setScreen('grid')}
          />
          <Row
            title="Gallery"
            detail="Six files, with swiping between them"
            action="Open"
            result={results.gallery}
            onPress={openGallery}
          />
          <Row
            title="Pick files"
            detail="Choose any files, then swipe through them"
            action="Pick"
            result={results.pick}
            onPress={pickFiles}
          />
          <Row
            title="Document screen"
            detail="A preview embedded in the app's own screen"
            action="Open"
            onPress={() => setScreen('document')}
          />
          <Row
            title="Web page"
            detail="Opens in the phone's in-app browser"
            action="Open"
            result={results.web}
            onPress={() =>
              run('web', async () => {
                await QuickView.open({
                  uri: 'https://reactnative.dev/',
                  onClose: () =>
                    setResult('web', { ok: true, text: 'Closed the page' }),
                });
                return 'Opened';
              })
            }
          />
          <Row
            title="Clipboard"
            detail="Preview a copied file, image, text or link"
            action="Preview"
            result={results.clipboard}
            onPress={previewClipboard}
          />
        </Section>

        <Section title="Video thumbnail">
          <View style={styles.video}>
            <QuickViewThumbnail
              uri={`${SERVER}/clip.mp4`}
              thumbnail={`${SERVER}/gradient.png`}
              onClose={() =>
                setResult('video', { ok: true, text: 'Video closed' })
              }
              onError={(error) => setResult('video', describeError(error))}
            />
            <QuickViewThumbnail
              uri={`${SERVER}/clip.mp4`}
              thumbnail={`${SERVER}/gradient.png`}
              style={styles.videoSmall}
              playButtonStyle={{ backgroundColor: theme.accent }}
              accessibilityLabel="Play the restyled video"
              onError={(error) => setResult('video', describeError(error))}
            />
            <ResultText result={results.video} />
          </View>
        </Section>

        {/* These need answers that only the sample server gives. */}
        {HAS_SAMPLE_SERVER && (
          <>
            <Section title="Download">
              <View style={styles.download}>
                <View style={styles.downloadHeader}>
                  <View style={styles.flex}>
                    <Text style={[styles.downloadTitle, { color: theme.ink }]}>
                      Large text file
                    </Text>
                    <Text
                      style={[styles.downloadDetail, { color: theme.muted }]}
                    >
                      {progress?.totalBytes
                        ? `${megabytes(progress.bytesWritten)} of ${megabytes(progress.totalBytes)} MB`
                        : '2 MB, sent slowly on purpose'}
                    </Text>
                  </View>
                  {downloading ? (
                    <Button title="Cancel" onPress={() => controller.abort()} />
                  ) : (
                    <Button title="Download" onPress={downloadLargeFile} />
                  )}
                </View>
                <View
                  accessibilityRole="progressbar"
                  accessibilityValue={{
                    min: 0,
                    max: 100,
                    now: Math.round((progress?.progress ?? 0) * 100),
                  }}
                  style={[styles.track, { backgroundColor: theme.line }]}
                >
                  <View
                    style={[
                      styles.fill,
                      {
                        backgroundColor: theme.accent,
                        width: `${(progress?.progress ?? 0) * 100}%`,
                      },
                    ]}
                  />
                </View>
                <ResultText result={results.download} />
              </View>
            </Section>

            <Section title="When things go wrong">
              <Row
                first
                title="Missing file"
                detail="The server answers 404"
                action="Try"
                result={results.missing}
                onPress={() =>
                  run('missing', async () => {
                    await QuickView.open({ uri: `${SERVER}/missing.pdf` });
                    return 'Opened';
                  })
                }
              />
              <Row
                title="File over the size limit"
                detail="A 2 MB file with a 1 KB limit"
                action="Try"
                result={results.large}
                onPress={() =>
                  run('large', async () => {
                    await QuickView.download({
                      uri: `${SERVER}/slow.txt`,
                      maxSize: 1000,
                      cacheFile: false,
                    });
                    return 'Downloaded';
                  })
                }
              />
              <Row
                title="Redirect to another server"
                detail="Your headers stay with the first server"
                action="Try"
                result={results.redirect}
                onPress={() =>
                  run('redirect', async () => {
                    await QuickView.download({
                      uri: `${SERVER}/redirect`,
                      headers: { 'X-Token': 'secret' },
                      cacheFile: false,
                    });
                    return 'Downloaded. The server log shows no token on the second request.';
                  })
                }
              />
            </Section>
          </>
        )}

        <Section title="Tools">
          <Row
            first
            title="Share report.pdf"
            detail="Opens the system share sheet"
            action="Share"
            result={results.share}
            onPress={() =>
              run('share', async () => {
                const uri = await QuickView.download({
                  uri: `${SERVER}/report.pdf`,
                });
                return (await QuickView.share({ uri }))
                  ? 'Shared'
                  : 'Share sheet dismissed';
              })
            }
          />
          <Row
            title="Supported types"
            detail="Asks the system what it can preview"
            action="Check"
            result={results.types}
            onPress={checkTypes}
          />
          {types && (
            <View style={styles.types}>
              {TYPES.map((type) => (
                <Text
                  key={type}
                  accessibilityLabel={`${type}: ${types[type] ? 'yes' : 'no'}`}
                  style={[
                    styles.type,
                    {
                      color: types[type] ? theme.good : theme.muted,
                      borderColor: types[type] ? theme.good : theme.line,
                    },
                    !types[type] && styles.typeOff,
                  ]}
                >
                  {type}
                </Text>
              ))}
            </View>
          )}
          <Row
            title="Storage"
            detail={`${size.value} ${size.unit} of downloads on this device`}
            action="Open"
            onPress={() => setScreen('storage')}
          />
        </Section>
        <Text style={[styles.author, { color: theme.muted }]}>
          Made by Shubhanshu Barnwal
        </Text>
      </ScrollView>
      <ClipboardCard onPreview={previewClipboard} />
    </View>
  );
}

const styles = StyleSheet.create({
  content: {
    // iOS insets the content itself. Android draws behind the status bar.
    paddingTop:
      Platform.OS === 'android' ? (StatusBar.currentHeight ?? 0) + 16 : 16,
    paddingBottom: 40,
    paddingHorizontal: 16,
  },
  author: { marginTop: 28, fontSize: 13, textAlign: 'center' },
  title: { marginLeft: 4, fontSize: 34, fontWeight: '800' },
  subtitle: { marginTop: 4, marginLeft: 4, fontSize: 16, lineHeight: 22 },
  grid: {
    marginTop: 20,
    paddingHorizontal: 8,
    paddingTop: 8,
    borderRadius: 16,
    flexDirection: 'row',
    flexWrap: 'wrap',
  },
  video: { padding: 12, gap: 12 },
  videoSmall: { width: 160, aspectRatio: 1, borderRadius: 32 },
  gridResult: { width: '100%', minHeight: 36, paddingHorizontal: 8 },
  flex: { flex: 1 },
  download: { padding: 16 },
  downloadHeader: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  downloadTitle: { fontSize: 16, fontWeight: '600' },
  downloadDetail: {
    marginTop: 2,
    fontSize: 14,
    fontVariant: ['tabular-nums'],
  },
  track: { height: 6, marginTop: 14, borderRadius: 3, overflow: 'hidden' },
  fill: { height: '100%', borderRadius: 3 },
  types: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    paddingHorizontal: 16,
    paddingBottom: 16,
  },
  type: {
    paddingVertical: 4,
    paddingHorizontal: 10,
    borderWidth: 1,
    borderRadius: 8,
    fontSize: 13,
    fontWeight: '600',
  },
  typeOff: { textDecorationLine: 'line-through' },
});
