import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import Native, { type NativeDownloadOptions } from '../NativeQuickview';
import QuickView, { QuickViewError } from '../index';

jest.mock('../NativeQuickview');

type Emitter = { emit: (event: unknown) => void; count: () => number };
const native = jest.mocked(Native);
const progressEvents = Native.onDownloadProgress as unknown as Emitter;
const indexEvents = Native.onIndexChange as unknown as Emitter;
const menuEvents = Native.onViewerMenuSelect as unknown as Emitter;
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

  describe('openGallery', () => {
    const remote = (name: string) => ({ uri: `https://example.com/${name}` });
    const flush = () => new Promise((resolve) => setImmediate(resolve));

    beforeEach(() => {
      native.openGallery.mockResolvedValue(undefined);
      native.download.mockImplementation(async (options: { url: string }) =>
        options.url.replace('https://example.com', 'file:///cache')
      );
    });

    const urls = () =>
      native.download.mock.calls.map(
        ([options]) => (options as { url: string }).url
      );
    const idOfGallery = () => native.openGallery.mock.calls[0]![0];

    it('passes on what is chosen in the viewer, and waits if it closes', async () => {
      const calls: string[] = [];
      const before = menuEvents.count();
      await QuickView.openGallery({
        files: [{ uri: '/a.png' }, { uri: '/b.png' }],
        menuPlacement: 'footer',
        menuItems: [
          { id: 'edit', title: 'Edit' },
          { id: 'comment', title: 'Comment', closesViewer: true },
        ],
        onMenuItemPress: (item, file, index) =>
          calls.push(`${item} ${file.uri} ${index}`),
        onClose: () => calls.push('closed'),
      });
      const [id, , , , thumbnails, menu] = native.openGallery.mock.calls[0]!;
      expect(thumbnails).toBe(true);
      expect(menu).toMatchObject({ footer: true });
      const select = (item: string) =>
        menuEvents.emit({ id, index: 1, item, uri: 'file:///b.png' });
      menuEvents.emit({ id: 'other', index: 0, item: 'edit', uri: '' });
      select('edit');
      select('comment');
      expect(calls).toEqual(['edit /b.png 1']);
      closeEvents.emit({ id });
      expect(calls).toEqual(['edit /b.png 1', 'closed', 'comment /b.png 1']);
      expect(menuEvents.count()).toBe(before);
    });

    it('keeps no listeners of files opened in another app', async () => {
      await QuickView.open({ uri: '/a.docx' });
      const before = closeEvents.count();
      await QuickView.open({ uri: '/b.docx' });
      expect(closeEvents.count()).toBe(before);
    });

    it('saves the file that is showing', async () => {
      native.save.mockResolvedValue(true);
      const onMenuActionComplete = jest.fn();
      await QuickView.open({ uri: '/a.png', onMenuActionComplete });
      const { id } = native.preview.mock.calls[0]![0] as { id: string };
      menuEvents.emit({
        id,
        index: 0,
        item: 'quickview:save',
        uri: 'file:///a.png',
      });
      await flush();
      expect(native.save).toHaveBeenCalledWith('file:///a.png');
      expect(onMenuActionComplete).toHaveBeenCalledWith('save');
    });

    it('opens with the first file, and downloads only the ones next to it', async () => {
      await QuickView.openGallery({
        files: ['a', 'b', 'c', 'd', 'e'].map((n) => remote(`${n}.pdf`)),
        index: 1,
      });
      expect(native.openGallery).toHaveBeenCalledWith(
        expect.any(String),
        expect.arrayContaining([
          expect.objectContaining({ uri: 'file:///cache/b.pdf' }),
        ]),
        1,
        null,
        true,
        expect.objectContaining({ footer: false })
      );
      await flush();
      expect(urls().sort()).toEqual([
        'https://example.com/a.pdf',
        'https://example.com/b.pdf',
        'https://example.com/c.pdf',
      ]);
      expect(native.setGalleryFile).toHaveBeenCalledWith(
        idOfGallery(),
        2,
        'file:///cache/c.pdf'
      );
      closeEvents.emit({ id: idOfGallery() });
    });

    it('asks for more files near the end, until there are none', async () => {
      const pages = [[remote('c.pdf'), remote('d.pdf')], []];
      const onEndReached = jest.fn(async () => pages.shift() ?? []);
      await QuickView.openGallery({
        files: [remote('a.pdf'), remote('b.pdf')],
        onEndReached,
      });
      await flush();
      const id = idOfGallery();
      expect(native.addGalleryFiles).toHaveBeenCalledTimes(1);
      expect(native.addGalleryFiles).toHaveBeenCalledWith(id, [
        expect.objectContaining({ uri: 'https://example.com/c.pdf' }),
        expect.objectContaining({ uri: 'https://example.com/d.pdf' }),
      ]);
      expect(onEndReached).toHaveBeenCalledTimes(2);

      indexEvents.emit({ id, index: 2 });
      await flush();
      expect(onEndReached).toHaveBeenCalledTimes(2);
      expect(native.setGalleryFile).toHaveBeenCalledWith(
        id,
        3,
        'file:///cache/d.pdf'
      );
      closeEvents.emit({ id });
    });

    it('reports a failed file, and tries it again on the next visit', async () => {
      const onError = jest.fn();
      const onIndexChange = jest.fn();
      native.download.mockRejectedValue({ code: 'E_HTTP', message: 'x' });
      await QuickView.openGallery({
        files: [{ uri: '/local.png' }, remote('b.pdf')],
        onError,
        onIndexChange,
      });
      await flush();
      const id = idOfGallery();
      expect(onError).toHaveBeenCalledWith(
        expect.objectContaining({ code: 'E_HTTP' }),
        1
      );
      expect(native.setGalleryFile).toHaveBeenCalledWith(id, 1, null);

      const before = native.download.mock.calls.length;
      indexEvents.emit({ id, index: 1 });
      await flush();
      expect(native.download).toHaveBeenCalledTimes(before + 1);
      expect(onIndexChange).toHaveBeenCalledTimes(1);
      expect(onIndexChange).toHaveBeenCalledWith(1);
      closeEvents.emit({ id });
    });

    it('stops downloads and listening when it is closed', async () => {
      const onClose = jest.fn();
      const onError = jest.fn();
      const listening = closeEvents.count();
      native.download.mockImplementation(
        () => new Promise((_, reject) => (rejectDownload = reject))
      );
      let rejectDownload: (error: unknown) => void = () => {};
      await QuickView.openGallery({
        files: [{ uri: '/local.png' }, remote('b.pdf')],
        onClose,
        onError,
      });
      closeEvents.emit({ id: idOfGallery() });
      expect(native.cancelDownload).toHaveBeenCalledTimes(1);
      rejectDownload({ code: 'E_CANCELLED', message: 'x' });
      await flush();
      expect(onClose).toHaveBeenCalledTimes(1);
      expect(onError).not.toHaveBeenCalled();
      expect(native.setGalleryFile).not.toHaveBeenCalled();
      expect(closeEvents.count()).toBe(listening);
    });

    it('rejects when there is no file at the index', async () => {
      await expect(QuickView.openGallery({ files: [] })).rejects.toMatchObject({
        code: 'E_INVALID_URI',
      });
      expect(native.openGallery).not.toHaveBeenCalled();
    });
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
    const before = closeEvents.count();
    native.preview.mockRejectedValue({ code: 'E_BUSY', message: 'busy' });
    await expect(
      QuickView.open({ uri: LOCAL, onClose: jest.fn() })
    ).rejects.toMatchObject({ code: 'E_BUSY' });
    expect(closeEvents.count()).toBe(before);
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

  it('picks files by default, and photos on request', async () => {
    const uri = 'file:///cache/a.bin';
    native.pick.mockResolvedValue([{ uri, name: 'a.bin', size: 3 }]);
    await expect(QuickView.pick()).resolves.toEqual([
      { uri, name: 'a.bin', size: 3, mimeType: null },
    ]);
    expect(native.pick).toHaveBeenLastCalledWith(false, false, []);

    native.pick.mockResolvedValue([]);
    await expect(
      QuickView.pick({ type: 'media', multiple: true, mimeTypes: ['image/*'] })
    ).resolves.toEqual([]);
    expect(native.pick).toHaveBeenLastCalledWith(true, true, ['image/*']);

    native.pick.mockRejectedValue({ code: 'E_BUSY', message: 'x' });
    await expect(QuickView.pick()).rejects.toBeInstanceOf(QuickViewError);
  });

  it('refuses thumbnails of remote files', async () => {
    await expect(
      QuickView.getThumbnail({ uri: REMOTE, width: 10, height: 10 })
    ).rejects.toMatchObject({ code: 'E_INVALID_URI' });
  });
});
