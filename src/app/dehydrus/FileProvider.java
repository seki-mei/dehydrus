package app.dehydrus;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

/** Read-only access to picked or shared files. Not exported: apps can only open the URIs they were granted. */
public class FileProvider extends ContentProvider {
    static Uri uri(String token, String name) {
        return new Uri.Builder().scheme("content").authority("app.dehydrus.files").appendPath(token).appendPath(name).build();
    }
    static File dir(Context c) { return new File(c.getFilesDir(), "offers"); }

    private String[] find(Uri u) throws FileNotFoundException {
        List<String> p = u.getPathSegments();
        String[] o = null;
        try { if (p.size() == 2) o = Offers.get(dir(getContext()), p.get(0)); }
        catch (IOException e) { throw new FileNotFoundException(e.toString()); }
        if (o == null) throw new FileNotFoundException(u.toString());
        return o;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) {
        try { return MainActivity.mime(Scanner.ext(find(u)[0])); } catch (FileNotFoundException e) { return null; }
    }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("Read-only");
        return ParcelFileDescriptor.open(new File(find(u)[0]), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] columns, String where, String[] args, String order) {
        String[] o;
        try { o = find(u); } catch (FileNotFoundException e) { return null; }
        ArrayList<String> names = new ArrayList<String>();
        ArrayList<Object> values = new ArrayList<Object>();
        for (String c : columns == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : columns) {
            if (OpenableColumns.DISPLAY_NAME.equals(c)) values.add(o[1]);
            else if (OpenableColumns.SIZE.equals(c)) values.add(new File(o[0]).length());
            else if ("mime_type".equals(c)) values.add(getType(u));
            else continue;
            names.add(c);
        }
        MatrixCursor m = new MatrixCursor(names.toArray(new String[0]), 1);
        m.addRow(values);
        return m;
    }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException("Read-only"); }
    @Override public int update(Uri u, ContentValues v, String w, String[] a) { throw new UnsupportedOperationException("Read-only"); }
    @Override public int delete(Uri u, String w, String[] a) { throw new UnsupportedOperationException("Read-only"); }
}
