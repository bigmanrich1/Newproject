import { createAvatarEngine } from '../../src/renderer/src/lib/avatar-engine';

declare global {
  interface Window {
    uviAndroid: {
      avatarState(state: string, detail: string): void;
    };
  }
}

const container = document.querySelector<HTMLDivElement>('#avatar');
if (!container) throw new Error('Avatar container is missing.');

const reportState = (state: string, detail = '') => {
  window.uviAndroid.avatarState(state, detail);
};

const engine = createAvatarEngine(container, {
  ktx2TranscoderPath: new URL('./libs/basis/', document.baseURI).toString(),
  onLoadStart: () => reportState('loading'),
  onLoaded: () => reportState('ready'),
});

window.addEventListener(
  'pagehide',
  () => {
    engine.dispose();
  },
  { once: true },
);

void engine.loadModel('./default.vrm').catch((error: unknown) => {
  reportState('error', error instanceof Error ? error.message : String(error));
});
