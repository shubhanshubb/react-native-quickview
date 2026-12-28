import {
  canPreview,
  clearCache,
  download,
  getCacheSize,
  getThumbnail,
  hasClipboardContent,
  open,
  openClipboard,
  readClipboard,
  share,
} from './api';

const QuickView = {
  open,
  canPreview,
  download,
  share,
  getThumbnail,
  hasClipboardContent,
  readClipboard,
  openClipboard,
  getCacheSize,
  clearCache,
};

export default QuickView;
export {
  QuickViewThumbnail,
  type QuickViewThumbnailProps,
} from './QuickViewThumbnail';
export { QuickViewError, type QuickViewErrorCode } from './errors';
export type {
  CanPreviewOptions,
  DownloadOptions,
  DownloadProgress,
  OpenClipboardOptions,
  OpenOptions,
  ShareOptions,
  SourceRect,
  ThumbnailOptions,
} from './types';
