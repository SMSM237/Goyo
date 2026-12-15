package kr.smsm.goyo;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A scalable camera lens, mechanical dial and small navigation glyphs. */
final class Art extends View {
    final String symbol;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    static final int INK=0xff0b121b, WHITE=0xfff4f8ff, MINT=0xff89f3d5;
    final int tint;
    int progress;
    boolean quiet;
    Art(Context c,String kind,int color) {super(c);symbol=kind;tint=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void state(int value,boolean muted){progress=value;quiet=muted;invalidate();}
    void stroke(float w,int color) {
        p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    void glow(Canvas c,float rad,int... colors){
        fill(WHITE);p.setShader(new RadialGradient(0,0,rad,colors,null,Shader.TileMode.CLAMP));c.drawCircle(0,0,rad,p);
    }
    void ring(Canvas c,float rad,float width,int... colors){
        stroke(width,WHITE);p.setShader(new SweepGradient(0,0,colors,null));c.drawCircle(0,0,rad,p);
    }
    void arc(Canvas c,float r,float from,float angle){c.drawArc(-r,-r,r,r,from,angle,false,p);}
    void drawLens(Canvas c){
        int mint=quiet?0xff9bffdf:MINT;
        glow(c,146,0x003bd9cd,0x143bd9cd,0x173bd9cd,0x003bd9cd);
        for(int i=0;i<120;i++){
            boolean major=(i%10==0);
            stroke(major?1.7f:0.95f,(i==0)?mint:major?0xff91aab8:0xff3b5262);
            c.drawLine(0,major?-125:-122,0,-117,p);c.rotate(3);
        }
        fill(0xff0a121d);c.drawCircle(0,0,109,p);
        ring(c,108,1.4f,0xff20333f,0xff627786,0xff182734,0xff92a6b2,0xff20333f);
        ring(c,103,7,0xff101b26,0xff1f3440,0xff0d1721,0xff283943,0xff101b26);
        ring(c,98,1,0xff152c38,0xff405979,0xff192d37,0xff6a918a,0xff152c38);
        for(int i=0;i<3;i++){stroke(0.7f,0xff253645);c.drawCircle(0,0,95-i*2,p);}
        ring(c,86,5,0xff0b1f2c,0xff112437,0xff080f1c,0xff243643,0xff0b1f2c);
        ring(c,87,1.2f,0xff295069,0xff68a5c3,0xff172435,0xff60d1ca,0xff295069);
        int[] glass={0xff365578,0xff415b90,0xff38548a,0xff207284,0xff33a79b,0xff63d7bf,0xff2d9eaa,0xff237293};
        c.save();c.rotate(-24);
        Path blade=new Path();
        blade.moveTo(0,-83);blade.arcTo(-83,-83,83,83,-90,45,false);
        blade.lineTo(46,1);blade.lineTo(32.5f,-32.5f);blade.close();
        for(int i=0;i<8;i++) {
            fill(WHITE);
            p.setShader(new LinearGradient(25,-88,40,-27,glass[i],0xff101f32,Shader.TileMode.CLAMP));
            c.drawPath(blade,p);stroke(0.7f,0x44152334);c.drawPath(blade,p);
            stroke(0.6f,0x42c4ffff);c.drawLine(2,-81,33,-32,p);c.rotate(45);
        }
        c.restore();
        glow(c,55,0xff172635,0xff0a1725,0xff07131c,0xff091423,0x00111a28);
        ring(c,47,1.6f,0xff2b485d,0xff172338,0xff508092,0xff1e2c40,0xff2b485d);
        ring(c,43,1,0xff284553,0xff294357,0xff132537,0xff16364a,0xff284553);
        if(progress>0&&progress<100){
            stroke(4,mint);arc(c,109,-90,progress*3.6f);
            fill(WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            p.setTextAlign(Paint.Align.CENTER);p.setTextSize(23);c.drawText(progress+"%",0,8,p);
        }else {
            if(quiet){stroke(2.4f,mint);arc(c,108,-90,360);}
            c.save();c.scale(2,2);sound(c,quiet?mint:WHITE,true);c.restore();
        }
    }
    void sound(Canvas c,int color,boolean off){
        stroke(1.8f,color);
        Path s=new Path();
        s.moveTo(-10,-3.8f);s.lineTo(-5.8f,-3.8f);s.lineTo(-.6f,-8);s.lineTo(-.6f,8);
        s.lineTo(-5.8f,3.8f);s.lineTo(-10,3.8f);s.close();c.drawPath(s,p);
        if(off){c.drawLine(4,-3,10,3,p);c.drawLine(4,3,10,-3,p);}
        else {arc(c,6,-37,74);arc(c,10,-39,78);}
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.translate(getWidth()/2f,getHeight()/2f);
        float s=Math.min(getWidth(),getHeight())/("lens".equals(symbol)?276f:24f);c.scale(s,s);
        stroke(1.8f,tint);
        switch(symbol){
            case "lens":drawLens(c);break;
            case "right":c.drawLine(-2,-4,2,0,p);c.drawLine(2,0,-2,4,p);break;
            case "back":c.drawLine(3,-7,-4,0,p);c.drawLine(-4,0,3,7,p);break;
            case "help":
                c.drawCircle(0,0,9.2f,p);
                Path h=new Path();h.moveTo(-2.7f,-3);h.cubicTo(-1.2f,-7,4.4f,-4.3f,2.1f,-1.3f);h.quadTo(0,0,0,1.3f);
                c.drawPath(h,p);fill(tint);c.drawCircle(0,4.8f,1.1f,p);break;
            case "sound":sound(c,tint,false);break;
            case "wifi":
                c.translate(0,7);arc(c,14,-135,90);arc(c,9.5f,-134,88);arc(c,5,-131,82);
                fill(tint);c.drawCircle(0,0,1.5f,p);break;
            case "mark":
                stroke(2.5f,tint);arc(c,9,0,360);c.drawLine(-3,3,3,-3,p);break;
            case "check":
                stroke(2.1f,tint);c.drawLine(-7,0,-2,5,p);c.drawLine(-2,5,8,-5,p);break;
        }
        c.restore();
    }
}
