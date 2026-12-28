import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import Native, { type NativeDownloadOptions } from '../NativeQuickview';
import QuickView, { QuickViewError } from '../index';

jest.mock('../NativeQuickview');

type Emitter = { emit: (event: unknown) => void; count: () => number };
const native = jest.mocked(Native);
const progressEvents = Native.onDownloadProgress as unknown as Emitter;
const closeEvents = Native.onClose as unknown as Emitter;

const REMOTE = 'https://example.com/a.pdf';
const LOCAL = 'file:///cache/a.pdf';

beforeEach(() => {
  jest.resetAllMocks();
  native.preview.mockResolvedValue(undefined);
  native.download.mockResolvedValue(LOCAL);
});

describe('download', () => {
  it('converts the timeout to seconds and uses the cache by default', async () => {
    await QuickView.download({ uri: REMOTE, timeout: 1500 });
    expect(native.download).toHaveBeenCalledWith(
      expect.objectContaining({ url: REMOTE, timeout: 1.5, useCache: true })
    );
  });

  it('reports progress for its own download only', async () => {
    const onProgress = jest.fn();
    native.download.mockImplementation(
      async ({ id }: NativeDownloadOptions) => {
        progressEvents.emit({ id: 'other', bytesWritten: 9, totalBytes: 10 });
        progressEvents.emit({ id, bytesWritten: 5, totalBytes: 10 });
        progressEvents.emit({ id, bytesWritten: 6, totalBytes: -1 });
        return LOCAL;
      }
    );
    await QuickView.download({ uri: REMOTE, onProgress });
    expect(onProgress.mock.calls).toEqual([
      [{ bytesWritten: 5, totalBytes: 10, progress: 0.5 }],
      [{ bytesWritten: 6, totalBytes: null, progress: null }],
    ]);
    expect(progressEvents.count()).toBe(0);
  });

  it('cancels the native download when aborted', async () => {
    const controller = new AbortController();
    let id = '';
    native.download.mockImplementation((options: NativeDownloadOptions) => {
      id = options.id;
      return new Promise((_, reject) => {
        native.cancelDownload.mockImplementation(() =>
          reject({ code: 'E_CANCELLED', message: 'stop' })
        );
      });
    });
    const result = QuickView.download({
      uri: REMOTE,
      signal: controller.signal,
    });
    controller.abort();
    await expect(result).rejects.toMatchObject({ code: 'E_CANCELLED' });
    expect(native.cancelDownload).toHaveBeenCalledWith(id);
  });

  it('does not start when already aborted or given a local file', async () => {
    const controller = new AbortController();
    controller.abort();
    const { signal } = controller;
    await expect(
      QuickView.download({ uri: REMOTE, signal })
    ).rejects.toMatchObject({ code: 'E_CANCELLED' });
    await expect(QuickView.download({ uri: LOCAL })).rejects.toMatchObject({
      code: 'E_INVALID_URI',
    });
    expect(native.download).not.toHaveBeenCalled();
  });

  it('cleans up and wraps the error on failure', async () => {
    native.download.mockRejectedValue({ code: 'E_HTTP', message: '404' });
    const error = await QuickView.download({
      uri: REMOTE,
      onProgress: jest.fn(),
    }).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(QuickViewError);
    expect(error).toMatchObject({ code: 'E_HTTP', message: '404' });
    expect(progressEvents.count()).toBe(0);
  });
});

describe('open', () => {
  it('previews a local file without downloading', async () => {
    await QuickView.open({ uri: LOCAL, fileName: 'A.pdf' });
    expect(native.download).not.toHaveBeenCalled();
    expect(native.preview).toHaveBeenCalledWith(
      expect.objectContaining({ uri: LOCAL, title: 'A.pdf' })
    );
  });

  it('passes a content:// URI from a picker to native as it is', async () => {
    const uri = 'content://com.example.documents/document/1';
    await QuickView.open({ uri });
    await QuickView.share({ uri });
    await QuickView.getThumbnail({ uri, width: 10, height: 10 });
    expect(native.download).not.toHaveBeenCalled();
    expect(native.preview).toHaveBeenCalledWith(
      expect.objectContaining({ uri })
    );
    expect(native.share).toHaveBeenCalledWith(uri);
    expect(native.getThumbnail).toHaveBeenCalledWith(uri, 10, 10);
  });

  it('downloads a remote file and previews the local copy', async () => {
    await QuickView.open({ uri: REMOTE });
    expect(native.preview).toHaveBeenCalledWith(
      expect.objectContaining({ uri: LOCAL, title: undefined })
    );
  });

  it('does not preview if aborted just as the download finished', async () => {
    const controller = new AbortController();
    native.download.mockImplementation(async () => {
      controller.abort();
      return LOCAL;
    });
    await expect(
      QuickView.open({
        uri: REMOTE,
        downloadOptions: { signal: controller.signal },
      })
    ).rejects.toMatchObject({ code: 'E_CANCELLED' });
    expect(native.preview).not.toHaveBeenCalled();
  });

  it('calls onClose once, for its own preview', async () => {
    const onClose = jest.fn();
    await QuickView.open({ uri: LOCAL, onClose });
    const id = native.preview.mock.calls[0]?.[0].id;
    closeEvents.emit({ id: 'other' });
    expect(onClose).not.toHaveBeenCalled();
    closeEvents.emit({ id });
    closeEvents.emit({ id });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('drops the close listener when the preview fails', async () => {
    native.preview.mockRejectedValue({ code: 'E_BUSY', message: 'busy' });
    await expect(
      QuickView.open({ uri: LOCAL, onClose: jest.fn() })
    ).rejects.toMatchObject({ code: 'E_BUSY' });
    expect(closeEvents.count()).toBe(0);
  });
});

describe('share and errors', () => {
  it('refuses to share a remote file', async () => {
    await expect(QuickView.share({ uri: REMOTE })).rejects.toMatchObject({
      code: 'E_INVALID_URI',
    });
  });

  it('maps unrecognised native errors to E_UNKNOWN', async () => {
    native.clearCache.mockRejectedValue({ code: 'EWHAT', message: 'x' });
    await expect(QuickView.clearCache()).rejects.toMatchObject({
      code: 'E_UNKNOWN',
    });
  });
});

describe('chat and clipboard', () => {
  it('passes the chat options on and asks before leaving the app', async () => {
    const sourceRect = { x: 1, y: 2, width: 3, height: 4 };
    await QuickView.open({
      uri: LOCAL,
      fileName: 'a.pdf',
      title: 'Invoice',
      caption: 'Here you go',
      sourceRect,
    });
    expect(native.preview).toHaveBeenCalledWith(
      expect.objectContaining({
        title: 'Invoice',
        caption: 'Here you go',
        externalApp: 'ask',
        sourceRect,
      })
    );
  });

  it('downloads a copied link before previewing it', async () => {
    native.readClipboard.mockResolvedValue(REMOTE);
    expect(await QuickView.openClipboard()).toBe(true);
    expect(native.download).toHaveBeenCalledWith(
      expect.objectContaining({ url: REMOTE })
    );
    expect(native.preview).toHaveBeenCalledWith(
      expect.objectContaining({ uri: LOCAL })
    );
  });

  it.each([null, undefined])(
    'opens web pages in the browser (%s)',
    async (nothing) => {
      const onClose = jest.fn();
      native.readClipboard.mockResolvedValue('https://example.com/');
      native.download.mockResolvedValue(nothing as null);
      expect(await QuickView.openClipboard({ onClose })).toBe(true);
      expect(native.download).toHaveBeenCalledWith(
        expect.objectContaining({ skipWebPages: true })
      );
      expect(native.preview).not.toHaveBeenCalled();
      const options = native.openWebPage.mock.calls[0]![0];
      expect(options).toMatchObject({
        url: 'https://example.com/',
        externalApp: 'ask',
      });
      closeEvents.emit({ id: options.id });
      expect(onClose).toHaveBeenCalledTimes(1);
    }
  );

  it('keeps web pages as files in download()', async () => {
    await QuickView.download({ uri: 'https://example.com/' });
    expect(native.download).toHaveBeenCalledWith(
      expect.objectContaining({ skipWebPages: false })
    );
  });

  it.each([null, undefined])(
    'does nothing when the clipboard is empty (%s)',
    async (nothing) => {
      native.readClipboard.mockResolvedValue(nothing as null);
      expect(await QuickView.openClipboard()).toBe(false);
      expect(native.preview).not.toHaveBeenCalled();
    }
  );

  it('reports the cache size and turns native errors into QuickViewError', async () => {
    native.getCacheSize.mockResolvedValue(2048);
    expect(await QuickView.getCacheSize()).toBe(2048);
    native.clearCache.mockRejectedValue({ code: 'E_IO', message: 'busy' });
    await expect(QuickView.clearCache()).rejects.toBeInstanceOf(QuickViewError);
  });

  it('refuses thumbnails of remote files', async () => {
    await expect(
      QuickView.getThumbnail({ uri: REMOTE, width: 10, height: 10 })
    ).rejects.toMatchObject({ code: 'E_INVALID_URI' });
  });
});
