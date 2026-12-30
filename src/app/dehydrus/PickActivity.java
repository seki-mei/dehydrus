package app.dehydrus;

import android.content.Intent;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Locale;

/** The same page, opened by another app that wants an image or video. Separate, because MainActivity is singleTask. */
public class PickActivity extends MainActivity {
    /** First line "one" or "multi", then the accepted types, one per line. */
    @Override String pickRequest() {
        Intent i = getIntent();
        StringBuilder b = new StringBuilder(i.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) ? "multi" : "one");
        String[] types = i.getStringArrayExtra(Intent.EXTRA_MIME_TYPES);
        if (types == null || types.length == 0) types = new String[]{i.resolveType(this)};
        for (String t : types) {
            t = t == null ? "*/*" : t.toLowerCase(Locale.ROOT);
            // ACTION_PICK names the gallery's own lists instead of a file type.
            b.append('\n').append(t.equals("vnd.android.cursor.dir/image") ? "image/*" : t.equals("vnd.android.cursor.dir/video") ? "video/*" : t);
        }
        return b.toString();
    }

    @Override void deliver(ArrayList<Uri> uris) {
        Intent r = new Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (uris.size() == 1) r.setDataAndType(uris.get(0), type(uris));
        else r.setClipData(clip(uris));
        setResult(RESULT_OK, r);
        finish();
    }

    @Override void backAtHome() { finish(); } // the other app sees this as cancelled
}
