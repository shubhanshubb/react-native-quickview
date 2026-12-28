import { Platform } from 'react-native';

// Run `yarn example samples` to start this server.
const HOST = Platform.OS === 'android' ? '10.0.2.2' : 'localhost';
export const SERVER = `http://${HOST}:8099`;
