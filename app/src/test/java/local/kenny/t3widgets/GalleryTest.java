package local.kenny.t3widgets;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="en-rUS-w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GalleryTest {
    @Test public void galleryOpensWithCachedData() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        Status.prefs(c).edit().putString(Mac.PREF,"studio.example.ts.net").apply();
        Status s=WidgetTest.sample();
        Status.prefs(c).edit().putString("json",s.data.toString()).putLong("at",s.synced).commit();
        Gallery g=Robolectric.buildActivity(Gallery.class).create().get();
        View root=g.findViewById(android.R.id.content);
        root.measure(View.MeasureSpec.makeMeasureSpec(1170,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2532,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1170,2532);
        Bitmap image=Bitmap.createBitmap(1170,2532,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        canvas.drawColor(0xFF0A0A0A);
        root.draw(canvas);
        File dir=new File(System.getProperty("outDir"));dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"gallery.png"))){
            image.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        assertNotNull(root.findViewById(R.id.focusThread));
        assertNull(root.findViewById(R.id.limitBar));
        assertEquals(3,((android.view.ViewGroup)root.findViewById(R.id.strip)).getChildCount());
        assertEquals("Recent",((TextView)root.findViewById(R.id.heading)).getText().toString());
        assertNotNull(root.findViewById(R.id.compose));
        assertNotNull(root.findViewById(R.id.chart));
    }
}
