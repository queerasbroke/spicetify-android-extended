package app.spicetify.extension.spotify.settings;

import android.app.Activity;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Handler;
import android.os.Build;
import android.annotation.TargetApi;
import android.os.Looper;
import android.widget.Toast;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

/** System picker result bridge for the dialog-based settings, without changing Spotify's manifest. */
@TargetApi(Build.VERSION_CODES.P)
@SuppressWarnings("deprecation")
public final class PersonalBackgroundPicker extends Fragment {
    private static final String TAG = "spicetify.visual_freedom.picker";
    private static final int REQUEST = 719;
    private static final int MAX_INPUT = 20 * 1024 * 1024;
    private static final AtomicBoolean IMPORTING = new AtomicBoolean();
    private boolean pending;

    public PersonalBackgroundPicker() {}

    static boolean busy() { return IMPORTING.get(); }

    static void open(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || activity.isFinishing() || activity.isDestroyed() || busy()) return;
        try {
            FragmentManager manager = activity.getFragmentManager();
            if (manager.isStateSaved()) return;
            PersonalBackgroundPicker picker = (PersonalBackgroundPicker) manager.findFragmentByTag(TAG);
            if (picker == null) {
                picker = new PersonalBackgroundPicker();
                manager.beginTransaction().add(picker, TAG).commitNow();
            }
            if (picker.pending) return;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            picker.pending = true;
            try { picker.startActivityForResult(intent, REQUEST); }
            catch (RuntimeException e) { picker.pending = false; throw e; }
        } catch (RuntimeException e) {
            Toast.makeText(activity, "Could not open the image picker.", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST) return;
        pending = false;
        Activity activity = getActivity();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || activity == null || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme()) || !IMPORTING.compareAndSet(false, true)) return;
        Context context = activity.getApplicationContext();
        new Thread(() -> {
            String message;
            boolean saved = false;
            try {
                byte[] bytes = read(context, uri);
                // ImageDecoder honors orientation metadata. Downscale before decoding, and flatten animation.
                int bound = Math.max(1, Math.min(2560, Math.max(context.getResources().getDisplayMetrics().widthPixels,
                        context.getResources().getDisplayMetrics().heightPixels)));
                Bitmap image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), (decoder, info, source) -> {
                    int width = info.getSize().getWidth(), height = info.getSize().getHeight();
                    float scale = Math.min(1f, (float) bound / Math.max(width, height));
                    decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                try {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    if (!image.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("Encoding failed");
                    ThemeBackground.savePersonalImage(context, output.toByteArray());
                } finally { image.recycle(); }
                saved = true;
                message = "Background saved. Restart Spotify to apply it.";
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                message = "Could not import image. Try a smaller PNG or JPEG.";
            }
            final String result = message;
            final boolean success = saved;
            new Handler(Looper.getMainLooper()).post(() -> {
                IMPORTING.set(false);
                if (success) PatchSettings.markRestartRequired();
                SpicetifySettingsScreen.refreshAppearancePages();
                Toast.makeText(context, result, Toast.LENGTH_LONG).show();
            });
        }, "Spicetify personal background").start();
    }

    private static byte[] read(Context context, Uri uri) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("No image stream");
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) {
                if (count > MAX_INPUT - output.size()) throw new IOException("Image exceeds 20 MiB");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }
}
