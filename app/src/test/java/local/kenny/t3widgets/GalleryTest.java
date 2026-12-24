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
        assertNull(root.findViewById(R.id.focusThread));
        assertEquals("2,486.73",((TextView)root.findViewById(R.id.creditAmount)).getText().toString());
        assertEquals(2,((android.view.ViewGroup)root.findViewById(R.id.limits)).getChildCount());
        assertEquals(View.VISIBLE,root.findViewById(R.id.chart).getVisibility());
        assertEquals("Recent threads",((TextView)root.findViewById(R.id.heading)).getText().toString());
        assertEquals("Polish the settings page",((TextView)root.findViewById(R.id.title)).getText().toString());
        assertNull(root.findViewById(R.id.compose));
        java.util.ArrayList<View> controls=new java.util.ArrayList<>();
        root.findViewsWithText(controls,"More widgets",View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,controls.size());
        assertTrue(controls.get(0).performClick());
        assertNotNull(root.findViewById(R.id.compose));
        assertNotNull(root.findViewById(R.id.focusThread));
        assertNull(root.findViewById(R.id.updates));
        for(String name:Artwork.names) {
            java.util.ArrayList<View> add=new java.util.ArrayList<>();
            root.findViewsWithText(add,"Add "+name,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(name,1,add.size());
        }
        assertTrue(controls.get(0).performClick());
        s.data.getJSONObject("codexCredits").put("balance","123");
        g.show(s);
        assertEquals("123",((TextView)root.findViewById(R.id.creditAmount)).getText().toString());
    }
}
