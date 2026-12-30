package app.dehydrus;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;

public class MainActivity extends Activity {
    static final String HOST = "dehydrus.invalid"; // reserved name; every request is answered in serve()
    static final int THUMB = 320;
    static final int MAX_SEND = 500; // Android rejects intents over about 1 MB

    private WebView web;
    private SharedPreferences prefs;
    private volatile Scanner scanner;
    private volatile boolean scanning;
    private final Object lock = new Object();
    private final Semaphore decoders = new Semaphore(3);
    private final AtomicInteger wanted = new AtomicInteger(); // thumbnails the page is waiting for right now
    private volatile int batch; // raising this stops the running background batch
    private volatile boolean visible;
    private Thumbs thumbs;
    private long lastBack;
    private Toast quitToast;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        // Not the cache directory: Android empties that when storage runs low.
        thumbs = new Thumbs(new File(getFilesDir(), "thumbs"), new Thumbs.Maker() {
            @Override public byte[] make(File f) throws Exception { return drawThumb(f); }
        });
        open();
        if (Build.VERSION.SDK_INT >= 36) registerBack();
    }

    /** Android 16+ no longer calls onBackPressed. Reflection, because the SDK jar is older than this API. */
    private void registerBack() {
        try {
            Class<?> type = Class.forName("android.window.OnBackInvokedCallback");
            Object callback = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new java.lang.reflect.InvocationHandler() {
                @Override public Object invoke(Object self, java.lang.reflect.Method m, Object[] a) {
                    if (m.getName().equals("onBackInvoked")) onBackPressed();
                    if (m.getName().equals("equals")) return self == a[0];
                    if (m.getName().equals("hashCode")) return System.identityHashCode(self);
                    return m.getName().equals("toString") ? "back" : null;
                }
            });
            Object dispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher").invoke(this);
            Class.forName("android.window.OnBackInvokedDispatcher").getMethod("registerOnBackInvokedCallback", int.class, type).invoke(dispatcher, 0, callback);
        } catch (Exception e) { /* back then simply leaves the app */ }
    }

    private void open() {
        web = new WebView(this);
        web.setBackgroundColor(0xff282828);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() { // two callbacks are newer than the SDK jar, hence no @Override
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return serve(r); }
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                if (v == web) { v.destroy(); open(); }
                return true;
            }
        });
        FrameLayout frame = new FrameLayout(this);
        frame.addView(web);
        // Android 15+ draws apps behind the system bars and keyboard; older versions already leave room.
        if (Build.VERSION.SDK_INT >= 35) frame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
                return i.consumeSystemWindowInsets();
            }
        });
        setContentView(frame);
        web.loadUrl("https://" + HOST + "/index.html");
    }

    @Override protected void onResume() { super.onResume(); visible = true; web.onResume(); emit("resume", ""); }
    @Override protected void onPause() { visible = false; web.onPause(); super.onPause(); }
    @Override protected void onDestroy() { batch++; web.destroy(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] g) { emit("resume", ""); }
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.onBack ? onBack() : false", new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if ("true".equals(v)) lastBack = 0; else backAtHome(); }
        });
    }

    /** The page had nothing left to close: the first press warns, a second one within the toast's two seconds quits. */
    void backAtHome() {
        long now = SystemClock.elapsedRealtime();
        if (lastBack != 0 && now - lastBack < 2000) { quitToast.cancel(); finish(); return; }
        lastBack = now;
        quitToast = Toast.makeText(this, "Press back again to quit", Toast.LENGTH_SHORT);
        quitToast.show();
    }

    /** Empty here; PickActivity describes what the calling app wants. */
    String pickRequest() { return ""; }

    /** Opens the share sheet; PickActivity returns the files to the calling app instead. */
    void deliver(ArrayList<Uri> uris) {
        Intent i = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType(type(uris));
        if (uris.size() == 1) i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        i.setClipData(clip(uris)); // carries the read permission through the share sheet
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, null));
    }

    static ClipData clip(ArrayList<Uri> uris) {
        ClipData c = new ClipData("", new String[]{type(uris)}, new ClipData.Item(uris.get(0)));
        for (Uri u : uris.subList(1, uris.size())) c.addItem(new ClipData.Item(u));
        return c;
    }

    /** The files' common type, or the closest wildcard. */
    static String type(ArrayList<Uri> uris) {
        String all = null;
        for (Uri u : uris) {
            String t = mime(Scanner.ext(u.getLastPathSegment())), kind = t.substring(0, t.indexOf('/') + 1);
            all = all == null || all.equals(t) ? t : all.startsWith(kind) ? kind + "*" : "*/*";
        }
        return all;
    }

    private void toast(final String s) {
        runOnUiThread(new Runnable() { @Override public void run() { Toast.makeText(MainActivity.this, s, Toast.LENGTH_LONG).show(); } });
    }

    private void emit(final String type, String data) {
        StringBuilder q = new StringBuilder();
        Scanner.quote(q, data == null ? "" : data);
        final String js = "window.onNative && onNative('" + type + "'," + q + ")";
        runOnUiThread(new Runnable() { @Override public void run() { if (!isDestroyed()) web.evaluateJavascript(js, null); } });
    }

    private boolean allowed() {
        if (Build.VERSION.SDK_INT < 30) return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        try { return (Boolean) Environment.class.getMethod("isExternalStorageManager").invoke(null); }
        catch (Exception e) { return false; }
    }

    private Scanner current() {
        synchronized (lock) {
            String root = prefs.getString("root", null);
            if (root == null) return null;
            if (scanner == null || !scanner.root.equals(root)) {
                Scanner s = new Scanner(root);
                s.load(indexFile());
                scanner = s;
            }
            return scanner;
        }
    }
    private File indexFile() { return new File(getFilesDir(), "index.bin"); }

    /** Everything here is callable from the bundled page only; navigation elsewhere is blocked. */
    private final class Bridge {
        @JavascriptInterface public String root() { return prefs.getString("root", ""); }
        @JavascriptInterface public boolean allowed() { return MainActivity.this.allowed(); }

        @JavascriptInterface public String pick() { return pickRequest(); }

        /** Shares the files (a JSON list of paths), or hands them to the app that asked for one. */
        @JavascriptInterface public void send(String paths, boolean hideNames) {
            try {
                JSONArray a = new JSONArray(paths);
                int n = a.length();
                if (n == 0) return;
                if (n > MAX_SEND) { toast("At most " + MAX_SEND + " files at once"); return; }
                File dir = FileProvider.dir(MainActivity.this);
                Offers.prune(dir, System.currentTimeMillis());
                final ArrayList<Uri> uris = new ArrayList<Uri>();
                for (int i = 0; i < n; i++) {
                    File f = resolve(a.getString(i));
                    if (f == null) { toast("No longer in the export folder: " + a.getString(i)); return; }
                    String name = Offers.name(f, hideNames, i + 1, n);
                    uris.add(FileProvider.uri(Offers.add(dir, f, name), name));
                }
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { deliver(uris); } catch (RuntimeException e) { toast("Couldn't send: " + e); }
                }});
            } catch (Exception e) { toast("Couldn't send: " + e); }
        }

        @JavascriptInterface public void requestAccess() {
            runOnUiThread(new Runnable() { @Override public void run() {
                if (Build.VERSION.SDK_INT < 30) { requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1); return; }
                try {
                    startActivity(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
                }
            }});
        }

        /** Newline-separated absolute paths; an empty argument lists internal storage and SD cards. */
        @JavascriptInterface public String dirs(String path) {
            TreeSet<String> out = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            if (path.isEmpty()) {
                out.add(Environment.getExternalStorageDirectory().getPath());
                for (File f : getExternalFilesDirs(null)) {
                    int i = f == null ? -1 : f.getPath().indexOf("/Android/data/");
                    if (i > 0) out.add(f.getPath().substring(0, i));
                }
            } else {
                File[] l = new File(path).listFiles();
                if (l != null) for (File f : l) if (f.isDirectory() && !f.getName().startsWith(".")) out.add(f.getPath());
            }
            StringBuilder b = new StringBuilder();
            for (String s : out) b.append(b.length() > 0 ? "\n" : "").append(s);
            return b.toString();
        }

        @JavascriptInterface public void setRoot(String path) { prefs.edit().putString("root", path).apply(); }

        @JavascriptInterface public void scan() {
            synchronized (lock) { if (scanning) return; scanning = true; }
            new Thread(new Runnable() { @Override public void run() {
                String error = null;
                batch++;
                try {
                    // Repeat if the folder was changed while scanning.
                    for (Scanner s = current(), done = null; s != null && s != done; done = s, s = current()) {
                        s.scan(new Scanner.Progress() { @Override public void at(int n) { emit("progress", "" + n); } });
                        synchronized (Scanner.class) { s.save(indexFile()); } // a scan from before a quit may still be finishing
                    }
                } catch (Throwable t) { error = t.getMessage() == null ? t.toString() : t.getMessage(); }
                scanning = false;
                emit(error == null ? "scanned" : "error", error);
                if (error == null) makeThumbs();
            }}, "scan").start();
        }

        /** For formats this Android version can't decode itself: the page draws the thumbnail, we keep it. */
        @JavascriptInterface public void saveThumb(String rel, String base64) {
            try {
                File f = resolve(rel);
                byte[] b = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
                if (f == null || b.length < 16 || b[0] != 'R' || b[1] != 'I' || b[2] != 'F' || b[3] != 'F') return;
                thumbs.save(f, b);
            } catch (Exception e) { /* recorded in thumbs.problem; it will be drawn again next time */ }
        }

        /** For the menu: how many thumbnails are stored, how many can't be made, and the last error. */
        @JavascriptInterface public void thumbInfo() {
            new Thread(new Runnable() { @Override public void run() { // checking every file's size is slow, and the page waits for bridge calls
                int ok = 0, none = 0;
                File[] l = new File(getFilesDir(), "thumbs").listFiles();
                if (l != null) for (File f : l) if (f.length() > 0) ok++; else none++;
                emit("thumbinfo", ok + " thumbnails saved" + (none > 0 ? ", " + none + " not possible" : "")
                    + (thumbs.problem.isEmpty() ? "" : "\nLast problem: " + thumbs.problem));
            }}, "count").start();
        }

        /** The same short vibration as a long press. */
        @JavascriptInterface public void buzz() {
            runOnUiThread(new Runnable() { @Override public void run() { web.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); } });
        }

        @JavascriptInterface public void immersive(final boolean on) {
            runOnUiThread(new Runnable() { @Override public void run() {
                getWindow().getDecorView().setSystemUiVisibility(!on ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }});
        }
    }

    private static WebResourceResponse reply(int code, String mime, InputStream in) {
        HashMap<String, String> h = new HashMap<String, String>();
        h.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, mime.startsWith("text/") || mime.contains("json") ? "utf-8" : null,
            code, code == 200 ? "OK" : "Not Found", h, in);
    }
    private static WebResourceResponse missing() { return reply(404, "text/plain", new ByteArrayInputStream(new byte[0])); }

    private WebResourceResponse serve(WebResourceRequest r) {
        try {
            Uri u = r.getUrl();
            if (!HOST.equals(u.getHost())) return missing();
            String p = u.getPath(); // already percent-decoded
            if (p.equals("/index.html")) return reply(200, "text/html", getAssets().open("index.html"));
            if (p.equals("/api/index")) {
                Scanner s = current();
                return reply(200, "application/json", new ByteArrayInputStream(s == null ? new byte[]{'[', ']'} : s.json()));
            }
            if (p.startsWith("/f/")) { File f = resolve(p.substring(3)); return f == null ? missing() : file(f, r); }
            if (p.startsWith("/t/")) {
                File f = resolve(p.substring(3)), t = null;
                wanted.incrementAndGet();
                try { if (f != null) t = thumbs.get(f); } finally { wanted.decrementAndGet(); }
                if (t == null) return missing();
                WebResourceResponse w = reply(200, "image/webp", new FileInputStream(t));
                w.getResponseHeaders().put("Cache-Control", "max-age=31536000, immutable"); // the URL contains the file's mtime
                return w;
            }
        } catch (Throwable e) { /* unreadable file or out of memory: the page falls back */ }
        return missing();
    }

    private File resolve(String rel) throws IOException {
        String root = prefs.getString("root", null);
        if (root == null || !Scanner.MEDIA.contains(Scanner.ext(rel))) return null;
        File f = new File(root, rel).getCanonicalFile();
        return f.isFile() && f.getPath().startsWith(new File(root).getCanonicalPath() + "/") ? f : null;
    }

    static String mime(String e) {
        if (e.equals("mp4") || e.equals("m4v")) return "video/mp4";
        if (e.equals("webm")) return "video/webm";
        if (e.equals("svg")) return "image/svg+xml";
        if (e.equals("jpg") || e.equals("jfif")) return "image/jpeg";
        return "image/" + e;
    }

    private WebResourceResponse file(File f, WebResourceRequest r) throws IOException {
        String mime = mime(Scanner.ext(f.getName())), range = null;
        for (Map.Entry<String, String> h : r.getRequestHeaders().entrySet()) if (h.getKey().equalsIgnoreCase("range")) range = h.getValue();
        HashMap<String, String> h = new HashMap<String, String>();
        h.put("Accept-Ranges", "bytes");
        h.put("Cache-Control", "no-store");
        if (range == null || !range.startsWith("bytes=")) return new WebResourceResponse(mime, null, 200, "OK", h, new FileInputStream(f));
        // WebView itself skips to the start of the range, so the stream must begin at byte 0.
        long len = f.length(), from = 0, to = len - 1;
        String[] a = range.substring(6).split("-", 2);
        try {
            if (a[0].isEmpty()) from = Math.max(0, len - Long.parseLong(a[1]));
            else { from = Long.parseLong(a[0]); if (a.length > 1 && !a[1].isEmpty()) to = Math.min(to, Long.parseLong(a[1])); }
        } catch (NumberFormatException e) { from = 0; }
        h.put("Content-Range", "bytes " + from + "-" + to + "/" + len);
        return new WebResourceResponse(mime, null, 206, "Partial Content", h, new FileInputStream(f));
    }

    /** Makes every missing thumbnail while the app is open, and drops those of deleted files. */
    private void makeThumbs() {
        final Scanner s = current();
        if (s == null || s.items.isEmpty()) return;
        final int id = ++batch;
        final ArrayList<File> todo = new ArrayList<File>();
        Set<String> have = thumbs.names(), keep = new HashSet<String>();
        try {
            String root = new File(s.root).getCanonicalPath();
            ArrayList<Scanner.Item> items = new ArrayList<Scanner.Item>(s.items);
            Collections.sort(items, new Comparator<Scanner.Item>() {
                @Override public int compare(Scanner.Item a, Scanner.Item b) { return Long.compare(b.mtime, a.mtime); }
            });
            for (Scanner.Item i : items) {
                if (id != batch) return;
                File f = new File(root, i.path);
                String n = Thumbs.name(f);
                keep.add(n);
                if (!have.contains(n)) todo.add(f);
            }
        } catch (IOException e) { return; }
        have.removeAll(keep);
        for (String n : have) if (n.endsWith(".webp")) thumbs.delete(n);
        if (todo.isEmpty()) return;
        final AtomicInteger next = new AtomicInteger(), done = new AtomicInteger();
        for (int k = 0; k < 2; k++) new Thread(new Runnable() { @Override public void run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            for (int i; id == batch && (i = next.getAndIncrement()) < todo.size();) {
                try {
                    while (id == batch && (!visible || wanted.get() > 0)) Thread.sleep(visible ? 30 : 500); // the page goes first
                    if (id == batch) thumbs.get(todo.get(i));
                } catch (Throwable t) { /* the page falls back */ }
                int n = done.incrementAndGet();
                if (id == batch && (n % 20 == 0 || n == todo.size())) emit("thumbs", n == todo.size() ? "" : n + "/" + todo.size());
            }
        }}, "thumbs").start();
    }

    private byte[] drawThumb(File f) throws Exception {
        String e = Scanner.ext(f.getName());
        decoders.acquire();
        try {
            Bitmap b = mime(e).startsWith("video/") ? frame(f) : e.equals("svg") ? null : decode(f, e);
            if (b == null) return null;
            float k = THUMB / (float) Math.min(b.getWidth(), b.getHeight());
            // very long strips: crop to the centre so a comic page doesn't become a huge thumbnail
            int side = Math.min(b.getWidth(), b.getHeight()), w = Math.min(b.getWidth(), side * 2), h = Math.min(b.getHeight(), side * 2);
            Matrix m = new Matrix();
            if (k < 1) m.setScale(k, k);
            m.postConcat(turn(f, e));
            Bitmap t = Bitmap.createBitmap(b, (b.getWidth() - w) / 2, (b.getHeight() - h) / 2, w, h, m, true);
            ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 15);
            return t.compress(Bitmap.CompressFormat.WEBP, 78, o) ? o.toByteArray() : null;
        } finally { decoders.release(); }
    }
    private static Bitmap decode(File f, String e) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int side = Math.min(o.outWidth, o.outHeight);
        if (side <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (side / (o.inSampleSize * 2) >= THUMB) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
    private static Bitmap frame(File f) throws Exception {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(f.getPath()); return r.getFrameAtTime(0); } finally { r.release(); }
    }
    private static Matrix turn(File f, String e) {
        Matrix m = new Matrix();
        if (!mime(e).equals("image/jpeg")) return m;
        try {
            switch (new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case 2: m.setScale(-1, 1); break;
                case 3: m.setRotate(180); break;
                case 4: m.setScale(1, -1); break;
                case 5: m.setRotate(90); m.postScale(-1, 1); break;
                case 6: m.setRotate(90); break;
                case 7: m.setRotate(-90); m.postScale(-1, 1); break;
                case 8: m.setRotate(-90); break;
            }
        } catch (IOException x) { /* no orientation */ }
        return m;
    }
}
