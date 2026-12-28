package app.dehydrus;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Walks the export folder and pairs media with sidecars. Plain Java, never writes to the export folder. */
public final class Scanner {
    public static final class Side { String path, name, text; long size, mtime; }
    public static final class Item { String path; long size, mtime; ArrayList<Side> sides = new ArrayList<Side>(2); }
    public interface Progress { void at(int files); }

    static final Set<String> MEDIA = new HashSet<String>(Arrays.asList(
        "jpg","jpeg","jfif","png","webp","gif","avif","svg","mp4","m4v","webm"));
    static final long MAX_SIDECAR = 2 << 20;
    static final int MAGIC = 0x44485931;

    public final String root;
    public volatile ArrayList<Item> items = new ArrayList<Item>();
    private int seen;

    public Scanner(String root) { this.root = root; }

    static String ext(String n) {
        int d = n.lastIndexOf('.');
        return d < 0 ? "" : n.substring(d + 1).toLowerCase(Locale.ROOT);
    }
    static String strip(String n) { int d = n.lastIndexOf('.'); return d <= 0 ? null : n.substring(0, d); }

    /** Unchanged sidecars (same size and mtime) are taken from the previous index instead of being re-read. */
    public void scan(Progress progress) throws IOException {
        File dir = new File(root);
        if (dir.listFiles() == null) throw new IOException("Can't read folder: " + root);
        HashMap<String, Side> old = new HashMap<String, Side>();
        for (Item i : items) for (Side s : i.sides) old.put(s.path, s);
        ArrayList<Item> out = new ArrayList<Item>();
        seen = 0;
        walk(dir, "", out, old, progress, 0);
        items = out;
    }

    private void walk(File dir, String rel, ArrayList<Item> out, HashMap<String, Side> old, Progress p, int depth) throws IOException {
        File[] list = dir.listFiles();
        if (list == null) throw new IOException("Can't read folder: " + dir);
        HashMap<String, Item> byName = new HashMap<String, Item>();
        HashMap<String, ArrayList<Item>> byBase = new HashMap<String, ArrayList<Item>>();
        ArrayList<File> sidecars = new ArrayList<File>(), dirs = new ArrayList<File>();
        for (File f : list) {
            String n = f.getName();
            if (n.startsWith(".")) continue; // .stversions, .stfolder, half-synced temp files
            String e = ext(n);
            if (MEDIA.contains(e) && f.isFile()) {
                Item i = new Item();
                i.path = rel + n; i.size = f.length(); i.mtime = f.lastModified();
                out.add(i); byName.put(n, i);
                String b = strip(n);
                ArrayList<Item> l = byBase.get(b);
                if (l == null) byBase.put(b, l = new ArrayList<Item>(1));
                l.add(i);
                if (p != null && ++seen % 250 == 0) p.at(seen);
            } else if (e.equals("txt") || e.equals("json")) sidecars.add(f);
            else if (f.isDirectory() && depth < 32) dirs.add(f);
        }
        for (File f : sidecars) {
            List<Item> owners = owners(f.getName(), byName, byBase);
            if (owners == null) continue;
            long size = f.length(), mtime = f.lastModified();
            if (size > MAX_SIDECAR) continue;
            String path = rel + f.getName();
            Side s = old.get(path);
            if (s == null || s.size != size || s.mtime != mtime) {
                s = new Side();
                s.path = path; s.name = f.getName(); s.size = size; s.mtime = mtime;
                try { s.text = read(f); } catch (IOException e) { continue; }
            }
            for (Item i : owners) i.sides.add(s);
        }
        for (File d : dirs) walk(d, rel + d.getName() + "/", out, old, p, depth + 1);
    }

    /** a.jpg.json, a.jpg.tags.json, a.json, a.tags.json: the most specific match wins. */
    static List<Item> owners(String side, Map<String, Item> byName, Map<String, ArrayList<Item>> byBase) {
        String one = strip(side), two = one == null ? null : strip(one);
        if (byName.containsKey(one)) return Collections.singletonList(byName.get(one));
        if (two != null && byName.containsKey(two)) return Collections.singletonList(byName.get(two));
        if (byBase.containsKey(one)) return byBase.get(one);
        return two == null ? null : byBase.get(two);
    }

    static String read(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream((int) Math.max(64, f.length()));
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0;) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } finally { in.close(); }
    }

    public byte[] json() {
        StringBuilder b = new StringBuilder(1 << 20);
        b.append("[");
        boolean first = true;
        for (Item i : items) {
            if (!first) b.append(",\n");
            first = false;
            b.append("{\"p\":"); quote(b, i.path);
            b.append(",\"s\":").append(i.size).append(",\"m\":").append(i.mtime).append(",\"c\":[");
            for (int k = 0; k < i.sides.size(); k++) {
                if (k > 0) b.append(',');
                b.append('['); quote(b, i.sides.get(k).name); b.append(','); quote(b, i.sides.get(k).text); b.append(']');
            }
            b.append("]}");
        }
        return b.append("]").toString().getBytes(StandardCharsets.UTF_8);
    }

    public static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20 || c == 0x2028 || c == 0x2029) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        b.append('"');
    }

    public void save(File f) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16));
        try {
            o.writeInt(MAGIC); str(o, root); o.writeInt(items.size());
            for (Item i : items) {
                str(o, i.path); o.writeLong(i.size); o.writeLong(i.mtime); o.writeInt(i.sides.size());
                for (Side s : i.sides) { str(o, s.path); str(o, s.name); str(o, s.text); o.writeLong(s.size); o.writeLong(s.mtime); }
            }
        } finally { o.close(); }
        if (!tmp.renameTo(f)) throw new IOException("Can't save index");
    }

    /** Returns false if there is no usable index for this folder. */
    public boolean load(File f) {
        if (!f.exists()) return false;
        try {
            DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16));
            try {
                if (in.readInt() != MAGIC || !str(in).equals(root)) return false;
                int n = in.readInt();
                ArrayList<Item> l = new ArrayList<Item>(n);
                while (n-- > 0) {
                    Item i = new Item();
                    i.path = str(in); i.size = in.readLong(); i.mtime = in.readLong();
                    for (int k = in.readInt(); k > 0; k--) {
                        Side s = new Side();
                        s.path = str(in); s.name = str(in); s.text = str(in); s.size = in.readLong(); s.mtime = in.readLong();
                        i.sides.add(s);
                    }
                    l.add(i);
                }
                items = l;
                return true;
            } finally { in.close(); }
        } catch (IOException e) { return false; }
    }
    private static void str(DataOutputStream o, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8); o.writeInt(b.length); o.write(b);
    }
    private static String str(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 16 << 20) throw new IOException("Corrupt index");
        byte[] b = new byte[n]; in.readFully(b); return new String(b, StandardCharsets.UTF_8);
    }
}
