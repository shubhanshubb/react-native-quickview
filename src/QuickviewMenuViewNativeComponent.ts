import {
  codegenNativeComponent,
  type CodegenTypes,
  type ViewProps,
} from 'react-native';

type MenuEntry = Readonly<{
  id: string;
  title: string;
  /** An SF Symbol, for iOS. Empty if there is none. */
  icon: string;
  destructive: boolean;
  /** Entries of different groups have a line between them. */
  group: CodegenTypes.Int32;
}>;

export interface NativeProps extends ViewProps {
  menu: ReadonlyArray<MenuEntry>;
  onMenuSelect?: CodegenTypes.DirectEventHandler<Readonly<{ item: string }>>;
}

export default codegenNativeComponent<NativeProps>('QuickviewMenuView');
