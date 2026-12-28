import {
  canPreview,
  clearCache,
  download,
  getCacheSize,
  getThumbnail,
  hasClipboardContent,
  open,
  openClipboard,
  openGallery,
  pick,
  readClipboard,
  share,
} from './api';

const QuickView = {
  open,
  openGallery,
  canPreview,
  download,
  share,
  pick,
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
export { QuickViewEmbed, type QuickViewEmbedProps } from './QuickViewEmbed';
export { QuickViewError, type QuickViewErrorCode } from './errors';
export type {
  CanPreviewOptions,
  DownloadOptions,
  DownloadProgress,
  GalleryFile,
  OpenClipboardOptions,
  OpenGalleryOptions,
  OpenOptions,
  PickedFile,
  PickOptions,
  ShareOptions,
  SourceRect,
  ThumbnailOptions,
} from './types';
