import { NativeModules } from 'react-native';

// Run `yarn example samples` to start this server. It runs on the same computer
// as Metro, so reuse Metro's address. That also works on a real phone.
const scriptUrl: string =
  NativeModules.SourceCode?.getConstants().scriptURL ?? '';
const HOST = scriptUrl.match(/^https?:\/\/([^:/]+)/)?.[1] ?? 'localhost';
export const SERVER = `http://${HOST}:8099`;
