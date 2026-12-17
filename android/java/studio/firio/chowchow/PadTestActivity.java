package studio.firio.chowchow;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * «Chow Chow botones»: dice qué manda la palanca y qué entiende el juego. Si un botón no hace lo que debe, una foto
 * de esta pantalla basta para saber por qué. Las direcciones salen como las manda la palanca, sin enderezar.
 * También dice si la app se puede abrir sola al prender el aparato (BootReceiver) y lleva al ajuste para permitirlo.
 */
public class PadTestActivity extends Activity {
    private static final int LINES = 14;
    private static final String[] USES = {
        "SALTAR", "AGACHARSE", "FUEGO", "FUEGO", "", "", "", "", "", "START / PAUSA", "", "", "arriba", "abajo", "izquierda", "derecha",
    };
    private static final int[] AXES = {
        MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
    };

    private final Deque<String> lines = new ArrayDeque<>();
    private TextView text;
    private String lastAxes = "";
    private Boolean opensAlone; // null: todavía no se ha dicho

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        text = new TextView(this);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(16);
        text.setTextColor(Color.WHITE);
        text.setPadding(48, 32, 48, 32);
        text.setFocusable(true); // para el botón OK de un control remoto
        text.setOnClickListener((view) -> askToOpenAlone());
        setContentView(text);
        text.requestFocus();
        show("Presiona cada botón y mueve la palanca");
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && (device.supportsSource(InputDevice.SOURCE_JOYSTICK) || device.supportsSource(InputDevice.SOURCE_GAMEPAD))) {
                show("Conectado: " + describe(device));
            }
        }
    }

    /** También al volver de los ajustes. */
    @Override
    protected void onResume() {
        super.onResume();
        boolean allowed = BootReceiver.allowed(this);
        if (opensAlone != null && opensAlone == allowed) return;
        opensAlone = allowed;
        show(allowed ? "Abrirse sola al prender: LISTO"
            : "Abrirse sola al prender: FALTA UN PERMISO. Presiona OK en el control remoto (o toca la pantalla) para darlo");
    }

    private void askToOpenAlone() {
        if (BootReceiver.allowed(this)) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException missing) {
            show("Está en Ajustes → Apps → Acceso especial de apps → Mostrar sobre otras apps");
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!GameActivity.isPad(event)) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            int code = GameActivity.translate(event).getKeyCode();
            int seen = PadButtons.seenByGame(code);
            String use = seen < 0 ? "el juego no lo usa" : "botón " + (seen + 1) + (USES[seen].isEmpty() ? " (sin uso)" : " = " + USES[seen]);
            show(String.format(Locale.ROOT, "%s [%d] → %s   ·   %s",
                KeyEvent.keyCodeToString(event.getKeyCode()).replace("KEYCODE_", ""), event.getScanCode(), use, describe(event.getDevice())));
        }
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(event);
        StringBuilder axes = new StringBuilder();
        for (int axis : AXES) {
            float value = event.getAxisValue(axis);
            if (Math.abs(value) > 0.5f) axes.append(MotionEvent.axisToString(axis).replace("AXIS_", "")).append(value < 0 ? " -   " : " +   ");
        }
        if (!axes.toString().equals(lastAxes)) {
            lastAxes = axes.toString();
            if (!lastAxes.isEmpty()) show("palanca: " + lastAxes);
        }
        return true;
    }

    private static String describe(InputDevice device) {
        if (device == null) return "?";
        boolean cabinet = PadButtons.isCabinet(device.getVendorId(), device.getProductId());
        return String.format(Locale.ROOT, "%s %04x:%04x%s", device.getName(), device.getVendorId(), device.getProductId(),
            cabinet ? " (la del arcade)" : "");
    }

    private void show(String line) {
        lines.addLast(line);
        if (lines.size() > LINES) lines.removeFirst();
        text.setText(TextUtils.join("\n", lines));
    }
}
