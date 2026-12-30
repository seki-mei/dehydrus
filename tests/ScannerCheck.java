import app.dehydrus.Scanner;import java.io.*;import java.nio.file.*;
public class ScannerCheck{static Object f(Object o,String n)throws Exception{return null;}
public static void main(String[] a)throws Exception{
 Scanner s=new Scanner(new File("export").getAbsolutePath());long t=System.nanoTime();s.scan(null);System.out.println("scan ms "+(System.nanoTime()-t)/1000000+" n="+s.items.size());
 File i=new File("index.bin");s.save(i);byte[] j=s.json();Files.write(Paths.get("index.json"),j);
 Scanner b=new Scanner(s.root);System.out.println("load "+b.load(i)+" same "+java.util.Arrays.equals(j,b.json())+" other root rejected "+!new Scanner("/x").load(i));
 File x=new File("export/clip.webm.json");Files.write(x.toPath(),"[\"video tag\",\"cat\",\"fresh\"]".getBytes());new File("export/art/broken.png").delete();
 t=System.nanoTime();b.scan(null);String k=new String(b.json(),"UTF-8");System.out.println("rescan ms "+(System.nanoTime()-t)/1000000+" n="+b.items.size()+" updated "+k.contains("fresh"));
 try{new Scanner("/nope").scan(null);System.out.println("BAD");}catch(IOException e){System.out.println("missing folder: "+e.getMessage());}
}}
