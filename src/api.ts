import Native from './NativeQuickview';
import { QuickViewError, toQuickViewError } from './errors';
import type {
  CanPreviewOptions,
  DownloadOptions,
  OpenClipboardOptions,
  OpenOptions,
  ShareOptions,
  ThumbnailOptions,
} from './types';

let nextId = 0;
const createId = () => String(++nextId);

const isRemote = (uri: string) => /^https?:\/\//i.test(uri);

const cancelled = () =>
  new QuickViewError('E_CANCELLED', 'The download was cancelled.');

/** Resolves to null if `skipWebPages` is set and the link is a web page. */
async function fetchFile(
  options: DownloadOptions,
  skipWebPages: boolean
): Promise<string | null> {
  const { uri, signal, onProgress, timeout } = options;
  if (!isRemote(uri)) {
    throw new QuickViewError('E_INVALID_URI', `Not an http(s) URL: ${uri}`);
  }
  if (signal?.aborted) {
    throw cancelled();
  }

  const id = createId();
  const subscription = onProgress
    ? Native.onDownloadProgress((event) => {
        if (event.id !== id) {
          return;
        }
        const totalBytes = event.totalBytes > 0 ? event.totalBytes : null;
        onProgress({
          bytesWritten: event.bytesWritten,
          totalBytes,
          progress: totalBytes ? event.bytesWritten / totalBytes : null,
        });
      })
    : null;
  const abort = () => Native.cancelDownload(id);

  try {
    const result = Native.download({
      id,
      url: uri,
      fileName: options.fileName,
      headers: options.headers,
      timeout: timeout === undefined ? undefined : timeout / 1000,
      maxSize: options.maxSize,
      useCache: options.cacheFile ?? true,
      skipWebPages,
    });
    signal?.addEventListener('abort', abort);
    // iOS sends undefined when native resolves to nil.
    return (await result) ?? null;
  } catch (error) {
    throw toQuickViewError(error);
  } finally {
    signal?.removeEventListener('abort', abort);
    subscription?.remove();
  }
}

/** Downloads a remote file and returns the file:// URI of the local copy. */
export async function download(options: DownloadOptions): Promise<string> {
  // Only null when web pages are skipped.
  return (await fetchFile(options, false)) as string;
}

/**
 * Opens a preview. Resolves once it is on screen. Links to web pages open in
 * the system's in-app browser.
 */
export async function open(options: OpenOptions): Promise<void> {
  const { uri, fileName, onClose, onDownloadProgress, downloadOptions } =
    options;
  const localUri = isRemote(uri)
    ? await fetchFile(
        {
          ...downloadOptions,
          uri,
          fileName,
          onProgress: onDownloadProgress,
        },
        true
      )
    : uri;

  // The abort may land after the download finished but before we present.
  if (downloadOptions?.signal?.aborted) {
    throw cancelled();
  }

  const id = createId();
  const subscription = onClose
    ? Native.onClose((event) => {
        if (event.id === id) {
          subscription?.remove();
          onClose();
        }
      })
    : null;

  const externalApp = options.externalApp ?? 'ask';
  try {
    if (localUri === null) {
      await Native.openWebPage({ id, url: uri, externalApp });
    } else {
      await Native.preview({
        id,
        uri: localUri,
        title: options.title ?? fileName,
        subtitle: options.subtitle,
        caption: options.caption,
        externalApp,
        sourceRect: options.sourceRect,
      });
    }
  } catch (error) {
    subscription?.remove();
    throw toQuickViewError(error);
  }
}

/** Whether this file type can be previewed inside the app. */
export async function canPreview(options: CanPreviewOptions): Promise<boolean> {
  try {
    return await Native.canPreview(options.uri, options.mimeType ?? null);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Opens the share sheet. Resolves to false if the user dismissed it. */
export async function share(options: ShareOptions): Promise<boolean> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'share() needs a local file. Call download() first.'
    );
  }
  try {
    return await Native.share(options.uri);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Creates a small image of a file and returns its file:// URI. Rejects with
 * E_UNSUPPORTED for files that have none, so show an icon for those.
 */
export async function getThumbnail(options: ThumbnailOptions): Promise<string> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'getThumbnail() needs a local file. Call download() first.'
    );
  }
  try {
    return await Native.getThumbnail(
      options.uri,
      options.width,
      options.height
    );
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Whether something was copied. Doesn't read it, so no permission prompt. */
export async function hasClipboardContent(): Promise<boolean> {
  try {
    return await Native.hasClipboardContent();
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Returns what was copied: an http(s) link as it is, or a file:// URI for a
 * file, image or text. Resolves to null if there is nothing usable.
 *
 * Call this only when the user asks for it. iOS may ask them for permission,
 * and Android tells them the clipboard was read.
 */
export async function readClipboard(): Promise<string | null> {
  try {
    // iOS sends undefined when native resolves to nil.
    return (await Native.readClipboard()) ?? null;
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Previews what was copied. Resolves to false if there is nothing to show. */
export async function openClipboard(
  options: OpenClipboardOptions = {}
): Promise<boolean> {
  const uri = await readClipboard();
  if (uri === null) {
    return false;
  }
  await open({ ...options, uri });
  return true;
}

/** Bytes on the device that clearCache() would free. */
export async function getCacheSize(): Promise<number> {
  try {
    return await Native.getCacheSize();
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Deletes everything this library has downloaded, pasted or generated from the
 * device. Files that belong to your app or the user are never touched.
 */
export async function clearCache(): Promise<void> {
  try {
    await Native.clearCache();
  } catch (error) {
    throw toQuickViewError(error);
  }
}
