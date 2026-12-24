package local.kenny.t3widgets;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

final class Artwork {
    // T3 Code mobile dark palette. Color is reserved for state and controls.
    static final int BLACK=0xFF000000, WHITE=0xFFF5F5F5,
            MUTED=0xFFA3A3A3, FAINT=0xFF838383,
            PRIMARY=0xFF346BF1, BLUE=0xFF51A2FF, WARNING=0xFFFFB900, ERROR=0xFFFF6467;
    static final String[] names = {"Overview", "In progress", "Needs you", "Recent threads",
                                  "This week", "Quick actions", "Resume", "New chat", "Workspace", "Model activity", "Finished", "Codex credits", "Agent", "Dashboard", "Usage & credits"};
    static final int OVERVIEW=0, RUNNING=1, INBOX=2, RECENT=3, WEEK=4, ACTIONS=5, RESUME=6, NEW=7, WORKSPACE=8, MODELS=9, FINISHED=10, CREDITS=11, AGENT=12, DASHBOARD=13, USAGE=14;

    private static void line(Canvas c, Paint p, float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i], xy[i+1]);
        c.drawPath(path,p);
    }
    static Bitmap icon(String name, int color, boolean button) {
        int size = button ? 120 : 72;
        Bitmap image = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(image);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.scale(size/24f,size/24f);
        p.setColor(color);
        if (button) {
            p.setColor(name.equals("plus")?WHITE:0xFF191919);
            c.drawCircle(12,12,12,p);
            c.scale(.57f,.57f,12,12);
        }
        p.setColor(color);
        p.setStrokeWidth(2.05f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        switch(name) {
            case "plus":
                line(c,p,4,12,20,12); line(c,p,12,4,12,20); break;
            case "resume":
                line(c,p,5,19,19,5,19,17); line(c,p,7,5,19,5); break;
            case "refresh":
                c.drawArc(new RectF(4,4,20,20),5,328,false,p);
                line(c,p,19.5f,2.5f,19.5f,8.5f,13.5f,8.5f); break;
            case "right":
                line(c,p,9,5,16,12,9,19); break;
            case "check":
                c.drawCircle(12,12,9.5f,p); line(c,p,8,12,11,15,16,9); break;
            case "progress":
                c.drawArc(new RectF(3,3,21,21),-90,275,false,p); break;
            case "clock":
                c.drawCircle(12,12,9.5f,p); line(c,p,12,7,12,12,15.5f,14); break;
            case "input":
                c.drawRoundRect(2.5f,3.5f,21.5f,17,4,4,p);
                line(c,p,7,17,6,21,12,17); line(c,p,8,10,16,10); break;
            case "alert":
                c.drawCircle(12,12,9.5f,p); line(c,p,12,7,12,13); c.drawPoint(12,17,p); break;
            case "cross":
                c.drawCircle(12,12,9.5f,p); line(c,p,9,9,15,15); line(c,p,15,9,9,15); break;
            case "hammer":
                line(c,p,7,6,12,1,22,11,17,16,7,6);
                line(c,p,11,10,2,19,5,22,14,13); break;
            case "limits":
                c.drawArc(new RectF(2,4,22,24),148,244,false,p);
                line(c,p,12,14,17,9); break;
            case "home":
                line(c,p,3,10,12,3,21,10,21,21,15,21,15,14,9,14,9,21,3,21,3,10); break;
        }
        return image;
    }

    static Bitmap share(int count,int total,int color) {
        Bitmap b=Bitmap.createBitmap(600,12,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF262626);
        c.drawRoundRect(0,0,600,12,6,6,p);
        p.setColor(color);
        if(total>0) c.drawRoundRect(0,0,600f*count/total,12,6,6,p);
        return b;
    }
    // Each tick is five percentage points. Clip the final tick to the actual balance.
    static Bitmap meter(double left,int color) {
        Bitmap bitmap=Bitmap.createBitmap(600,68,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        for(int i=0;i<20;i++) {
            int x=i*30;
            paint.setColor(0xFF292929);
            canvas.drawRoundRect(x,0,x+22,68,5,5,paint);
            float part=(float)Math.min(1,left/5-i);
            if(part<=0) continue;
            canvas.save();
            canvas.clipRect(x,0,x+Math.max(1,part*22),68);
            paint.setColor(color);
            canvas.drawRoundRect(x,0,x+22,68,5,5,paint);
            canvas.restore();
        }
        return bitmap;
    }
    static Bitmap trend(int[] days) {
        Bitmap b=Bitmap.createBitmap(210,72,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int max=1;
        for(int n:days) max=Math.max(max,n);
        for(int i=0;i<7;i++) {
            p.setColor(i==6?BLUE:0xFF878787);
            int x=4+i*30;
            c.drawRoundRect(x,68-Math.max(5,62*days[i]/max),x+20,68,4,4,p);
        }
        return b;
    }
    static Bitmap chart(int[] days, int today) {
        Bitmap out=Bitmap.createBitmap(630,210,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.setTextSize(29);
        int max=1;
        for (int n:days) max=Math.max(max,n);
        String[] labels={"M","T","W","T","F","S","S"};
        for(int i=0;i<7;i++) {
            int x=i*90+45;
            int h=days[i]==0?5:Math.max(12,days[i]*93/max);
            p.setColor(0xFF191919);
            c.drawRoundRect(x-20,48,x+20,144,8,8,p);
            p.setColor(i==6?BLUE:0xFF949494);
            if(days[i]==0) p.setColor(0xFF424242);
            c.drawRoundRect(x-20,144-h,x+20,144,Math.min(8,h/2),Math.min(8,h/2),p);
            p.setColor(i==6?WHITE:MUTED);
            c.drawText(String.valueOf(days[i]),x,33,p);
            c.drawText(labels[(today+1+i)%7],x,190,p);
        }
        return out;
    }
}
