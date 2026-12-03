package vn.davatar.share;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** A private snapshot keeps all attachments readable for the recipient after our Activity returns. */
final class ShareAttachments {
    private static final long RETENTION_MS = TimeUnit.DAYS.toMillis(1);
    private static final Pattern MIME = Pattern.compile(
            "[A-Za-z0-9!#$&^_.+\\-]+/[A-Za-z0-9!#$&^_.+\\-]+");
    private final Context context;
    final ArrayList<Uri> uris = new ArrayList<>();
    final LinkedHashSet<String> types = new LinkedHashSet<>();
    File directory;

    ShareAttachments(Context context) {
        this.context = context;
    }

    static final class Unreadable extends Exception {
        final int index;

        Unreadable(int index, Exception cause) {
            super("Could not read or prepare attachment " + (index + 1) + ".", cause);
            this.index = index;
        }
    }

    void prepare(JSONArray files) throws Unreadable {
        int count = files == null ? 0 : files.length();
        try {
            File root = new File(context.getCacheDir().getCanonicalFile(), "davatar-share");
            if (!root.equals(root.getCanonicalFile())) throw new IOException("Invalid cache directory.");
            if (root.isDirectory()) {
                long cutoff = System.currentTimeMillis() - RETENTION_MS;
                File[] sessions = root.listFiles();
                if (sessions != null) {
                    for (File session : sessions) {
                        if (session.getName().startsWith("session-") && session.lastModified() < cutoff) {
                            remove(session);
                        }
                    }
                }
            }
            if (count == 0) return;
            if (!root.isDirectory() && !root.mkdir() && !root.isDirectory()) {
                throw new IOException("Could not create the share cache.");
            }
            directory = new File(root, "session-" + UUID.randomUUID());
            if (!directory.mkdir()) throw new IOException("Could not create the share directory.");
        } catch (IOException | SecurityException e) {
            if (count == 0) return;
            throw new Unreadable(0, e);
        }

        for (int i = 0; i < count; i++) {
            try {
                stage(files.getJSONObject(i), i);
            } catch (Exception e) {
                throw new Unreadable(i, e);
            }
        }
    }

    private void stage(JSONObject input, int index) throws Exception {
        Uri uri = Uri.parse(input.getString("uri")).normalizeScheme();
        String name = input.optString("name", "");
        String mime = input.optString("mimeType", "");
        File local = null;
        ContentResolver resolver = context.getContentResolver();
        if ("file".equals(uri.getScheme())) {
            if ((uri.getAuthority() != null && !uri.getAuthority().isEmpty())
                    || uri.getPath() == null || !new File(uri.getPath()).isAbsolute()) {
                throw new IOException("Invalid file URL.");
            }
            local = new File(uri.getPath()).getCanonicalFile();
            if (!isAppFile(local) || !local.isFile()) throw new IOException("Invalid file.");
            if (name.isEmpty()) name = local.getName();
        } else if ("content".equals(uri.getScheme()) && uri.getAuthority() != null) {
            if (name.isEmpty()) name = contentName(resolver, uri);
            if (!isMime(mime)) {
                try {
                    mime = resolver.getType(uri);
                } catch (RuntimeException ignored) {
                    // Providers can allow opening the content while omitting metadata.
                }
            }
        } else {
            throw new IOException("Use a local file URL or readable content URI.");
        }

        if (name == null || name.isEmpty()) name = "attachment";
        name = name.replaceAll("[/\\\\\\p{Cntrl}]", "_");
        if (name.equals(".") || name.equals("..")) name = "attachment";
        if (name.getBytes(StandardCharsets.UTF_8).length > 255) throw new IOException("File name is too long.");
        String filenameType = typeFromName(name);
        if (!isMime(mime) || ("application/octet-stream".equals(mime) && filenameType != null)) {
            mime = filenameType == null ? "application/octet-stream" : filenameType;
        }
        mime = mime.toLowerCase(Locale.ROOT);
        File folder = new File(directory, Integer.toString(index));
        if (!folder.mkdir()) throw new IOException("Could not create the attachment directory.");
        File dest = new File(folder, name);
        try (InputStream source = local == null ? resolver.openInputStream(uri) : new FileInputStream(local);
             FileOutputStream out = new FileOutputStream(dest)) {
            if (source == null) throw new IOException("No readable stream.");
            byte[] buffer = new byte[32768];
            int read;
            while ((read = source.read(buffer)) != -1) out.write(buffer, 0, read);
        }
        Uri shareUri = FileProvider.getUriForFile(context, context.getPackageName() + ".davatarshare.files", dest)
                .buildUpon().appendQueryParameter(DavatarShareProvider.MIME_PARAMETER, mime).build();
        uris.add(shareUri);
        types.add(mime);
    }

    private static String contentName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0 && !cursor.isNull(column)) return cursor.getString(column);
            }
        } catch (RuntimeException ignored) {
            // Some streaming providers have no metadata but still offer readable bytes.
        }
        return uri.getLastPathSegment();
    }

    private boolean isAppFile(File file) throws IOException {
        if (inside(file, context.getFilesDir()) || inside(file, context.getCacheDir())) return true;
        for (File root : context.getExternalFilesDirs(null)) if (inside(file, root)) return true;
        for (File root : context.getExternalCacheDirs()) if (inside(file, root)) return true;
        return false;
    }

    private static boolean inside(File canonicalFile, File root) throws IOException {
        return root != null && canonicalFile.getPath().startsWith(root.getCanonicalPath() + File.separator);
    }

    static boolean isMime(String value) {
        return value != null && MIME.matcher(value).matches();
    }

    private static String typeFromName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return null;
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    String commonType() {
        String first = types.iterator().next();
        if (types.size() == 1) return first;
        String prefix = first.substring(0, first.indexOf('/') + 1);
        for (String mime : types) {
            if (!mime.startsWith(prefix)) return "*/*";
        }
        return prefix + "*";
    }

    static void remove(File file) {
        if (file == null) return;
        try {
            // A symbolic link inside the cache must never redirect cleanup outside this session.
            if (file.getCanonicalFile().equals(file.getAbsoluteFile()) && file.isDirectory()) {
                File[] children = file.listFiles();
                if (children != null) {
                    for (File child : children) remove(child);
                }
            }
            file.delete();
        } catch (IOException | SecurityException ignored) {
            // Cache cleanup is best-effort. A later share will retry expired sessions.
        }
    }
}
