import app.dehydrus.*;import java.io.*;import java.util.*;
public class OffersCheck{static void ck(String n,boolean b){System.out.println((b?"ok  ":"BAD ")+n);}
public static void main(String[] a)throws Exception{
 File d=new File("offers"),f=new File("/x/cat, dog/blue eyes.jfif");String t=Offers.add(d,f,"image.jpg"),u=Offers.add(d,f,"image.jpg");String[] r=Offers.get(d,t);
 ck("path and name come back",r[0].equals(f.getPath())&&r[1].equals("image.jpg"));ck("tokens differ",!t.equals(u));
 ck("unknown or odd tokens refused",Offers.get(d,UUID.randomUUID().toString())==null&&Offers.get(d,"../"+d.getName()+"/"+t)==null&&Offers.get(d,null)==null);
 ck("neutral names",Offers.name(f,true,1,1).equals("image.jpg")&&Offers.name(new File("a.webm"),true,2,3).equals("video-2.webm")&&Offers.name(f,false,1,1).equals("blue eyes.jfif"));
 new File(d,t).setLastModified(1000);Offers.prune(d,System.currentTimeMillis());ck("old records pruned",Offers.get(d,t)==null&&Offers.get(d,u)!=null);
}}
