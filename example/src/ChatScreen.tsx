import { useEffect, useRef, useState, type ComponentRef } from 'react';
import {
  Keyboard,
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import QuickView, {
  QuickViewCollage,
  QuickViewLink,
  QuickViewMenu,
  QuickViewPaste,
  type SourceRect,
} from 'react-native-quickview';
import { Attachment } from './Attachment';
import { describeError } from './describeError';
import { ScreenHeader } from './ScreenHeader';
import { PICTURES, SERVER } from './server';
import { useTheme } from './theme';
import { Button, ResultText, type Result } from './ui';

const ADD_MENU = [
  { id: 'paste', title: 'Paste', icon: 'doc.on.clipboard' },
  { id: 'file', title: 'Files', icon: 'folder' },
  { id: 'media', title: 'Photos and videos', icon: 'photo.on.rectangle' },
];

type Attached = { uri: string; name: string };

type Message = {
  id: number;
  mine: boolean;
  sender: string;
  time: string;
  text?: string;
  file?: Attached;
  photos?: { uri: string }[];
  /** From 0 to 1, while sending. */
  uploaded?: number;
};

const RECEIVED = [
  {
    uri: `${PICTURES}/quickview-card.webp`,
    text: 'New cover, what do you think?',
  },
  { uri: `${SERVER}/report.pdf`, text: 'And the report for Monday' },
];

const PHOTO_MENU = [
  { id: 'edit', title: 'Edit', icon: 'pencil' },
  { id: 'update', title: 'Update', icon: 'arrow.triangle.2.circlepath' },
  { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
];

const PHOTOS = [
  { uri: `${PICTURES}/SB_Avatar.png` },
  { uri: `${PICTURES}/quickview-card.webp` },
  { uri: `${SERVER}/clip.mp4` },
  ...[1016, 1018, 1020, 1024].map((id) => ({
    uri: `https://picsum.photos/id/${id}/1200/900.jpg`,
    thumbnail: `https://picsum.photos/id/${id}/400/400.jpg`,
  })),
];

const nameOf = (uri: string) =>
  decodeURIComponent(uri.split('/').pop() ?? 'File');

const now = () =>
  new Date().toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });

export function ChatScreen({ onBack }: { onBack: () => void }) {
  const theme = useTheme();
  const [messages, setMessages] = useState<Message[]>([]);
  const [draft, setDraft] = useState('');
  const [result, setResult] = useState<Result>();
  /** Picked or pasted, but not sent yet. */
  const [attached, setAttached] = useState<Attached[]>([]);
  const attachAll = (files: Attached[]) =>
    setAttached((current) => [...current, ...files]);
  const nextId = useRef(0);
  const scroll = useRef<ComponentRef<typeof ScrollView>>(null);

  const add = (message: Omit<Message, 'id' | 'time'>) =>
    setMessages((all) => [
      ...all,
      { ...message, id: nextId.current++, time: now() },
    ]);

  const run = async (action: () => Promise<void>) => {
    setResult(undefined);
    try {
      await action();
    } catch (error) {
      setResult(describeError(error));
    }
  };

  useEffect(() => {
    let active = true;
    const receive = async () => {
      for (const { uri: remote, text } of RECEIVED) {
        const uri = await QuickView.download({ uri: remote });
        if (!active) {
          return;
        }
        add({
          mine: false,
          sender: 'Asha',
          text,
          file: { uri, name: nameOf(uri) },
        });
      }
    };
    add({
      mine: false,
      sender: 'Asha',
      text: 'Photos from the weekend',
      photos: PHOTOS,
    });
    add({ mine: true, sender: 'You', photos: PHOTOS.slice(3, 5) });
    receive().catch((error) => active && setResult(describeError(error)));
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    const subscription = Keyboard.addListener('keyboardDidShow', () =>
      scroll.current?.scrollToEnd()
    );
    return () => subscription.remove();
  }, []);

  // Stands in for a real upload.
  const uploading = messages.some((m) => (m.uploaded ?? 1) < 1);
  useEffect(() => {
    if (!uploading) {
      return;
    }
    const timer = setInterval(
      () =>
        setMessages((all) =>
          all.map((m) =>
            m.uploaded === undefined
              ? m
              : { ...m, uploaded: Math.min(m.uploaded + 0.08, 1) }
          )
        ),
      120
    );
    return () => clearInterval(timer);
  }, [uploading]);

  const send = () => {
    const text = draft.trim() || undefined;
    if (!text && attached.length === 0) {
      return;
    }
    add({
      mine: true,
      sender: 'You',
      text,
      // Several go in one collage.
      file: attached.length === 1 ? attached[0] : undefined,
      photos: attached.length > 1 ? attached : undefined,
      uploaded: attached.length > 0 ? 0 : undefined,
    });
    setDraft('');
    setAttached([]);
  };

  const paste = () =>
    run(async () => {
      const copied = await QuickView.readClipboard();
      if (!copied) {
        setResult({ ok: false, text: 'Nothing to paste' });
        return;
      }
      const isLink = copied.startsWith('http');
      const uri = isLink ? await QuickView.download({ uri: copied }) : copied;
      if (isLink && /\.html?$/i.test(uri)) {
        add({ mine: true, sender: 'You', text: copied });
        return;
      }
      attachAll([{ uri, name: nameOf(uri) }]);
    });

  const attach = (type: 'file' | 'media') =>
    run(async () => attachAll(await QuickView.pick({ type, multiple: true })));

  const addFrom = (source: string) =>
    source === 'paste'
      ? paste()
      : attach(source === 'media' ? 'media' : 'file');

  const openFile = (message: Message, sourceRect: SourceRect) =>
    run(() =>
      QuickView.open({
        uri: message.file!.uri,
        title: message.file!.name,
        subtitle: `${message.sender}, ${message.time}`,
        caption: message.text,
        sourceRect,
      })
    );

  return (
    <KeyboardAvoidingView
      behavior="padding"
      style={[styles.screen, { backgroundColor: theme.background }]}
    >
      <ScreenHeader title="Asha" onBack={onBack} />

      <ScrollView
        ref={scroll}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={styles.messages}
        onContentSizeChange={() => scroll.current?.scrollToEnd()}
        onLayout={() => scroll.current?.scrollToEnd()}
      >
        {messages.map((message) => (
          <View
            key={message.id}
            style={[
              styles.bubble,
              { backgroundColor: theme.card },
              message.mine && styles.mine,
            ]}
          >
            {message.file && (
              <Attachment
                uri={message.file.uri}
                name={message.file.name}
                uploaded={message.uploaded}
                onPress={(rect) => openFile(message, rect)}
              />
            )}
            {message.photos && (
              <QuickViewCollage
                files={message.photos}
                menuItems={PHOTO_MENU}
                onMenuItemPress={(id, _, index) =>
                  setResult({ ok: true, text: `${id}: photo ${index + 1}` })
                }
                style={styles.collage}
                onError={(error) => setResult(describeError(error))}
              />
            )}
            {message.photos && (message.uploaded ?? 1) < 1 && (
              <Text style={[styles.time, { color: theme.muted }]}>
                Sending {Math.round(message.uploaded! * 100)}%
              </Text>
            )}
            <QuickViewLink text={message.text} style={styles.link} />
            {message.text && (
              <Text style={[styles.text, { color: theme.ink }]}>
                {message.text}
              </Text>
            )}
            <Text style={[styles.time, { color: theme.muted }]}>
              {message.time}
            </Text>
          </View>
        ))}
        <ResultText result={result} />
      </ScrollView>

      {attached.length > 0 && (
        <View style={[styles.attached, { backgroundColor: theme.card }]}>
          {attached.length > 1 ? (
            <QuickViewCollage
              files={attached}
              style={styles.preview}
              onError={(error) => setResult(describeError(error))}
            />
          ) : (
            <Attachment
              uri={attached[0]!.uri}
              name={attached[0]!.name}
              onPress={(sourceRect) =>
                run(() => QuickView.open({ uri: attached[0]!.uri, sourceRect }))
              }
            />
          )}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              attached.length > 1
                ? `Remove ${attached.length} files`
                : `Remove ${attached[0]!.name}`
            }
            hitSlop={8}
            onPress={() => setAttached([])}
            style={[styles.remove, attached.length > 1 && styles.beside]}
          >
            <Text style={styles.removeText}>✕</Text>
          </Pressable>
        </View>
      )}

      <View style={[styles.composer, { backgroundColor: theme.card }]}>
        <QuickViewMenu
          openOn="press"
          menuItems={ADD_MENU}
          onMenuItemPress={addFrom}
          style={styles.add}
        >
          <Text style={[styles.addText, { color: theme.accent }]}>Add</Text>
        </QuickViewMenu>
        <QuickViewPaste
          onPaste={(file) => attachAll([file])}
          style={styles.inputBox}
        >
          <TextInput
            value={draft}
            onChangeText={setDraft}
            placeholder="Message"
            placeholderTextColor={theme.muted}
            style={[
              styles.input,
              { color: theme.ink, backgroundColor: theme.background },
            ]}
          />
        </QuickViewPaste>
        <Button title="Send" onPress={send} />
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  messages: { padding: 16, gap: 10 },
  bubble: {
    maxWidth: '85%',
    alignSelf: 'flex-start',
    padding: 8,
    borderRadius: 20,
  },
  mine: { alignSelf: 'flex-end' },
  text: {
    maxWidth: 220,
    marginTop: 6,
    marginHorizontal: 4,
    fontSize: 16,
    lineHeight: 22,
  },
  link: { width: 240 },
  collage: { width: 240 },
  preview: { width: 160 },
  time: { marginTop: 4, marginHorizontal: 4, fontSize: 12 },
  composer: {
    paddingTop: 10,
    paddingBottom: 34,
    paddingRight: 12,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  attached: { flexDirection: 'row', paddingHorizontal: 16, paddingTop: 12 },
  // Sits over the corner of the thumbnail.
  remove: {
    width: 28,
    height: 28,
    marginLeft: -36,
    marginTop: 8,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(0, 0, 0, 0.65)',
  },
  beside: { marginLeft: 8, marginTop: 0 },
  removeText: { color: '#FFFFFF', fontSize: 13, fontWeight: '700' },
  add: { minHeight: 44, paddingLeft: 16, justifyContent: 'center' },
  addText: { fontSize: 15, fontWeight: '600' },
  inputBox: { flex: 1 },
  input: {
    minHeight: 44,
    paddingHorizontal: 14,
    borderRadius: 12,
    fontSize: 16,
  },
});
