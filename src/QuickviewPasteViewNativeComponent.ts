import {
  codegenNativeComponent,
  type CodegenTypes,
  type ViewProps,
} from 'react-native';

export interface NativeProps extends ViewProps {
  onFilePaste?: CodegenTypes.DirectEventHandler<
    Readonly<{
      uri: string;
      name: string;
      size: CodegenTypes.Double;
      /** Empty if it isn't known. */
      mimeType: string;
    }>
  >;
  onPasteError?: CodegenTypes.DirectEventHandler<
    Readonly<{ code: string; message: string }>
  >;
}

export default codegenNativeComponent<NativeProps>('QuickviewPasteView');
