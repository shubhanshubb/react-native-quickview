import { jest } from '@jest/globals';

type Handler = (event: unknown) => void;

function createEmitter() {
  const handlers = new Set<Handler>();
  const subscribe = (handler: Handler) => {
    handlers.add(handler);
    return { remove: () => handlers.delete(handler) };
  };
  return Object.assign(subscribe, {
    emit: (event: unknown) => [...handlers].forEach((h) => h(event)),
    count: () => handlers.size,
  });
}

export default {
  preview: jest.fn(),
  openGallery: jest.fn(),
  addGalleryFiles: jest.fn(),
  setGalleryFile: jest.fn(),
  openWebPage: jest.fn(),
  canPreview: jest.fn(),
  download: jest.fn(),
  cancelDownload: jest.fn(),
  share: jest.fn(),
  save: jest.fn(),
  copy: jest.fn(),
  unzip: jest.fn(),
  askPassword: jest.fn(),
  showToast: jest.fn(),
  clearCache: jest.fn(),
  getCacheSize: jest.fn(),
  hasClipboardContent: jest.fn(),
  readClipboard: jest.fn(),
  pick: jest.fn(),
  getThumbnail: jest.fn(),
  onDownloadProgress: createEmitter(),
  onIndexChange: createEmitter(),
  onViewerMenuSelect: createEmitter(),
  onClose: createEmitter(),
};
