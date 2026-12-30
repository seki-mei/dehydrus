import app.dehydrus.*;import java.io.*;import java.nio.file.*;import java.util.*;
public class ThumbsCheck{static int made=0;static void ck(String n,boolean b){System.out.println((b?"ok  ":"BAD ")+n);}
public static void main(String[] a)throws Exception{
 File d=new File("th");if(d.exists())for(File f:d.listFiles())f.delete();
 Thumbs.Maker m=new Thumbs.Maker(){public byte[] make(File f)throws Exception{synchronized(ThumbsCheck.class){made++;}if(f.getName().startsWith("bad"))throw new RuntimeException("boom");if(f.getName().endsWith("svg"))return null;return new byte[]{1,2,3};}};
 final Thumbs t=new Thumbs(d,m);File ok=new File("a.jpg"),bad=new File("bad.mp4"),svg=new File("c.svg");
 for(File f:new File[]{ok,bad,svg})Files.write(f.toPath(),"x".getBytes());
 ck("saved",t.get(ok)!=null&&t.get(ok).length()==3);ck("made once",made==1);
 ck("crash remembered",t.get(bad)==null&&t.get(bad)==null&&made==2&&t.problem.contains("boom"));
 ck("undecodable remembered",t.get(svg)==null&&t.get(svg)==null&&made==3);
 t.save(svg,new byte[]{9,9});ck("page-made replaces marker",t.get(svg).length()==2);
 made=0;Thumbs u=new Thumbs(d,m);u.get(ok);u.get(bad);u.get(svg);ck("survives restart",made==0);
 Set<String> have=u.names();ck("nothing left to do on next launch",have.contains(Thumbs.name(ok))&&have.contains(Thumbs.name(bad))&&have.contains(Thumbs.name(svg)));
 ok.setLastModified(1000000000000L);u.get(ok);ck("changed file remade",made==1);
 Thread[] T=new Thread[8];for(int i=0;i<8;i++){(T[i]=new Thread(){public void run(){try{for(int k=0;k<200;k++){File f=new File("export").listFiles()[k];if(f.isFile())t.get(f);}}catch(Exception e){System.out.println("BAD "+e);}}}).start();}for(Thread x:T)x.join();
 boolean tmp=false;for(String n:d.list())tmp|=n.startsWith("tmp");ck("parallel, no leftovers",!tmp);
}}
