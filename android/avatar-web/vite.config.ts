import { cpSync, mkdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';

const avatarRoot = fileURLToPath(new URL('.', import.meta.url));
const repositoryRoot = resolve(avatarRoot, '../..');
const outputDirectory = resolve(avatarRoot, '../app/build/generated/avatar-web/avatar');
const basisDirectory = resolve(
  repositoryRoot,
  'node_modules/three/examples/jsm/libs/basis',
);

export default defineConfig({
  root: avatarRoot,
  build: {
    lib: {
      entry: resolve(avatarRoot, 'main.ts'),
      formats: ['es'],
      fileName: () => 'avatar.js',
    },
    outDir: outputDirectory,
    emptyOutDir: true,
    target: 'es2020',
    rollupOptions: {
      output: { inlineDynamicImports: true },
    },
  },
  plugins: [
    {
      name: 'copy-basis-transcoder',
      closeBundle() {
        const destination = resolve(outputDirectory, 'libs/basis');
        mkdirSync(destination, { recursive: true });
        for (const name of ['basis_transcoder.js', 'basis_transcoder.wasm']) {
          cpSync(resolve(basisDirectory, name), resolve(destination, name));
        }
      },
    },
  ],
});
