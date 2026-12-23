import { createHash } from 'node:crypto';
import { createReadStream, cpSync, existsSync, mkdirSync, readFileSync, statSync } from 'node:fs';
import { createRequire } from 'node:module';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { checkPrivacyChannel } from './src/privacyChannel';

/**
 * MediaPipe Tasks Vision servido desde el propio origen (P4: la CSP del portal no admite CDN de terceros).
 * - El paquete npm @mediapipe/tasks-vision (versión fija en package.json) aporta vision_bundle.mjs y wasm/: se copian al
 *   build en /assets/mediapipe/tasks-vision-<versión>/ y, en desarrollo, se sirven desde node_modules.
 * - El modelo efficientdet_lite0 (float16, versión 1) está en public/assets/mediapipe/models/... Se descargó de
 *   https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/float16/1/efficientdet_lite0.tflite
 *   (Apache-2.0) y el build comprueba su SHA-256 para que no se cambie sin querer.
 * La versión va en la ruta: nginx sirve /assets/ con caché inmutable de un año.
 */
const require = createRequire(import.meta.url);
const appDir = path.dirname(fileURLToPath(import.meta.url));
const MEDIAPIPE_DIR = path.dirname(require.resolve('@mediapipe/tasks-vision'));
const MEDIAPIPE_VERSION = (JSON.parse(readFileSync(path.join(MEDIAPIPE_DIR, 'package.json'), 'utf8')) as { version: string })
  .version;
const MEDIAPIPE_PUBLIC_PATH = `/assets/mediapipe/tasks-vision-${MEDIAPIPE_VERSION}`;
const MEDIAPIPE_FILES = [
  'vision_bundle.mjs',
  'wasm/vision_wasm_internal.js',
  'wasm/vision_wasm_internal.wasm',
  'wasm/vision_wasm_nosimd_internal.js',
  'wasm/vision_wasm_nosimd_internal.wasm',
];
const MEDIAPIPE_MODEL = {
  file: 'public/assets/mediapipe/models/efficientdet_lite0/float16/1/efficientdet_lite0.tflite',
  sha256: '4b59100025bea1235a84c1038879a6cccc9f6c49f5e41144e91e74d99e780993',
};

function contentType(file: string): string {
  if (file.endsWith('.wasm')) return 'application/wasm';
  return 'text/javascript; charset=utf-8';
}

function mediaPipeSelfHosted(): Plugin {
  let outDir = '';
  return {
    name: 'motoria-mediapipe-self-hosted',
    configResolved(config) {
      outDir = path.resolve(config.root, config.build.outDir);
    },
    buildStart() {
      const model = path.join(appDir, MEDIAPIPE_MODEL.file);
      const digest = createHash('sha256').update(readFileSync(model)).digest('hex');
      if (digest !== MEDIAPIPE_MODEL.sha256) {
        this.error(`El modelo de MediaPipe ${MEDIAPIPE_MODEL.file} no coincide con su SHA-256 (${digest}).`);
      }
      // src/config.ts apunta por defecto a la ruta con la versión instalada: si se actualiza el paquete, hay que
      // cambiarla allí también.
      if (!readFileSync(path.join(appDir, 'src/config.ts'), 'utf8').includes(`'${MEDIAPIPE_PUBLIC_PATH}'`)) {
        this.error(`src/config.ts debe usar '${MEDIAPIPE_PUBLIC_PATH}' (versión de @mediapipe/tasks-vision instalada).`);
      }
    },
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const url = (req.url ?? '').split('?')[0];
        if (!url.startsWith(MEDIAPIPE_PUBLIC_PATH + '/')) return next();
        const relative = url.slice(MEDIAPIPE_PUBLIC_PATH.length + 1);
        if (!MEDIAPIPE_FILES.includes(relative)) return next();
        const file = path.join(MEDIAPIPE_DIR, relative);
        res.setHeader('Content-Type', contentType(file));
        res.setHeader('Content-Length', statSync(file).size);
        createReadStream(file).pipe(res);
      });
    },
    closeBundle() {
      if (!existsSync(outDir)) return;
      for (const relative of MEDIAPIPE_FILES) {
        const target = path.join(outDir, MEDIAPIPE_PUBLIC_PATH, relative);
        mkdirSync(path.dirname(target), { recursive: true });
        cpSync(path.join(MEDIAPIPE_DIR, relative), target);
      }
    },
  };
}

/**
 * Canal para pedir la eliminación de datos (/eliminar-mis-datos): hace falta VITE_MOTORIA_PRIVACY_EMAIL o
 * VITE_MOTORIA_WHATSAPP válidos. Con MOTORIA_REQUIRE_PRIVACY_CHANNEL=true (lo pone frontend/Dockerfile: es la imagen
 * que se despliega) el build falla si no hay ninguno; en los demás builds (desarrollo, CI) avisa.
 */
function privacyChannelRequired(): Plugin {
  let env: Record<string, string> = {};
  let building = false;
  return {
    name: 'motoria-privacy-channel',
    configResolved(config) {
      building = config.command === 'build';
      env = loadEnv(config.mode, config.envDir || appDir, 'VITE_');
    },
    buildStart() {
      if (!building) return;
      const check = checkPrivacyChannel(env, process.env.MOTORIA_REQUIRE_PRIVACY_CHANNEL === 'true');
      if (check.level === 'error') this.error(check.message);
      if (check.level === 'warn') this.warn(check.message);
    },
  };
}

export default defineConfig({
  plugins: [react(), mediaPipeSelfHosted(), privacyChannelRequired()],
  server: {
    port: 5173,
    strictPort: true,
  },
  preview: {
    port: 4173,
  },
  build: {
    sourcemap: false,
    outDir: 'dist',
  },
});
