package app.dehydrus;

import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Thumbnail store. Plain Java so it can be tested off-device; the decoding is passed in. */
public final class Thumbs {
    public interface Maker {
        /** Encoded thumbnail, or null if this format can't be decoded here. */
        byte[] make(File source) throws Exception;
    }

    private final File dir;
    private final Maker maker;
    private static final AtomicInteger temp = new AtomicInteger();
    public volatile String problem = ""; // last failure, shown in the menu

    public Thumbs(File dir, Maker maker) {
        this.dir = dir; this.maker = maker;
        dir.mkdirs();
        String[] l = dir.list();
        if (l != null) for (String n : l) if (!n.endsWith(".webp")) new File(dir, n).delete(); // interrupted writes
    }

    public static String name(File f) throws IOException {
        return UUID.nameUUIDFromBytes((f.getPath() + "|" + f.length() + "|" + f.lastModified()).getBytes("UTF-8")) + ".webp";
    }
    public Set<String> names() {
        String[] l = dir.list();
        return new HashSet<String>(l == null ? Collections.<String>emptyList() : Arrays.asList(l));
    }
    public void delete(String name) { new File(dir, name).delete(); }

    /** Null if there is no thumbnail. An empty file marks sources that can't be decoded, so they're only tried once. */
    public File get(File f) throws IOException {
        File out = new File(dir, name(f));
        if (out.exists()) return out.length() > 0 ? out : null;
        byte[] b = null;
        try { b = maker.make(f); }
        catch (Throwable t) { problem = f.getName() + ": " + t; }
        if (b == null && !f.canRead()) return null;
        save(f, b == null ? new byte[0] : b);
        return b == null ? null : out;
    }

    public void save(File f, byte[] data) throws IOException {
        File tmp = new File(dir, "tmp" + temp.incrementAndGet());
        try {
            FileOutputStream o = new FileOutputStream(tmp);
            try { o.write(data); } finally { o.close(); }
            if (!tmp.renameTo(new File(dir, name(f)))) throw new IOException("Can't rename thumbnail");
        } catch (IOException e) { problem = "Saving: " + e; tmp.delete(); throw e; }
    }
}
