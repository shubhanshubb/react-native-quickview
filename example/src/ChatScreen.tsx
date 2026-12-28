import { useEffect, useRef, useState, type ComponentRef } from 'react';
import {
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import QuickView, { type SourceRect } from 'react-native-quickview';
import { Attachment } from './Attachment';
import { describeError } from './describeError';
import { ScreenHeader } from './ScreenHeader';
import { SERVER } from './server';
import { useTheme } from './theme';
import { Button, ResultText, type Result } from './ui';

type Message = {
  id: number;
  mine: boolean;
  sender: string;
  time: string;
  text?: string;
  file?: { uri: string; name: string };
  /** A web page, opened when the message is tapped. */
  link?: string;
  /** From 0 to 1, while sending. */
  uploaded?: number;
};

const RECEIVED = [
  { path: 'gradient.png', text: 'New cover, what do you think?' },
  { path: 'report.pdf', text: 'And the report for Monday' },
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
  /** Pasted, but not sent yet. */
  const [pasted, setPasted] = useState<Message['file']>();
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
      for (const { path, text } of RECEIVED) {
        const uri = await QuickView.download({ uri: `${SERVER}/${path}` });
        if (!active) {
          return;
        }
        add({ mine: false, sender: 'Asha', text, file: { uri, name: path } });
      }
    };
    receive().catch((error) => active && setResult(describeError(error)));
    return () => {
      active = false;
    };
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
    const file = pasted;
    const text = draft.trim() || undefined;
    if (!text && !file) {
      return;
    }
    add({
      mine: true,
      sender: 'You',
      text,
      file,
      uploaded: file ? 0 : undefined,
    });
    setDraft('');
    setPasted(undefined);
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
        add({ mine: true, sender: 'You', text: copied, link: copied });
        return;
      }
      setPasted({ uri, name: nameOf(uri) });
    });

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
            {message.text && (
              <Text
                accessibilityRole={message.link ? 'link' : 'text'}
                onPress={
                  message.link
                    ? () => run(() => QuickView.open({ uri: message.link! }))
                    : undefined
                }
                style={[
                  styles.text,
                  { color: message.link ? theme.accent : theme.ink },
                ]}
              >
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

      {pasted && (
        <View style={[styles.pasted, { backgroundColor: theme.card }]}>
          <Attachment
            uri={pasted.uri}
            name={pasted.name}
            onPress={(sourceRect) =>
              run(() => QuickView.open({ uri: pasted.uri, sourceRect }))
            }
          />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Remove ${pasted.name}`}
            hitSlop={8}
            onPress={() => setPasted(undefined)}
            style={styles.remove}
          >
            <Text style={styles.removeText}>✕</Text>
          </Pressable>
        </View>
      )}

      <View style={[styles.composer, { backgroundColor: theme.card }]}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Paste a file"
          onPress={paste}
          style={styles.paste}
        >
          <Text style={[styles.pasteText, { color: theme.accent }]}>Paste</Text>
        </Pressable>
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
  time: { marginTop: 4, marginHorizontal: 4, fontSize: 12 },
  composer: {
    paddingTop: 10,
    paddingBottom: 34,
    paddingRight: 12,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  pasted: { flexDirection: 'row', paddingHorizontal: 16, paddingTop: 12 },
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
  removeText: { color: '#FFFFFF', fontSize: 13, fontWeight: '700' },
  paste: { minHeight: 44, paddingLeft: 16, justifyContent: 'center' },
  pasteText: { fontSize: 15, fontWeight: '600' },
  input: {
    flex: 1,
    minHeight: 44,
    paddingHorizontal: 14,
    borderRadius: 12,
    fontSize: 16,
  },
});
