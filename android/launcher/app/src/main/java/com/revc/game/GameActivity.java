package com.revc.game;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Actividad principal del juego.
 *
 * Le indica al motor nativo (via el argumento "--dir", que ya soporta en
 * todas las plataformas) que busque los archivos del juego (data/, models/,
 * audio/, anim/, etc.) en una carpeta simple y visible en cualquier
 * explorador de archivos: el almacenamiento interno del dispositivo,
 * carpeta "reVC" (por ej. "Almacenamiento interno/reVC").
 *
 * Evita depender de Android/data/com.revc.game/files o de un OBB, que la
 * mayoría de usuarios no sabe ubicar ni gestionar.
 */
public class GameActivity extends SDLActivity {

    /**
     * Nombre de la carpeta con los archivos del juego, en la raíz del almacenamiento
     * interno. Viene de BuildConfig (ver productFlavors en build.gradle) para que
     * cada edición (standard, longnight, ...) use su propia carpeta sin tocar la
     * de las demás -- son apps instaladas por separado (applicationId distinto).
     */
    public static final String GAME_FOLDER_NAME = BuildConfig.GAME_FOLDER_NAME;

    private static final int REQUEST_LEGACY_STORAGE_PERMISSION = 1001;

    private static native void nativeSetTtsSpeaking(boolean speaking);

    private TextToSpeech viTts;
    private volatile boolean ttsReady = false;
    private TouchControlsView touchControlsView;
    private ModMenuOverlay modMenuOverlay;

    private final long[] fourTapTimes = new long[4];
    private int fourTapCount = 0;

    public static File getGameDir() {
        return new File(Environment.getExternalStorageDirectory(), GAME_FOLDER_NAME);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Android exige llamar a super.onCreate() siempre, sin importar qué
        // rama tomemos después (si no, ActivityThread tira
        // SuperNotCalledException y la app crashea antes de mostrar nada).
        // SDLActivity.onCreate() carga las libs nativas y prepara la
        // superficie, pero el hilo nativo (SDLThread, donde arranca
        // realmente el motor) no se lanza ahí -- se lanza recién en
        // handleNativeState() cuando la superficie está lista Y onResume()
        // ya se llamó. Por eso, si falta el permiso, alcanza con hacer
        // finish() antes de que la activity llegue a onResume(): la
        // superficie nunca se vuelve válida y el motor nunca llega a
        // intentar leer archivos que no puede.
        super.onCreate(savedInstanceState);

        File gameDir = getGameDir();
        if (!gameDir.exists()) {
            gameDir.mkdirs();
        }

        if (!hasFullStorageAccess()) {
            requestFullStorageAccess();
            // El usuario reabre la app luego de conceder el permiso.
            finish();
            return;
        }

        ensureGameControllerDb(gameDir);

        // Draw the game (and our touch controls) behind the camera cutout
        // consistently in landscape, instead of the system letterboxing
        // around it -- our TouchControlsView reads the actual safe-area
        // insets and steers controls clear of it either way, but the game
        // view itself should still fill the whole screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        // libreVC.so is already loaded at this point (loadLibraries(), called
        // from within super.onCreate(), just did it), so TouchControlsView's
        // native methods resolve fine without a separate System.loadLibrary.
        touchControlsView = new TouchControlsView(this);
        mLayout.addView(touchControlsView,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        modMenuOverlay = new ModMenuOverlay(this);
        mLayout.addView(modMenuOverlay,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        initVietnameseTts();
    }

    private void initVietnameseTts() {
        try {
            viTts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && viTts != null) {
                    int res = viTts.setLanguage(new Locale("vi", "VN"));
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        res = viTts.setLanguage(new Locale("vi"));
                    }
                    ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
                    viTts.setSpeechRate(1.05f);
                    viTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            try { nativeSetTtsSpeaking(true); } catch (UnsatisfiedLinkError ignored) {}
                        }
                        @Override
                        public void onDone(String utteranceId) {
                            try { nativeSetTtsSpeaking(false); } catch (UnsatisfiedLinkError ignored) {}
                        }
                        @Override
                        public void onError(String utteranceId) {
                            try { nativeSetTtsSpeaking(false); } catch (UnsatisfiedLinkError ignored) {}
                        }
                        @Override
                        public void onStop(String utteranceId, boolean interrupted) {
                            try { nativeSetTtsSpeaking(false); } catch (UnsatisfiedLinkError ignored) {}
                        }
                    });
                }
            });
        } catch (Exception ignored) {
            ttsReady = false;
        }
    }

    public void speakVietnamese(String text) {
        if (!ttsReady || viTts == null || text == null) return;
        String clean = text.trim();
        if (clean.isEmpty()) return;
        try {
            viTts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "revc_sub_" + System.currentTimeMillis());
        } catch (Exception ignored) {}
    }

    public void stopVietnameseTts() {
        try {
            if (viTts != null) viTts.stop();
            nativeSetTtsSpeaking(false);
        } catch (Exception | UnsatisfiedLinkError ignored) {}
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_POINTER_DOWN || ev.getPointerCount() > 1) {
            fourTapCount = 0;
        } else if (action == MotionEvent.ACTION_DOWN && ev.getPointerCount() == 1) {
            boolean insidePanel = modMenuOverlay != null && modMenuOverlay.isMenuOpen()
                    && modMenuOverlay.isInsidePanel(ev.getRawX(), ev.getRawY());
            if (!insidePanel && modMenuOverlay != null) {
                long now = ev.getEventTime();
                if (fourTapCount < 4) {
                    fourTapTimes[fourTapCount++] = now;
                } else {
                    fourTapTimes[0] = fourTapTimes[1];
                    fourTapTimes[1] = fourTapTimes[2];
                    fourTapTimes[2] = fourTapTimes[3];
                    fourTapTimes[3] = now;
                }
                if (fourTapCount == 4 && (fourTapTimes[3] - fourTapTimes[0]) <= 600) {
                    fourTapCount = 0;
                    if (!modMenuOverlay.isMenuOpen() && touchControlsView != null) {
                        touchControlsView.releaseAllInputFromExternal();
                    }
                    modMenuOverlay.toggle();
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onPause() {
        stopVietnameseTts();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (viTts != null) {
            try {
                viTts.stop();
                viTts.shutdown();
            } catch (Exception ignored) {}
            viTts = null;
        }
        super.onDestroy();
    }

    @Override
    protected String[] getArguments() {
        return new String[]{"--dir", getGameDir().getAbsolutePath()};
    }

    @Override
    protected String[] getLibraries() {
        // El target de CMake se llama "reVC" (mayúscula incluida, ver
        // /CMakeLists.txt), por lo que el binario resultante es
        // "libreVC.so". El nombre acá debe coincidir EXACTO: Android es
        // case-sensitive y System.loadLibrary("revc") jamás encontraría
        // "libreVC.so".
        return new String[]{"SDL2", "openal", "mpg123", "reVC"};
    }

    /**
     * gamecontrollerdb.txt es la base de mapeos de SDL2 para reconocer
     * mandos físicos (sobre todo Bluetooth genéricos que Android no
     * identifica como "GameController" de por sí -- sin esta base, SDL2 no
     * sabe qué botón físico corresponde a cada botón lógico, D-Pad
     * incluido). No es contenido del juego -- es la base de datos
     * open-source de SDL (https://github.com/mdqinc/SDL_GameControllerDB,
     * licencia MIT), así que la empaquetamos en la app y la copiamos sola
     * a la carpeta del juego si todavía no está, en vez de depender de que
     * el usuario la traiga junto con sus propios archivos.
     */
    private void ensureGameControllerDb(File gameDir) {
        File dst = new File(gameDir, "gamecontrollerdb.txt");
        if (dst.exists()) return;
        try (InputStream in = getAssets().open("gamecontrollerdb.txt");
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (IOException e) {
            // No crítico: sin esto, algunos mandos genéricos no se
            // reconocen, pero el juego sigue funcionando con los que sí
            // (y con los controles táctiles) igual.
        }
    }

    private boolean hasFullStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestFullStorageAccess() {
        Toast.makeText(this,
                "Vui lòng cấp quyền \"Truy cập tất cả tệp\" rồi mở lại reVC Việt Hóa.\n"
                        + "Chép dữ liệu game vào: Bộ nhớ trong/" + GAME_FOLDER_NAME,
                Toast.LENGTH_LONG).show();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQUEST_LEGACY_STORAGE_PERMISSION);
        }

        finish();
    }
}
