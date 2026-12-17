// El modo arcade: el juego en un celular adentro del gabinete, con su imagen en una pantalla y la palanca y los
// botones de verdad. Se prende abriendo el juego una vez con ?arcade=1 (se recuerda en chowchow.arcade) y se quita
// con ?arcade=0; lo decide el script del <head> de index.html, antes de que se pinte nada, y lo marca con data-arcade.
//
//   · Sin cruceta ni FIRE, y el juego a todo el ancho (css/styles.css). La página mide 1600 px de ancho, como en una
//     tele, y no lo que mide el celular: se ve igual que en el arcade con computadora.
//   · La pantalla no se apaga mientras haya corriente (keepAwake) y, al volver, empieza en el menú (onReturn).
//   · Pantalla completa y acostada, donde el navegador lo permite (fillScreen).
//   · Dibuja lo que hace falta y no más, para no calentarse: CONFIG.arcade y pace, en core/Loop.js.
//
// La palanca no cambia en nada: core/Gamepad.js no sabe de este modo.

import { CONFIG } from '../config.js';

export const ARCADE = Boolean(globalThis.document?.documentElement.hasAttribute('data-arcade'));

const RETRY = 30000; // ms: si el sistema no dejó (o quitó) lo de no apagar la pantalla, se vuelve a pedir

/**
 * No deja que la pantalla se apague mientras el celular esté conectado a la corriente. Sin corriente (se apagó el
 * interruptor del gabinete), la suelta: el celular la apaga solo, a su tiempo, y casi no gasta batería. Donde no se
 * puede saber si hay corriente, no se apaga nunca.
 */
export async function keepAwake() {
  if (!navigator.wakeLock) return;
  let battery = null;
  try {
    battery = await navigator.getBattery?.();
  } catch {
    // Sin permiso para saberlo: como si siempre hubiera corriente
  }
  let lock = null;
  let asking = false;
  const wanted = () => !document.hidden && (battery?.charging ?? true);
  const update = async () => {
    if (!wanted()) {
      lock?.release().catch(() => {});
      return;
    }
    if (lock || asking) return;
    asking = true;
    try {
      const mine = await navigator.wakeLock.request('screen');
      lock = mine;
      mine.addEventListener('release', () => { if (lock === mine) lock = null; });
      if (!wanted()) mine.release().catch(() => {}); // se fue la corriente mientras se pedía
    } catch {
      // El sistema no dejó (por ejemplo, con el ahorro de batería): se vuelve a pedir en un rato
    }
    asking = false;
  };
  document.addEventListener('visibilitychange', update);
  battery?.addEventListener('chargingchange', update);
  setInterval(update, RETRY);
  update();
}

/** Pantalla completa y acostada. El navegador solo deja con un toque en la pantalla (una app instalada, desde el principio). */
export function fillScreen() {
  const turn = async () => {
    try {
      await screen.orientation.lock('landscape');
    } catch {
      // No se puede aquí (en una computadora o en iPhone): se queda como esté
    }
  };
  turn();
  window.addEventListener('pointerup', async (event) => {
    if (event.pointerType === 'mouse' || window.matchMedia('(display-mode: fullscreen)').matches) return;
    try {
      await document.documentElement.requestFullscreen({ navigationUI: 'hide' });
      await turn();
    } catch {
      // Sin pantalla completa, el juego sigue igual
    }
  }, true);
}

/** Avisa cuando se vuelve a ver el juego después de un buen rato apagado (CONFIG.arcade.awaySeconds). */
export function onReturn(done) {
  let left = null; // a qué hora se dejó de ver (la del reloj: dormido, performance.now() no avanza)
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      left = Date.now();
      return;
    }
    if (left !== null && Date.now() - left >= CONFIG.arcade.awaySeconds * 1000) done();
    left = null;
  });
}
