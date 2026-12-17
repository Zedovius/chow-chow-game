package studio.firio.chowchow;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El arcade en un celular o una TV box: el mismo juego de la web (va completo adentro de la app), a pantalla completa y en modo
 * arcade. Lo que la app agrega es lo que una página no puede hacer:
 *   · entregarle los botones de la palanca en el orden de la computadora (PadButtons);
 *   · abrirse sola al prender el celular, si se elige como pantalla de inicio;
 *   · seguir al interruptor del gabinete: con corriente la pantalla no se apaga; sin corriente, el celular se duerme.
 * El juego no sabe que está en una app: no hay nada especial para ella en js/.
 */
public class GameActivity extends Activity {
    // De aquí «baja» el juego sus archivos, pero nada sale del celular (ver serve). Es https para que el navegador
    // le permita todo. No se debe cambiar: los récords se guardan con esta dirección.
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START = "https://" + HOST + "/index.html?arcade=1";
    private static final String FOLDER = "juego"; // la carpeta de los archivos del juego en la app (tools/app.mjs)
    // El juego lo dibuja el navegador del celular, que se actualiza aparte de Android: en uno viejo también tiene que
    // estar al día. Chrome 108 es el primero que entiende todo lo que usa css/styles.css (:has, @container, dvh)
    private static final int MIN_BROWSER = 108;
    private static final Map<String, String> TYPES = new HashMap<>();

    static {
        TYPES.put("html", "text/html");
        TYPES.put("js", "text/javascript");
        TYPES.put("css", "text/css");
        TYPES.put("svg", "image/svg+xml");
        TYPES.put("png", "image/png");
        TYPES.put("woff2", "font/woff2");
        TYPES.put("m4a", "audio/mp4");
        TYPES.put("wav", "audio/wav");
        TYPES.put("webmanifest", "application/manifest+json");
        TYPES.put("txt", "text/plain");
    }

    private WebView web;
    private Boolean plugged; // null: todavía no se sabe

    /** Cada cambio de la batería; el primero llega al registrarlo. */
    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            setPlugged(hasPower(intent));
        }
    };

    /** ¿Hay corriente? Lo que no tiene batería (una TV box) siempre está conectado, aunque el sistema diga que no. */
    private boolean hasPower(Intent battery) {
        return battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            || !battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
            || battery.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_UNKNOWN
            || getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        if (Build.VERSION.SDK_INT < 27) showOverLock();

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true); // los récords
        settings.setMediaPlaybackRequiresUserGesture(false); // la música suena sin tocar nada
        settings.setUseWideViewPort(true); // la página mide 1600 px de ancho (index.html)…
        settings.setLoadWithOverviewMode(true); // …y se ajusta a la pantalla
        settings.setTextZoom(100); // el tamaño de letra del celular no cambia el juego
        settings.setSupportZoom(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serve(request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !HOST.equals(request.getUrl().getHost()); // de aquí no se sale
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                recreate(); // el navegador se cayó (por memoria, casi siempre): el juego empieza de nuevo
                return true;
            }
        });
        setContentView(web);
        fillScreen();
        web.requestFocus();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int browser = browserVersion(settings.getUserAgentString());
        if (browser < MIN_BROWSER) web.loadDataWithBaseURL(null, outdated(browser), "text/html", "utf-8", null);
        else web.loadUrl(START);
    }

    /** La versión de Chrome que dibuja la app (si no lo dice, se prueba suerte con el juego). */
    static int browserVersion(String userAgent) {
        Matcher version = Pattern.compile("Chrome/(\\d{1,6})").matcher(String.valueOf(userAgent));
        return version.find() ? Integer.parseInt(version.group(1)) : Integer.MAX_VALUE;
    }

    private static String outdated(int browser) {
        return "<meta name=viewport content='width=device-width'><body style='background:#000;color:#fff;"
            + "font:18px/1.5 sans-serif;padding:24px'><h3>Falta actualizar este celular</h3>"
            + "<p>Su navegador es el " + browser + " y el juego necesita el " + MIN_BROWSER + " o uno más nuevo.</p>"
            + "<p>En Play Store, actualiza <b>Google Chrome</b> y <b>Android System WebView</b>, y vuelve a abrir Chow Chow.</p>";
    }

    @Override
    protected void onStart() {
        super.onStart();
        web.onResume();
    }

    @Override
    protected void onStop() {
        web.onPause();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(battery);
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) return;
        fillScreen(); // las barras del sistema vuelven al salir un aviso
        web.requestFocus();
    }

    /** Atrás no hace nada: en un arcade no hay a dónde volver. */
    @Override
    public void onBackPressed() {}

    /** Un archivo del juego, de los que van adentro de la app. Todo lo demás no existe. */
    private WebResourceResponse serve(WebResourceRequest request) {
        String path = request.getUrl().getPath();
        if (HOST.equals(request.getUrl().getHost()) && path != null) {
            if (path.endsWith("/")) path += "index.html";
            String type = TYPES.get(path.substring(path.lastIndexOf('.') + 1));
            boolean text = type != null && (type.startsWith("text/") || type.contains("+"));
            try {
                return new WebResourceResponse(type != null ? type : "application/octet-stream", text ? "utf-8" : null,
                    200, "OK", Collections.<String, String>emptyMap(), getAssets().open(FOLDER + path));
            } catch (IOException missing) {
                // No existe: 404, abajo
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
            Collections.<String, String>emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    // ---- La palanca

    /**
     * Los botones van derecho al juego, traducidos. Nunca siguen de largo: lo que nadie atiende, Android lo convierte
     * en otra cosa (el segundo botón, en «atrás»; una dirección, en una flecha del teclado, que movería el menú dos veces).
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!isPad(event)) return super.dispatchKeyEvent(event);
        web.dispatchKeyEvent(translate(event));
        return true;
    }

    /** Las direcciones, tal como llegan: el juego ya sabe cómo está montada la palanca. */
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(event);
        web.onGenericMotionEvent(event);
        return true;
    }

    static boolean isPad(KeyEvent event) {
        InputDevice device = event.getDevice();
        return KeyEvent.isGamepadButton(event.getKeyCode())
            || event.isFromSource(InputDevice.SOURCE_GAMEPAD)
            || event.isFromSource(InputDevice.SOURCE_JOYSTICK)
            || (device != null && PadButtons.isCabinet(device.getVendorId(), device.getProductId()));
    }

    static KeyEvent translate(KeyEvent event) {
        InputDevice device = event.getDevice();
        int vendor = device == null ? 0 : device.getVendorId();
        int product = device == null ? 0 : device.getProductId();
        int code = PadButtons.translate(vendor, product, event.getKeyCode(), event.getScanCode());
        if (code == event.getKeyCode()) return event;
        return new KeyEvent(event.getDownTime(), event.getEventTime(), event.getAction(), code, event.getRepeatCount(),
            event.getMetaState(), event.getDeviceId(), event.getScanCode(), event.getFlags(), event.getSource());
    }

    // ---- La pantalla y la corriente

    private void setPlugged(boolean now) {
        if (plugged != null && plugged == now) return;
        boolean returned = plugged != null && now;
        plugged = now;
        if (now) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (returned) wakeUp();
    }

    /** Volvió la corriente: prende la pantalla. (Casi todos los celulares ya lo hacen solos al conectarlos.) */
    @SuppressWarnings("deprecation") // no hay otra forma de prenderla con la app ya abierta
    private void wakeUp() {
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "chowchow:prender")
            .acquire(3000);
    }

    /** Lo de showWhenLocked y turnScreenOn del manifiesto, que Android 7 y 8.0 todavía no entienden. */
    @SuppressWarnings("deprecation")
    private void showOverLock() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    }

    @SuppressWarnings("deprecation") // la forma de antes de Android 11
    private void fillScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController bars = getWindow().getInsetsController();
            if (bars == null) return;
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsets.Type.systemBars());
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
