package app.dehydrus;

import java.io.*;
import java.util.UUID;

/**
 * Remembers which files were handed to other apps, one small record per file. The random token stands in for the path,
 * because folder and file names can contain tags. On disk, so a slow upload still works after Android stops Dehydrus.
 */
public final class Offers {
    static final long KEEP = 30L * 24 * 3600 * 1000;

    public static String add(File dir, File f, String name) throws IOException {
        dir.mkdirs();
        String token = UUID.randomUUID().toString();
        DataOutputStream o = new DataOutputStream(new FileOutputStream(new File(dir, token)));
        try { o.writeUTF(f.getPath()); o.writeUTF(name); } finally { o.close(); }
        return token;
    }

    /** Path and name shown to the other app, or null for a token that was never given out. */
    public static String[] get(File dir, String token) throws IOException {
        if (token == null || !token.matches("[0-9a-f-]{36}")) return null;
        File f = new File(dir, token);
        if (!f.isFile()) return null;
        DataInputStream in = new DataInputStream(new FileInputStream(f));
        try { return new String[]{in.readUTF(), in.readUTF()}; } finally { in.close(); }
    }

    public static void prune(File dir, long now) {
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) if (now - f.lastModified() > KEEP) f.delete();
    }

    /** Neutral names are numbered when several files go out together, so the other app can tell them apart. */
    public static String name(File f, boolean hide, int n, int total) {
        if (!hide) return f.getName();
        String e = Scanner.ext(f.getName());
        boolean video = e.equals("mp4") || e.equals("m4v") || e.equals("webm");
        return (video ? "video" : "image") + (total > 1 ? "-" + n : "") + "." + (e.equals("jfif") ? "jpg" : e);
    }
}
