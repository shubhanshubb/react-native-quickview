import type { ColorValue, ViewProps } from 'react-native';

type Props = ViewProps & {
  color?: ColorValue;
};

export function QuickviewView(_props: Props): never {
  throw new Error(
    "'react-native-quickview' is only supported on native platforms."
  );
}
