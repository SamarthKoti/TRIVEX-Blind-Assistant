package org.blindassist.core;
/** Confirms complete lines across frames; never assembles words from different captures. */
public final class ReadingStability {
 private String stable="";private boolean verified,partial;
 private final java.util.ArrayDeque<String> recent=new java.util.ArrayDeque<>();
 private final java.util.ArrayDeque<Long> times=new java.util.ArrayDeque<>();
 private long lastAt;
 public static String key(String text){return text==null?"":text.replaceAll("\\s+"," ").trim();}
 private static String agreementKey(String text){return key(text).toLowerCase(java.util.Locale.ROOT).replaceAll("[.!?,;:।॥]+(?=\\s|$)","").replaceAll("\\s+"," ").trim();}
 public String accept(String text){return accept(text,System.nanoTime()/1000000);}
 public String accept(String text,long now){String next=text==null?"":text.trim();verified=false;partial=false;
  if(now<lastAt){recent.clear();times.clear();}lastAt=now;
  while(!times.isEmpty()&&now-times.peekFirst()>12000){times.removeFirst();recent.removeFirst();}
  if(!next.isEmpty())for(String previous:recent){
   boolean exact=!agreementKey(next).isEmpty()&&agreementKey(next).equals(agreementKey(previous));
   if(exact||sameContent(previous,next)){stable=next;verified=true;partial=!exact;break;}
   String common=agreedLines(previous,next);if(!common.isEmpty()){stable=next;verified=true;partial=true;}
  }
  recent.addLast(next);times.addLast(now);while(recent.size()>4){recent.removeFirst();times.removeFirst();}
 return stable;
 }
 /** Compare complete observed frames, never splice words or omit disagreeing lines. */
 private static boolean sameContent(String first,String second){
  String a=agreementKey(first),b=agreementKey(second);int n=Math.max(a.length(),b.length());
  if(Math.min(a.length(),b.length())<100||n>6000)return false;
  int budget=Math.max(1,n/25);
  return near(a,b,budget);
 }
 private static boolean near(String a,String b,int budget){
  if(Math.abs(a.length()-b.length())>budget)return false;
  int[] previous=new int[b.length()+1],current=new int[b.length()+1];
  for(int j=0;j<=b.length();j++)previous[j]=j;
  for(int i=1;i<=a.length();i++){current[0]=i;int min=i;
   for(int j=1;j<=b.length();j++){current[j]=Math.min(Math.min(previous[j]+1,current[j-1]+1),previous[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));min=Math.min(min,current[j]);}
   if(min>budget)return false;int[] swap=previous;previous=current;current=swap;
  }return previous[b.length()]<=budget;
 }
 private static String agreedLines(String previous,String next){
  String[] a=previous.split("\\n+"),b=next.split("\\n+");
  if(a.length<3||b.length<3||a.length>256||b.length>256)return "";
  int[][] lengths=new int[a.length+1][b.length+1];
  for(int i=a.length-1;i>=0;i--)for(int j=b.length-1;j>=0;j--)lengths[i][j]=!key(a[i]).isEmpty()&&key(a[i]).equals(key(b[j]))?1+lengths[i+1][j+1]:Math.max(lengths[i+1][j],lengths[i][j+1]);
  if(lengths[0][0]<3||lengths[0][0]<Math.ceil(Math.max(a.length,b.length)*.7))return "";
  StringBuilder out=new StringBuilder();int i=0,j=0;
  while(i<a.length&&j<b.length){if(!key(a[i]).isEmpty()&&key(a[i]).equals(key(b[j]))){if(out.length()>0)out.append('\n');out.append(b[j].trim());i++;j++;}else if(lengths[i+1][j]>=lengths[i][j+1])i++;else j++;}
  return out.length()>=40?out.toString():"";
 }
 public boolean verified(){return verified;}
 public boolean partial(){return partial;}
 public void clear(){recent.clear();times.clear();stable="";lastAt=0;verified=false;partial=false;}
}
