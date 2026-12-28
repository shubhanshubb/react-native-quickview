import type { ComponentRef, RefObject } from 'react';
import type { View } from 'react-native';
import type { SourceRect } from 'react-native-quickview';

/** Where a view is on screen, for the zoom animation. */
export function measure(
  ref: RefObject<ComponentRef<typeof View> | null>,
  borderRadius: number
): Promise<SourceRect> {
  return new Promise((resolve) => {
    ref.current?.measureInWindow((x, y, width, height) =>
      resolve({ x, y, width, height, borderRadius })
    );
  });
}
