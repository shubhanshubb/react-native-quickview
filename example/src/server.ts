import { NativeModules } from 'react-native';

const scriptUrl: string =
  NativeModules.SourceCode?.getConstants().scriptURL ?? '';
const metroHost = scriptUrl.match(/^https?:\/\/([^:/]+)/)?.[1];

/** False in release builds, which run without a computer. */
export const HAS_SAMPLE_SERVER = metroHost !== undefined;

// Run `yarn example samples` to start the sample server. It runs on the same
// computer as Metro. Release builds load the same files from GitHub.
export const SERVER = metroHost
  ? `http://${metroHost}:8099`
  : 'https://raw.githubusercontent.com/shubhanshubb/react-native-quickview/main/example/samples';

/** The author's own pictures. */
export const PICTURES = 'https://shubhanshubb.dev/assets';
