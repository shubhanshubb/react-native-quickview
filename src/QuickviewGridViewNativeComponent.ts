import {
  codegenNativeComponent,
  type CodegenTypes,
  type ColorValue,
  type ViewProps,
} from 'react-native';

type GridFile = Readonly<{
  uri: string;
  /** Empty if there is none. */
  fileName: string;
  /** What to draw, local or remote. Empty shows the label instead. */
  image: string;
  name: string;
  detail: string;
  /** The extension, in capitals. */
  label: string;
  video: boolean;
}>;

type Header = Readonly<{ name: string; value: string }>;

type TilePressEvent = Readonly<{
  index: CodegenTypes.Int32;
  x: CodegenTypes.Double;
  y: CodegenTypes.Double;
  width: CodegenTypes.Double;
  height: CodegenTypes.Double;
}>;

type FilterEvent = Readonly<{ index: CodegenTypes.Int32 }>;

interface NativeProps extends ViewProps {
  files: ReadonlyArray<GridFile>;
  /** Labels over the grid, each at the first file of its group. */
  dates: ReadonlyArray<Readonly<{ index: CodegenTypes.Int32; title: string }>>;
  headers?: ReadonlyArray<Header>;
  /** The same as in QuickviewMenuViewNativeComponent. Empty for no menu. */
  menu: ReadonlyArray<
    Readonly<{
      id: string;
      title: string;
      icon: string;
      destructive: boolean;
      group: CodegenTypes.Int32;
    }>
  >;
  onMenuSelect?: CodegenTypes.DirectEventHandler<
    Readonly<{ index: CodegenTypes.Int32; item: string }>
  >;
  /** 'grid', 'mosaic' or 'list'. */
  arrangement: string;
  /** In all, also the ones that the filter hides. */
  fileCount: CodegenTypes.Int32;
  showScrollBar?: CodegenTypes.WithDefault<boolean, true>;
  columns?: CodegenTypes.WithDefault<CodegenTypes.Int32, 3>;
  spacing?: CodegenTypes.WithDefault<CodegenTypes.Float, 2>;
  cornerRadius?: CodegenTypes.WithDefault<CodegenTypes.Float, 0>;
  tileColor?: ColorValue;
  /** Empty hides the bar. */
  filters?: ReadonlyArray<string>;
  selectedFilter?: CodegenTypes.WithDefault<CodegenTypes.Int32, 0>;
  onTilePress?: CodegenTypes.DirectEventHandler<TilePressEvent>;
  onFilterSelect?: CodegenTypes.DirectEventHandler<FilterEvent>;
  onGridEnd?: CodegenTypes.DirectEventHandler<null>;
}

export default codegenNativeComponent<NativeProps>('QuickviewGridView');
