import type { ReactNode } from 'react';
import type { StyleProp, ViewStyle } from 'react-native';
import { toQuickViewError, type QuickViewError } from './errors';
import NativePasteView from './QuickviewPasteViewNativeComponent';
import { showError } from './toast';
import type { PickedFile } from './types';

export type QuickViewPasteProps = {
  /** Called once for each pasted file. Text goes into the text box as usual. */
  onPaste: (file: PickedFile) => void;
  /** Shows a short message if something fails. Default: true. */
  showErrors?: boolean;
  onError?: (error: QuickViewError) => void;
  style?: StyleProp<ViewStyle>;
  /** A TextInput, or something that contains one. */
  children: ReactNode;
};

/** Lets people paste photos and files into the TextInput inside it. */
export function QuickViewPaste({
  onPaste,
  showErrors = true,
  onError,
  style,
  children,
}: QuickViewPasteProps) {
  return (
    <NativePasteView
      style={style}
      onFilePaste={({ nativeEvent: { uri, name, size, mimeType } }) =>
        onPaste({ uri, name, size, mimeType: mimeType || null })
      }
      onPasteError={({ nativeEvent: { code, message } }) => {
        const error = toQuickViewError(
          Object.assign(new Error(message), { code })
        );
        if (showErrors) {
          showError(error);
        }
        onError?.(error);
      }}
    >
      {children}
    </NativePasteView>
  );
}
