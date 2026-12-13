package com.astra.ride;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.media.*;
import java.util.*;

public class MainActivity extends Activity {
 Ride game; AudioTrack music; volatile boolean playing; Thread audio;
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894);game=new Ride(this);setContentView(game);}
 @Override protected void onResume(){super.onResume();if(game!=null){game.active=true;game.invalidate();}startMusic();}
 @Override protected void onPause(){super.onPause();if(game!=null){game.active=false;game.save();}stopMusic();}
 void startMusic(){if(playing)return;playing=true;audio=new Thread(()->{
 AudioTrack a=null;try{int rate=22050;int size=Math.max(4096,AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT));
 a=new AudioTrack(AudioManager.STREAM_MUSIC,rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,size,AudioTrack.MODE_STREAM);music=a;a.play();short[] buf=new short[1024];long n=0;double[][] chords={{130.81,164.81,196,261.63},{110,130.81,164.81,220},{87.31,130.81,174.61,220},{98,146.83,196,246.94}};
 while(playing){for(int i=0;i<buf.length;i++,n++){double t=n/(double)rate;int k=(int)(t/4)%4;double phase=t%4;double env=Math.min(1,phase*2)*Math.min(1,(4-phase)*2);double v=0;for(double f:chords[k])v+=Math.sin(2*Math.PI*f*t)*0.025;double beat=t%0.5;v+=0.07*Math.exp(-beat*7)*Math.sin(2*Math.PI*chords[k][(int)(t*2)%4]*2*t);buf[i]=(short)(32767*v*env);}a.write(buf,0,buf.length);}
 }catch(Exception e){}finally{if(a!=null){try{a.stop();a.release();}catch(Exception e){}}}});audio.start();}
 void stopMusic(){playing=false;if(audio!=null){try{audio.join(300);}catch(InterruptedException e){Thread.currentThread().interrupt();}audio=null;}}
 static class Ride extends View {
 Paint p=new Paint(3); Canvas c; float w,h,hor; double z=0,dist=0,target=1000,speed=0,lateral=0,clock=0; int coins=0,level=1,bike=0,owned=1; boolean active=true,shop=false; int steer=0; boolean pedal=false,brake=false; long last=0; String notice=""; double noticeUntil=0; SharedPreferences prefs;
 String[] names={"City","Touring","Gravel","E-Bike"}; int[] prices={0,150,400,900}; double[] max={7,9,11,14}; int[] colors={0xffe6a862,0xff85c4a4,0xffe3d6af,0xff9f9ee4};
 Ride(Context ctx){super(ctx);prefs=ctx.getSharedPreferences("ride",0);z=Double.longBitsToDouble(prefs.getLong("z",0));dist=Double.longBitsToDouble(prefs.getLong("dist",0));target=Double.longBitsToDouble(prefs.getLong("target",Double.doubleToLongBits(1000)));coins=prefs.getInt("coins",0);level=prefs.getInt("level",1);bike=prefs.getInt("bike",0);owned=prefs.getInt("owned",1);}
 void save(){prefs.edit().putLong("z",Double.doubleToLongBits(z)).putLong("dist",Double.doubleToLongBits(dist)).putLong("target",Double.doubleToLongBits(target)).putInt("coins",coins).putInt("level",level).putInt("bike",bike).putInt("owned",owned).apply();}
 int rgb(int r,int g,int b){return Color.rgb(r,g,b);}
 void rect(float a,float b,float d,float e,int col){p.setColor(col);c.drawRect(a,b,d,e,p);}
 void oval(float a,float b,float d,float e,int col){p.setColor(col);c.drawOval(a,b,d,e,p);}
 void line(float a,float b,float d,float e,float width,int col){p.setColor(col);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(a,b,d,e,p);}
 void poly(int col,float... pts){p.setColor(col);Path path=new Path();path.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);path.close();c.drawPath(path,p);}
 void text(String s,float x,float y,float size,int col){p.setColor(col);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));c.drawText(s,x,y,p);}
 void round(float x,float y,float r,float b,int col){p.setColor(col);c.drawRoundRect(x,y,r,b,16,16,p);}
 double road(double at){return Math.sin(at/150)*9+Math.sin(at/410)*16;}
 float scale(double depth){return (float)(h*0.75/(depth+5));}
 float px(double world,double depth){return w/2+(float)((world-road(z)-lateral)*scale(depth));}
 float py(double depth){return hor+scale(depth)*2.1f;}
 @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);c=canvas;w=getWidth();h=getHeight();hor=h*.43f;long now=System.nanoTime();double dt=last==0?0:Math.min(.05,(now-last)/1e9);last=now;
 if(active&&!shop){clock+=dt;speed=Math.max(0,Math.min(max[bike],speed+(pedal?2.8:brake?-6:-.32)*dt));lateral=Math.max(-2.2,Math.min(2.2,lateral+steer*dt*(1+speed*.22)));double moved=speed*dt;z+=moved;dist+=moved;if(dist>=target){dist-=target;coins+=100+level*15;level++;target*=1.25;notice="Quest geschafft! Neue Strecke";noticeUntil=clock+5;save();}}
 p.setShader(new LinearGradient(0,0,0,hor,new int[]{0xff719db7,0xffc7dce0,0xffffe7ba},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,hor+2,p);p.setShader(null);
 oval(w*.77f,h*.07f,w*.84f,h*.20f,0xffffe5a5);
 for(int layer=0;layer<3;layer++){Path hill=new Path();hill.moveTo(0,hor);for(int x=0;x<=w+10;x+=10){double a=x/w*9+z*.0005*(layer+1);hill.lineTo(x,hor-h*(.09f-layer*.017f)-(float)(Math.sin(a+layer*2)*h*.037+Math.sin(a*2.7)*h*.018));}hill.lineTo(w,hor+2);hill.close();p.setColor(new int[]{0xff9ab3ad,0xff829f8b,0xff78986f}[layer]);c.drawPath(hill,p);}
 p.setShader(new LinearGradient(0,hor,0,h,0xff94ad72,0xff496a3c,Shader.TileMode.CLAMP));c.drawRect(0,hor,w,h,p);p.setShader(null);
 for(int i=160;i>=0;i--){double d=i*2.5+.05, e=d+2.5;float a=px(road(z+d),d),b=px(road(z+e),e),y=py(d),yy=py(e);float s=scale(d),ss=scale(e);int shade=((long)((z+d)/5)%2==0)?0xffc8ae83:0xffc1a77d;poly(0xff889c5d,a-4*s,y,a+4*s,y,b+4*ss,yy,b-4*ss,yy);poly(shade,a-2.8f*s,y,a+2.8f*s,y,b+2.8f*ss,yy,b-2.8f*ss,yy);line(a-2.7f*s,y,b-2.7f*ss,yy,Math.max(1,s*.06f),0xffe1cba0);}
 long start=(long)Math.floor(z/12);for(long i=start+32;i>=start;i--){double d=i*12-z;if(d<.6)continue;Random r=new Random(i*73471+928);boolean village=Math.floorMod(i,65)>=21&&Math.floorMod(i,65)<=32;for(int side=-1;side<=1;side+=2){double offset=side*(5+r.nextDouble()*9);float x=px(road(i*12)+offset,d),y=py(d),s=scale(d);if(village&&i%2==0)house(x,y,s,r);else tree(x,y,s,r);if(village||i%11==0){float nx=px(road(i*12)+side*(3.5+Math.sin(clock*.6+i)*.6),d);person(nx,y,s,(int)i);}}}
 drawBike();hud();if(shop)drawShop();if(active)postInvalidateOnAnimation();}
 void tree(float x,float y,float s,Random r){float ht=(float)(4+r.nextDouble()*3)*s;oval(x-s*2,y-s*.12f,x+s*3,y+s*.5f,0x35415326);rect(x-s*.22f,y-ht*.7f,x+s*.22f,y,0xff70513a);for(int j=0;j<4;j++){float xx=x+(j%2==0?-.65f:.65f)*s;float yy=y-ht*(.8f-j*.12f);oval(xx-s*1.35f,yy-s*1.45f,xx+s*1.35f,yy+s*1.3f,j%2==0?0xff416743:0xff61844c);}oval(x-s*.9f,y-ht-s*.3f,x+s*.5f,y-ht+s*.6f,0xff8ca65d);}
 void house(float x,float y,float s,Random r){float a=2.2f*s,b=2.8f*s;oval(x-a,y-s*.3f,x+a*1.5f,y+s*.45f,0x44465335);rect(x-a,y-b,x+a,y,0xffe1d5b8);poly(0xffac7156,x-a*1.2f,y-b,x,y-b-1.6f*s,x+a*1.2f,y-b);rect(x-.4f*s,y-1.4f*s,x+.4f*s,y,0xff7b5843);for(int j=-1;j<=1;j+=2){rect(x+j*1.3f*s-.35f*s,y-2*s,x+j*1.3f*s+.35f*s,y-1.25f*s,0xff69858b);}}
 void person(float x,float y,float s,int seed){float t=seed%3==0?0:(float)Math.sin(clock*4+seed)*s*.23f;oval(x-.4f*s,y-.12f*s,x+.7f*s,y+.15f*s,0x55465335);line(x,y-.8f*s,x-t-.13f*s,y,s*.15f,0xff454e59);line(x,y-.8f*s,x+t+.13f*s,y,s*.15f,0xff454e59);line(x,y-.8f*s,x,y-1.38f*s,s*.42f,seed%2==0?0xffa66c52:0xff608c9b);oval(x-.2f*s,y-1.75f*s,x+.2f*s,y-1.35f*s,0xffe0b597);}
 void drawBike(){float x=w*.5f,y=h*.88f,s=h*.16f;oval(x-s*.9f,y-s*.1f,x+s*.9f,y+s*.7f,0x55405035);line(x,y+s*.65f,x,y-s*.45f,s*.18f,0xff303c37);line(x,y+s*.4f,x,y-s*.42f,s*.09f,colors[bike]);line(x-s*.65f,y-s*.28f,x+s*.65f,y-s*.28f,s*.065f,0xff333c3b);line(x-s*.65f,y-s*.28f,x-s*.8f,y-s*.13f,s*.12f,0xff242e2e);line(x+s*.65f,y-s*.28f,x+s*.8f,y-s*.13f,s*.12f,0xff242e2e);}
 void hud(){float f=h/360f;round(12*f,12*f,250*f,91*f,0xd922332e);text("ASTRA RIDE  /  Quest "+level,23*f,32*f,15*f,0xfffff1d0);text(String.format(Locale.GERMANY,"%.2f / %.2f km",dist/1000,target/1000),23*f,53*f,14*f,Color.WHITE);round(23*f,62*f,237*f,68*f,0xff526759);if(dist>0)round(23*f,62*f,(float)(23+214*Math.min(1,dist/target))*f,68*f,0xffeac887);text(coins+" Münzen  ·  "+Math.round(speed*3.6)+" km/h",23*f,82*f,12*f,Color.WHITE);round(w-112*f,12*f,w-12*f,48*f,0xdd22332e);text("Fahrradladen",w-104*f,35*f,13*f,Color.WHITE);
 button(12*f,h-70*f,64*f,h-12*f,"◀",steer<0);button(74*f,h-70*f,126*f,h-12*f,"▶",steer>0);button(w-162*f,h-70*f,w-92*f,h-12*f,"Bremse",brake);button(w-82*f,h-70*f,w-12*f,h-12*f,"Fahren",pedal);if(clock<noticeUntil)text(notice,w*.38f,h*.16f,16*f,0xff263c30);}
 void button(float x,float y,float r,float b,String label,boolean down){round(x,y,r,b,down?0xdd799e76:0xcc243c34);p.setTextSize(h*.04f);float width=p.measureText(label);text(label,(x+r-width)/2,(y+b)/2+h*.014f,h*.04f,Color.WHITE);}
 void drawShop(){rect(0,0,w,h,0xdd182822);float f=h/360f; text("Fahrradladen  ·  "+coins+" Münzen",w*.12f,36*f,22*f,0xffffe6ae);text("Schließen ×",w*.78f,36*f,16*f,Color.WHITE);for(int i=0;i<4;i++){float y=(57+i*68)*f;round(w*.12f,y,w*.88f,y+58*f,0xff344a40);text(names[i]+"  ·  "+Math.round(max[i]*3.6)+" km/h",w*.15f,y+23*f,18*f,colors[i]);text(bike==i?"Ausgewählt":((owned&(1<<i))!=0?"Auswählen":prices[i]+" Münzen"),w*.58f,y+38*f,16*f,Color.WHITE);}}
 @Override public boolean onTouchEvent(android.view.MotionEvent e){int action=e.getActionMasked();float f=h/360f;if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){pedal=false;brake=false;steer=0;return true;}if(shop){if(action==MotionEvent.ACTION_DOWN){float x=e.getX(),y=e.getY();if(y<50*f&&x>w*.65f){shop=false;}else if(x>w*.12f&&x<w*.88f){int i=(int)((y/f-57)/68);if(y>=57*f&&i>=0&&i<4){if((owned&(1<<i))!=0){bike=i;save();}else if(coins>=prices[i]){coins-=prices[i];owned|=1<<i;bike=i;save();}}}}invalidate();return true;}
 if(action==MotionEvent.ACTION_DOWN&&e.getX()>w-120*f&&e.getY()<55*f){shop=true;pedal=false;brake=false;steer=0;invalidate();return true;}pedal=false;brake=false;steer=0;for(int j=0;j<e.getPointerCount();j++){if(action==MotionEvent.ACTION_POINTER_UP&&j==e.getActionIndex())continue;float x=e.getX(j),y=e.getY(j);if(y>h-85*f){if(x<70*f)steer=-1;else if(x<140*f)steer=1;else if(x>w-85*f)pedal=true;else if(x>w-170*f)brake=true;}}return true;}
 }
}
