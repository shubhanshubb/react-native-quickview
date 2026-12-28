import {
  codegenNativeComponent,
  type CodegenTypes,
  type ViewProps,
} from 'react-native';

type FileErrorEvent = Readonly<{
  code: string;
  message: string;
}>;

interface NativeProps extends ViewProps {
  /** A local file. */
  uri: string;
  onFileLoad?: CodegenTypes.DirectEventHandler<null>;
  onFileError?: CodegenTypes.DirectEventHandler<FileErrorEvent>;
}

export default codegenNativeComponent<NativeProps>('QuickviewEmbedView');
