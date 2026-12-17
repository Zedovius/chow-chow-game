// Arma la app de Android del arcade (android/): el juego completo adentro, sin internet.
//
// Uso:  npm run app   → dist/chow-chow.apk   (en Windows)
//
// La primera vez baja lo que necesita a android/.herramientas (unos 440 MB, no se instala nada en la computadora):
// Java (Temurin), y de Android las piezas de código abierto, sin Android Studio. Cada archivo se compara con su
// huella (sha256): si no es exactamente el mismo, no se usa.
//
// La app se firma con android/llave.p12, que se crea la primera vez y no va en git. Hay que guardar una copia: un
// celular solo acepta una versión nueva encima de la anterior si está firmada con la misma llave (con otra, hay que
// desinstalar la app, y se pierden los récords).

import { cp, rm, mkdir, readdir, rename, access, stat } from 'node:fs/promises';
import { createReadStream, createWriteStream } from 'node:fs';
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const app = path.join(root, 'android');
const tools = path.join(app, '.herramientas');
const build = path.join(app, 'build');
const keyFile = path.join(app, 'llave.p12');
const output = path.join(root, 'dist', 'chow-chow.apk');
const KEY_PASSWORD = 'chowchow'; // lo que protege la llave es no compartir el archivo
const MIN_ANDROID = 24; // Android 7: en los de antes, el navegador ya no se actualiza a uno que pueda con el juego
const TARGET_ANDROID = 36;

const GOOGLE = 'https://dl.google.com/dl/android/maven2/com/android/tools';
const DOWNLOADS = {
  // La 21: las piezas de Android 16 no se pueden leer con una anterior
  'jdk21/jdk.zip': ['https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.zip', 'bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2'],
  'aapt2/aapt2.jar': [`${GOOGLE}/build/aapt2/9.5.3-16666295/aapt2-9.5.3-16666295-windows.jar`, '0cca28660dd8f8ac75c28023c14e929392e6d094ddac1564945d6ceca8fc6df8'],
  'r8/r8.jar': [`${GOOGLE}/r8/9.6.3/r8-9.6.3.jar`, '1b6a1ae2e088c7821256c71e1e5df7b0d0b1e4ed397bede779bfe116754895ac'],
  'apksig/apksig.jar': [`${GOOGLE}/build/apksig/9.5.3/apksig-9.5.3.jar`, '7ae2e5980c77d853e3513074ee7c822bbdcdcde1668889d17faa7fe8bc8aa821'],
  // Android 16 compilado de su código abierto por el proyecto Robolectric (licencia Apache 2.0)
  'android/android.jar': ['https://repo1.maven.org/maven2/org/robolectric/android-all/16-robolectric-13921718-2/android-all-16-robolectric-13921718-2.jar', 'ead18e465e8a4c2b93a59d7d7a68c1830f3cd8f1b6bcdfd96f45d658ba979ce3'],
};

const exists = (p) => access(p).then(() => true, () => false);
const tool = (name) => path.join(tools, ...name.split('/'));
const run = (file, args, options = {}) => {
  try {
    return execFileSync(file, args, { cwd: app, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'], maxBuffer: 1e8, ...options });
  } catch (error) {
    console.error(`Falló ${path.basename(file)} ${args[0]}:\n${error.stdout ?? ''}${error.stderr ?? error.message}`);
    process.exit(1);
  }
};

if (process.platform !== 'win32' || process.arch !== 'x64') {
  console.error('Por ahora la app se arma solo en Windows de 64 bits (las herramientas que baja son de Windows).');
  process.exit(1);
}

// ---- Las herramientas
for (const [name, [url, sha256]] of Object.entries(DOWNLOADS)) await download(tool(name), url, sha256);
const tar = path.join(process.env.SystemRoot ?? 'C:\\Windows', 'System32', 'tar.exe'); // también abre .zip y .jar
const jdk = path.join(tools, 'java21');
if (!(await exists(path.join(jdk, 'bin', 'java.exe')))) {
  const temporary = path.join(tools, 'java-nuevo');
  await rm(temporary, { recursive: true, force: true });
  await mkdir(temporary, { recursive: true });
  run(tar, ['-xf', tool('jdk21/jdk.zip'), '-C', temporary, '--strip-components=1']);
  await rm(jdk, { recursive: true, force: true });
  await rename(temporary, jdk);
}
const aapt2 = path.join(tools, 'aapt2', 'aapt2.exe');
if (!(await exists(aapt2))) run(tar, ['-xf', tool('aapt2/aapt2.jar'), '-C', path.dirname(aapt2), 'aapt2.exe']);
const java = (name) => path.join(jdk, 'bin', `${name}.exe`);
const androidJar = tool('android/android.jar');

// ---- El juego, como se publica en la web, y el icono
await rm(build, { recursive: true, force: true });
await mkdir(path.join(build, 'res', 'drawable-nodpi'), { recursive: true });
await mkdir(path.join(build, 'res', 'mipmap-xxxhdpi'), { recursive: true });
await mkdir(path.join(build, 'clases'), { recursive: true });
await mkdir(path.join(build, 'dex'), { recursive: true });
run(process.execPath, [path.join(root, 'tools', 'publicar.mjs'), path.join(build, 'assets', 'juego')]);
await cp(path.join(root, 'assets', 'icons', 'icon-maskable-512.png'), path.join(build, 'res', 'drawable-nodpi', 'icono_dibujo.png'));
await cp(path.join(root, 'assets', 'icons', 'icon-192.png'), path.join(build, 'res', 'mipmap-xxxhdpi', 'icono.png')); // Android 7

// ---- El código: se compila y se prueba la traducción de los botones
const sources = path.join(app, 'java', 'studio', 'firio', 'chowchow');
const classes = path.join(build, 'clases');
const compile = (out, classpath, files) => run(java('javac'), ['-encoding', 'UTF-8', '--release', '8', '-Xlint:-options', '-cp', classpath, '-d', out, ...files]);
compile(classes, androidJar, (await readdir(sources)).filter((file) => file.endsWith('.java')).map((file) => path.join(sources, file)));
const test = path.join(build, 'prueba');
await mkdir(test);
compile(test, classes, [path.join(app, 'herramientas', 'PruebaBotones.java')]);
run(java('java'), ['-Dfile.encoding=UTF-8', '-cp', [classes, test].join(path.delimiter), 'studio.firio.chowchow.PruebaBotones']);
const compiled = (await readdir(classes, { recursive: true })).filter((file) => file.endsWith('.class')).map((file) => path.join(classes, file));
run(java('java'), ['-cp', tool('r8/r8.jar'), 'com.android.tools.r8.D8', '--release', '--min-api', String(MIN_ANDROID),
  '--lib', androidJar, '--lib', jdk, '--output', path.join(build, 'dex'), ...compiled]);

// ---- La app: recursos + juego + código, y la firma
const now = new Date();
const version = [now.getFullYear(), now.getMonth() + 1, now.getDate()].join('.');
run(aapt2, ['compile', '--dir', path.join(app, 'res'), '-o', path.join(build, 'res.zip')]);
run(aapt2, ['compile', '--dir', path.join(build, 'res'), '-o', path.join(build, 'icono.zip')]);
const unsigned = path.join(build, 'sin-firmar.apk');
run(aapt2, ['link', '-o', unsigned, '-I', androidJar, '--manifest', path.join(app, 'AndroidManifest.xml'),
  '--min-sdk-version', String(MIN_ANDROID), '--target-sdk-version', String(TARGET_ANDROID),
  '--version-code', String(Math.floor(now / 60000)), '--version-name', version, // cada versión, mayor que la anterior
  path.join(build, 'res.zip'), path.join(build, 'icono.zip')]);
// El juego lo agrega jar y no aapt2 (-A), que en Windows guarda las rutas con «\»: en el celular no se encontraría nada
run(java('jar'), ['--update', '--no-manifest', '--file', unsigned, '-C', path.join(build, 'dex'), 'classes.dex', '-C', build, 'assets']);
if (!(await exists(keyFile))) {
  run(java('keytool'), ['-genkeypair', '-keystore', keyFile, '-storetype', 'PKCS12', '-storepass', KEY_PASSWORD, '-alias', 'chowchow',
    '-keyalg', 'RSA', '-keysize', '3072', '-validity', '18250', '-dname', 'CN=Chow Chow']);
  console.log(`Se creó la llave de la app: ${keyFile}\nGuarda una copia en un lugar seguro: sin ella no se puede actualizar la app ya instalada.`);
}
await mkdir(path.dirname(output), { recursive: true });
run(java('java'), ['-cp', tool('apksig/apksig.jar'), path.join(app, 'herramientas', 'Firmar.java'), unsigned, output, keyFile, KEY_PASSWORD]);

console.log(`App lista: ${output} (versión ${version}, ${((await stat(output)).size / 1e6).toFixed(1)} MB)`);

/** Baja un archivo si hace falta y comprueba su huella. */
async function download(file, url, sha256) {
  if (await exists(file)) {
    if ((await digest(file)) === sha256) return;
    await rm(file);
  }
  await mkdir(path.dirname(file), { recursive: true });
  console.log(`Bajando ${path.basename(file)}…`);
  const response = await fetch(url);
  if (!response.ok) throw new Error(`No se pudo bajar ${url}: HTTP ${response.status}`);
  await pipeline(Readable.fromWeb(response.body), createWriteStream(`${file}.parte`));
  if ((await digest(`${file}.parte`)) !== sha256) {
    await rm(`${file}.parte`);
    throw new Error(`${url} no es el archivo esperado (su huella es otra). No se usó.`);
  }
  await rename(`${file}.parte`, file);
}

async function digest(file) {
  const hash = createHash('sha256');
  await pipeline(createReadStream(file), hash);
  return hash.digest('hex');
}
