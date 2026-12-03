package vn.davatar.share;

import android.content.ClipData;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;

import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaPlugin;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;

public final class DavatarShare extends CordovaPlugin {
    private static final int CHOOSER_REQUEST = 0xDA7A;
    private final Handler main = new Handler(Looper.getMainLooper());
    // Accessed only on the main thread. The chooser remains busy after its Promise resolves.
    private CallbackContext active;
    private boolean chooserOpen;

    @Override
    public boolean execute(String action, JSONArray args, CallbackContext callback) {
        if (!"share".equals(action)) return false;
        JSONObject options = args.optJSONObject(0);
        main.post(() -> begin(options, callback));
        return true;
    }

    private void begin(JSONObject options, CallbackContext callback) {
        AppCompatActivity activity = cordova.getActivity();
        if (active != null) {
            error(callback, "BUSY", "Another share is already open.", -1);
            return;
        }
        if (!canPresent(activity)) {
            error(callback, "UNAVAILABLE", "Bring the app to the foreground to share.", -1);
            return;
        }
        if (options == null) {
            error(callback, "INVALID_ARGUMENT", "Share options are required.", -1);
            return;
        }
        String text = options.optString("text", "");
        String url = options.optString("url", "");
        JSONArray files = options.optJSONArray("files");
        if (text.trim().isEmpty() && url.isEmpty() && (files == null || files.length() == 0)) {
            error(callback, "INVALID_ARGUMENT", "Provide text, a URL, or an attachment.", -1);
            return;
        }
        String message = text;
        if (!url.isEmpty()) message = text.isEmpty() ? url : text + "\n" + url;
        active = callback;
        final String shareText = message;
        cordova.getThreadPool().execute(() -> {
            ShareAttachments attachments = new ShareAttachments(activity.getApplicationContext());
            try {
                attachments.prepare(files);
                Intent send = buildIntent(shareText, attachments);
                main.post(() -> present(activity, send, attachments.directory, callback));
            } catch (ShareAttachments.Unreadable e) {
                ShareAttachments.remove(attachments.directory);
                main.post(() -> fail(callback, "FILE_UNREADABLE", e.getMessage(), e.index));
            } catch (RuntimeException e) {
                ShareAttachments.remove(attachments.directory);
                main.post(() -> fail(callback, "UNAVAILABLE", "Could not prepare the share.", -1));
            }
        });
    }

    private static Intent buildIntent(String message, ShareAttachments attachments) {
        int count = attachments.uris.size();
        Intent send = new Intent(count > 1 ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND);
        if (!message.isEmpty()) {
            if (count > 1) {
                ArrayList<CharSequence> captions = new ArrayList<>();
                captions.add(message);
                send.putCharSequenceArrayListExtra(Intent.EXTRA_TEXT, captions);
            } else {
                send.putExtra(Intent.EXTRA_TEXT, message);
            }
        }
        if (count == 0) return send.setType("text/plain");

        send.setType(attachments.commonType());
        if (count == 1) {
            send.putExtra(Intent.EXTRA_STREAM, attachments.uris.get(0));
        } else {
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, attachments.uris);
        }
        ClipData clip = new ClipData("shared files", attachments.types.toArray(new String[0]),
                new ClipData.Item(message.isEmpty() ? null : message, null, attachments.uris.get(0)));
        for (int i = 1; i < count; i++) {
            clip.addItem(new ClipData.Item(attachments.uris.get(i)));
        }
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return send;
    }

    private static boolean canPresent(AppCompatActivity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    private void present(AppCompatActivity original, Intent send, File staged, CallbackContext callback) {
        if (active != callback || cordova.getActivity() != original || !canPresent(original)) {
            discard(staged);
            fail(callback, "UNAVAILABLE", "The app is no longer in the foreground.", -1);
            return;
        }
        try {
            cordova.startActivityForResult(this, Intent.createChooser(send, null), CHOOSER_REQUEST);
        } catch (RuntimeException e) {
            discard(staged);
            fail(callback, "UNAVAILABLE", "Android could not open the share sheet.", -1);
            return;
        }
        chooserOpen = true;
        JSONObject result = new JSONObject();
        try {
            result.put("status", "opened");
        } catch (JSONException impossible) {
            throw new AssertionError(impossible);
        }
        callback.success(result);
    }

    private void discard(File staged) {
        if (staged != null) cordova.getThreadPool().execute(() -> ShareAttachments.remove(staged));
    }

    private void fail(CallbackContext callback, String code, String message, int index) {
        if (active != callback) return;
        active = null;
        error(callback, code, message, index);
    }

    private static void error(CallbackContext callback, String code, String message, int index) {
        JSONObject details = new JSONObject();
        try {
            details.put("code", code);
            details.put("message", message);
            if (index >= 0) details.put("index", index);
        } catch (JSONException impossible) {
            throw new AssertionError(impossible);
        }
        callback.error(details);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == CHOOSER_REQUEST) {
            chooserOpen = false;
            active = null;
        }
    }

    @Override
    public void onReset() {
        // An in-flight copy must not present a chooser on a different Cordova page.
        if (!chooserOpen && active != null) fail(active, "UNAVAILABLE", "The page changed.", -1);
    }

    @Override
    public void onDestroy() {
        onReset();
        active = null;
        chooserOpen = false;
    }
}
