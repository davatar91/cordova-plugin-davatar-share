package vn.davatar.share;

import android.net.Uri;

import androidx.core.content.FileProvider;

public final class DavatarShareProvider extends FileProvider {
    static final String MIME_PARAMETER = "davatarType";

    @Override
    public String getType(Uri uri) {
        // Preserve the source provider's MIME type even when the file has no extension.
        String type = uri.getQueryParameter(MIME_PARAMETER);
        return ShareAttachments.isMime(type) ? type : super.getType(uri);
    }
}
