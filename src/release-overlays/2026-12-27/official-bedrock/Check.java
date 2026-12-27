package cn.bigblackdog.backpacks.unified;
import java.util.*;
class Check{
 public static void main(String[] args){
 int n=0;
 for(int t=1;t<=6;t++)for(int a:new int[]{-1,0,0x102030,0xffffff})for(int b:new int[]{-1,0,0xabcdef,0xffffff}){
 if(!Arrays.equals(Unified.values(new int[]{1,t,a,b}),new int[]{t,t,a,b,0,-1,-1}))throw new AssertionError();
 if(!Arrays.equals(Unified.values(new int[]{2,t,a,b}),new int[]{0,0,-1,-1,t,a,b}))throw new AssertionError();n+=2;}
 if(!Arrays.equals(Unified.values(new int[]{0,0,-1,-1}),new int[]{0,0,-1,-1,0,-1,-1}))throw new AssertionError();n++;
 for(var bad:new int[][]{{1,7,0,0},{1,0,-1,-1},{0,1,0,0},{2,1,-2,0},{1,2,0,0x1000000},{3,1,0,0},{}})try{Unified.values(bad);throw new AssertionError();}catch(IllegalArgumentException expected){n++;}
 System.out.println("appearance checks "+n);
 }
}
