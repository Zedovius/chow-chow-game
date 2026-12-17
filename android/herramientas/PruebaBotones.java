package studio.firio.chowchow;

/** Prueba de PadButtons; la corre tools/app.mjs antes de armar la app. Si algo no cuadra, no hay app. */
class PruebaBotones {
    private static int failed = 0;

    public static void main(String[] args) {
        // Los números que usa js/core/Gamepad.js → la tecla de Android que el navegador pone en ese número
        int[] expected = {96, 97, 99, 100, 102, 103, 104, 105, 109, 108, 106, 107, 19, 20, 21, 22};
        for (int n = 0; n < expected.length; n++) {
            String button = "botón " + (n + 1);
            check(button + " de la palanca del arcade, como joystick", expected[n], 0x0810, 0x0001, 188 + n, 288 + n);
            check(button + ", como gamepad (Android le da otros nombres)", expected[n], 0x0810, 0x0001, 96 + n, 304 + n);
            check(button + ", sin nombre en Android", expected[n], 0x0810, 0x0001, 0, 256 + n);
            check(button + " de otra palanca", expected[n], 0x0079, 0x0006, 188 + n, 288 + n);
        }
        // Un control de Xbox ya se entiende: no se toca (BUTTON_A, B, X, Y, START)
        int[][] xbox = {{96, 304}, {97, 305}, {99, 307}, {100, 308}, {108, 315}};
        for (int[] key : xbox) check("tecla " + key[0] + " de Xbox", key[0], 0x045e, 0x028e, key[0], key[1]);
        check("la cruceta de la palanca", 19, 0x0810, 0x0001, 19, 544);
        if (failed > 0) System.exit(1);
    }

    private static void check(String what, int expected, int vendor, int product, int keyCode, int scanCode) {
        int got = PadButtons.translate(vendor, product, keyCode, scanCode);
        if (got == expected) return;
        failed++;
        System.err.println("MAL: " + what + " da " + got + " y debe dar " + expected);
    }
}
