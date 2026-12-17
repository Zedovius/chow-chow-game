package studio.firio.chowchow;

import android.view.KeyEvent;

/**
 * Los botones de la palanca, en el orden en que los da una computadora.
 *
 * El juego los conoce por su número (js/core/Gamepad.js): el primero salta, el segundo agacha, el tercero y el
 * cuarto lanzan fuego, el décimo es Start. En Windows, el navegador los numera en el orden en que los manda la
 * palanca. En Android no: a los de una palanca de arcade el sistema les dice BUTTON_1, BUTTON_2…, y el navegador
 * los ignora. Aquí cada uno toma el nombre que el navegador sí entiende y que cae en el mismo número.
 *
 * Las direcciones no se tocan: llegan al juego tal como las manda la palanca, y él las endereza (CABINET_TURN).
 */
final class PadButtons {
    /** Para cada número de botón (desde 0), la tecla de Android que el navegador pone en ese número. */
    private static final int[] BY_NUMBER = {
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    };

    /** El joystick del arcade de Chow Chow House: «USB Gamepad», 0810:0001. */
    static boolean isCabinet(int vendor, int product) {
        return vendor == 0x0810 && product == 0x0001;
    }

    /**
     * El número (desde 0) del botón de la palanca, o -1 si no es un botón que haya que traducir.
     * Con la del arcade cuenta el número que manda el propio aparato (scanCode), porque cada marca de celular le
     * puede dar otro nombre. Con las demás, solo BUTTON_1 a BUTTON_16: un control de Xbox o PlayStation ya se entiende.
     */
    static int number(int vendor, int product, int keyCode, int scanCode) {
        if (isCabinet(vendor, product)) {
            // Los tres grupos donde Linux pone los botones, según cómo se presente el aparato:
            for (int first : new int[] {288 /* joystick */, 304 /* gamepad */, 256 /* otro */}) {
                if (scanCode >= first && scanCode < first + BY_NUMBER.length) return scanCode - first;
            }
        }
        if (keyCode >= KeyEvent.KEYCODE_BUTTON_1 && keyCode <= KeyEvent.KEYCODE_BUTTON_16) {
            return keyCode - KeyEvent.KEYCODE_BUTTON_1;
        }
        return -1;
    }

    /** La tecla que se le entrega al juego (la misma, si no hay nada que traducir). */
    static int translate(int vendor, int product, int keyCode, int scanCode) {
        int number = number(vendor, product, keyCode, scanCode);
        return number < 0 ? keyCode : BY_NUMBER[number];
    }

    /** El número con el que el juego recibe una tecla ya traducida, o -1 si no es un botón. */
    static int seenByGame(int keyCode) {
        for (int i = 0; i < BY_NUMBER.length; i++) if (BY_NUMBER[i] == keyCode) return i;
        return -1;
    }

    private PadButtons() {}
}
