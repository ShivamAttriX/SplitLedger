package com.splitledger.app;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.*;

/** Native vector assets, refractive banner, and liquid-glass chart bars. */
final class LedgerVisuals {
    static Drawable icon(String kind,int color){return new Icon(kind,color);}
    static final class Icon extends Drawable {
        final String kind;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int color;
        Icon(String kind,int color){this.kind=kind;this.color=color;}
        public void draw(Canvas c){int save=c.save();Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);p.setColor(color);p.setStrokeWidth(1.85f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            switch(kind){
            case "home":path.moveTo(3,11);path.lineTo(12,3);path.lineTo(21,11);path.moveTo(5,10);path.lineTo(5,21);path.lineTo(10,21);path.lineTo(10,15);path.lineTo(14,15);path.lineTo(14,21);path.lineTo(19,21);path.lineTo(19,10);break;
            case "people":c.drawCircle(9,7,3,p);c.drawArc(3,12,15,24,180,180,false,p);c.drawArc(14,4,21,11,270,180,false,p);c.drawArc(15,13,23,23,270,90,false,p);break;
            case "person":c.drawCircle(12,7,4,p);c.drawArc(4,13,20,28,180,180,false,p);break;
            case "history":c.drawCircle(12,12,9,p);path.moveTo(12,6);path.lineTo(12,12);path.lineTo(16,14);break;
            case "refresh":c.drawArc(4,4,20,20,30,295,false,p);path.moveTo(18.5f,4.5f);path.lineTo(18.8f,9.5f);path.lineTo(13.8f,9.2f);break;
            case "chevron":path.moveTo(9,6);path.lineTo(15,12);path.lineTo(9,18);break;
            case "plus":path.moveTo(12,5);path.lineTo(12,19);path.moveTo(5,12);path.lineTo(19,12);break;
            case "back":path.moveTo(14,5);path.lineTo(7,12);path.lineTo(14,19);path.moveTo(7,12);path.lineTo(21,12);break;
            case "check":path.moveTo(4,12);path.lineTo(9,17);path.lineTo(20,6);break;
            case "search":c.drawCircle(10,10,6,p);path.moveTo(15,15);path.lineTo(21,21);break;
            case "settings":c.drawCircle(12,12,4,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10,p);}c.drawCircle(12,12,8,p);break;
            case "chart":path.moveTo(4,4);path.lineTo(4,20);path.lineTo(21,20);path.moveTo(8,16);path.lineTo(8,11);path.moveTo(13,16);path.lineTo(13,6);path.moveTo(18,16);path.lineTo(18,9);break;
            case "calendar":c.drawRoundRect(3,5,21,21,2,2,p);path.moveTo(3,10);path.lineTo(21,10);path.moveTo(8,3);path.lineTo(8,7);path.moveTo(16,3);path.lineTo(16,7);break;
            case "arrow":path.moveTo(3,12);path.lineTo(21,12);path.lineTo(16,7);path.moveTo(21,12);path.lineTo(16,17);break;
            case "share":c.drawCircle(18,5,2.5f,p);c.drawCircle(6,12,2.5f,p);c.drawCircle(18,19,2.5f,p);path.moveTo(8.2f,10.8f);path.lineTo(15.8f,6.2f);path.moveTo(8.2f,13.2f);path.lineTo(15.8f,17.8f);break;
            case "copy":c.drawRoundRect(9,9,20,20,2,2,p);path.moveTo(15,9);path.lineTo(15,5);path.lineTo(5,5);path.lineTo(5,15);path.lineTo(9,15);break;
            case "download":path.moveTo(12,3);path.lineTo(12,15);path.moveTo(7,10);path.lineTo(12,15);path.lineTo(17,10);path.moveTo(4,19);path.lineTo(20,19);break;
            case "heart":p.setStyle(Paint.Style.FILL);path.moveTo(12,21);path.cubicTo(7,17,2,13,2,8);path.cubicTo(2,2,9,1,12,6);path.cubicTo(15,1,22,2,22,8);path.cubicTo(22,13,17,17,12,21);break;
            case "wallet":c.drawRoundRect(3,5,21,20,2,2,p);c.drawRoundRect(13,10,22,16,2,2,p);c.drawCircle(17,13,.6f,p);break;
            default:c.drawRoundRect(5,3,19,21,2,2,p);path.moveTo(8,8);path.lineTo(16,8);path.moveTo(8,12);path.lineTo(16,12);path.moveTo(8,16);path.lineTo(13,16);
            }c.drawPath(path,p);c.restoreToCount(save);
        }
        public void setAlpha(int a){p.setAlpha(a);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    /** Smoked obsidian-graphite glass group banner with silver rim and subtle emerald glow. */
    static final class Banner extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint rim=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clip=new Path();
        Banner(){rim.setStyle(Paint.Style.STROKE);rim.setStrokeWidth(2.2f);}
        public void draw(Canvas c){
            Rect b=getBounds();float w=b.width(),h=b.height();if(w<=0||h<=0)return;
            int save=c.save();c.translate(b.left,b.top);
            float r=Math.min(h*0.2f,44f);
            clip.reset();clip.addRoundRect(1f,1f,w-1f,h-1f,r,r,Path.Direction.CW);
            c.clipPath(clip);

            // Base obsidian-graphite gradient
            p.setShader(new LinearGradient(0,0,w,h,new int[]{0xF2101013,0xF21D1D23,0xF20D0D10},new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);
            p.setShader(null);

            // Subtle emerald glow bottom-right + champagne highlight top-left
            p.setShader(new RadialGradient(w*0.88f,h*0.84f,h*0.95f,new int[]{0x446CE5B5,0x006CE5B5},null,Shader.TileMode.CLAMP));
            c.drawCircle(w*0.88f,h*0.84f,h*0.95f,p);
            p.setShader(new RadialGradient(w*0.16f,h*0.12f,h*0.82f,new int[]{0x38F2E4CE,0x00F2E4CE},null,Shader.TileMode.CLAMP));
            c.drawCircle(w*0.16f,h*0.12f,h*0.82f,p);

            // Diagonal smoked prism facet
            p.setShader(new LinearGradient(w*0.2f,0,w*0.75f,h,new int[]{0x28FFFFFF,0x04FFFFFF},null,Shader.TileMode.CLAMP));
            Path a=new Path();a.moveTo(w*.40f,0);a.lineTo(w*.74f,0);a.lineTo(w*.48f,h);a.lineTo(w*.14f,h);a.close();c.drawPath(a,p);

            // Top specular sheen
            p.setShader(new LinearGradient(0,0,0,h*0.50f,new int[]{0x2EFFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h*0.50f,p);
            p.setShader(null);
            c.restoreToCount(save);

            // Crisp silver hairline border
            rim.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,new int[]{0xAAFFFFFF,0x28FFFFFF,0x446CE5B5},new float[]{0f,0.55f,1f},Shader.TileMode.CLAMP));
            c.drawRoundRect(b.left+1f,b.top+1f,b.right-1f,b.bottom-1f,r,r,rim);
        }
        public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    /** Glossy liquid-glass monthly spending bar chart. */
    static final class Bars extends View {
        final List<String> labels,values;final List<Long> amounts;final ThemeColors colors;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float d,sp;
        Bars(Context c,List<String> labels,List<Long> amounts,List<String> values,ThemeColors colors){super(c);this.labels=labels;this.amounts=amounts;this.values=values;this.colors=colors;d=c.getResources().getDisplayMetrics().density;sp=c.getResources().getDisplayMetrics().scaledDensity;StringBuilder description=new StringBuilder("Monthly expenses. ");for(int i=0;i<labels.size();i++)description.append(labels.get(i)).append(": ").append(values.get(i)).append(". ");setContentDescription(description);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
        protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),(int)(labels.size()*66*sp+12*d));}
        protected void onDraw(Canvas c){
            super.onDraw(c);long max=1;for(long a:amounts)max=Math.max(max,a);
            float barH=14*d,r=7*d;
            for(int i=0;i<labels.size();i++){
                float y=i*66*sp+18*sp;
                p.setShader(null);
                p.setTextSize(12.5f*sp);p.setFakeBoldText(false);p.setColor(colors.muted);c.drawText(labels.get(i),0,y,p);
                p.setTextAlign(Paint.Align.RIGHT);p.setFakeBoldText(true);p.setColor(colors.text);c.drawText(values.get(i),getWidth(),y,p);
                p.setTextAlign(Paint.Align.LEFT);p.setFakeBoldText(false);

                // Frosted track
                float top=y+10*d,bot=top+barH;
                p.setColor(LiquidGlass.withAlpha(colors.dark?0xFFFFFFFF:0xFF18181B,colors.dark?22:18));
                c.drawRoundRect(0,top,getWidth(),bot,r,r,p);

                // Glossy emerald-platinum gradient bar fill
                float fillW=Math.max(barH,(float)(getWidth()*amounts.get(i)/(double)max));
                int startCol=colors.dark?0xFF34C78D:0xFF065F46;
                int endCol=colors.dark?0xFF8EF5CA:0xFF10B981;
                p.setShader(new LinearGradient(0,top,fillW,top,startCol,endCol,Shader.TileMode.CLAMP));
                c.drawRoundRect(0,top,Math.min(getWidth(),fillW),bot,r,r,p);

                // Top specular streak inside bar
                p.setShader(new LinearGradient(0,top,0,top+barH*0.55f,new int[]{0x77FFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP));
                c.drawRoundRect(1*d,top+1*d,Math.min(getWidth()-1*d,fillW-1*d),top+barH*0.55f,r,r,p);
                p.setShader(null);
            }
        }
    }
}
