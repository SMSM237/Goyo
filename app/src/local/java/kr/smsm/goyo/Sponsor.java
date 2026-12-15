package kr.smsm.goyo;
import android.app.Activity;
import android.widget.LinearLayout;

/** Local distribution ships without any ad or analytics library. */
final class Sponsor {
    Sponsor(Activity owner){}
    void attach(LinearLayout guide){}
    void resume(){}
    void pause(){}
    void detach(){}
    void close(){}
}
