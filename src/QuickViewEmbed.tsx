import { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  StyleSheet,
  View,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import { fetchFile, isRemote } from './api';
import { QuickViewError, toQuickViewError } from './errors';
import NativeEmbedView from './QuickviewEmbedViewNativeComponent';
import type { OpenGalleryOptions, OpenOptions } from './types';

export type QuickViewEmbedProps = Pick<
  OpenOptions,
  'uri' | 'fileName' | 'onDownloadProgress'
> &
  Pick<OpenGalleryOptions, 'downloadOptions'> & {
    /** Needs a size, such as `flex: 1` or a height. */
    style?: StyleProp<ViewStyle>;
    /**
     * Called when the file is on screen. On iOS that is when it is handed to
     * QuickLook, which doesn't report when it has finished drawing.
     */
    onLoad?: () => void;
    /** Called if the file can't be downloaded or shown. */
    onError?: (error: QuickViewError) => void;
  };

/**
 * Shows a file inside your own screen. Never opens another app or the
 * browser; call open() from onError if you want that.
 */
export function QuickViewEmbed({
  uri,
  fileName,
  downloadOptions,
  onDownloadProgress,
  style,
  onLoad,
  onError,
}: QuickViewEmbedProps) {
  const [downloaded, setDownloaded] = useState<{ key: string; uri: string }>();
  const [failed, setFailed] = useState<string>();
  const latest = useRef({ downloadOptions, onDownloadProgress, onError });
  useEffect(() => {
    latest.current = { downloadOptions, onDownloadProgress, onError };
  });

  const remote = isRemote(uri);
  const key = `${uri}\n${fileName ?? ''}`;
  // Ignores a file that was downloaded for an earlier uri.
  const file = remote
    ? downloaded?.key === key
      ? downloaded.uri
      : undefined
    : uri;

  useEffect(() => {
    if (!remote) {
      return;
    }
    const controller = new AbortController();
    const { signal } = controller;
    fetchFile(
      {
        ...latest.current.downloadOptions,
        uri,
        fileName,
        signal,
        onProgress: (progress) =>
          signal.aborted || latest.current.onDownloadProgress?.(progress),
      },
      true
    )
      .then((result) => {
        if (result === null) {
          throw new QuickViewError('E_UNSUPPORTED', `${uri} is a web page.`);
        }
        if (!signal.aborted) {
          setFailed(undefined);
          setDownloaded({ key, uri: result });
        }
      })
      .catch((error) => {
        if (!signal.aborted) {
          setFailed(key);
          latest.current.onError?.(toQuickViewError(error));
        }
      });
    return () => controller.abort();
  }, [remote, uri, fileName, key]);

  return (
    <View style={[styles.box, style]}>
      {file !== undefined ? (
        <NativeEmbedView
          uri={file}
          style={StyleSheet.absoluteFill}
          onFileLoad={() => onLoad?.()}
          onFileError={({ nativeEvent }) =>
            onError?.(toQuickViewError(nativeEvent))
          }
        />
      ) : (
        failed !== key && <ActivityIndicator />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { overflow: 'hidden', justifyContent: 'center' },
});
