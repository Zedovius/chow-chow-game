package studio.firio.chowchow;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/**
 * Abre el juego cuando el aparato termina de prender. Hace falta en Android TV y Google TV, que no dejan elegir otra
 * pantalla de inicio. Android lo avisa solo si la app ya se abrió a mano alguna vez desde que se instaló.
 */
public class BootReceiver extends BroadcastReceiver {
    /** Desde Android 10, una app solo se puede abrir sola con el permiso «Mostrar sobre otras apps». */
    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!allowed(context)) return;
        context.startActivity(new Intent(context, GameActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
