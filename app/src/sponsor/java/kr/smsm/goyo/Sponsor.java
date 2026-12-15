package kr.smsm.goyo;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

/** Optional test build only. No ad requests on permission, pairing or progress screens. */
final class Sponsor {
    private static final String BANNER="ca-app-pub-3940256099942544/9214589741";
    private final Activity activity;
    private final ConsentInformation consent;
    private AdView ad;
    private FrameLayout slot;
    private Button choices;
    private boolean closed,started;
    Sponsor(Activity owner) {
        activity=owner;
        consent=UserMessagingPlatform.getConsentInformation(owner);
        ConsentRequestParameters params=new ConsentRequestParameters.Builder().build();
        consent.requestConsentInfoUpdate(activity,params,()->{
            if(closed||activity.isFinishing())return;
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity,error->{
                if(!closed){privacyLink();load();}
            });
        },error->{if(!closed)privacyLink();});
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    void attach(LinearLayout guide) {
        choices=new Button(activity);choices.setText("광고 개인정보 옵션");
        choices.setOnClickListener(v->UserMessagingPlatform.showPrivacyOptionsForm(activity,error->{
            if(closed)return;
            if(ad!=null){slot.removeAllViews();ad.destroy();ad=null;}
            started=false;privacyLink();load();
        }));
        guide.addView(choices);privacyLink();
        slot=new FrameLayout(activity);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.topMargin=dp(32);guide.addView(slot,layout);
        slot.post(this::load);
    }
    private void privacyLink(){
        if(choices!=null)choices.setVisibility(consent.getPrivacyOptionsRequirementStatus()==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED?View.VISIBLE:View.GONE);
    }
    private void load(){
        if(closed||started||slot==null||!slot.isAttachedToWindow()||!consent.canRequestAds())return;
        int width=(int)(slot.getWidth()/activity.getResources().getDisplayMetrics().density);
        if(width<320)return;
        started=true;
        new Thread(()->MobileAds.initialize(activity,status->activity.runOnUiThread(()->{
            if(closed||activity.isFinishing()||slot==null||!slot.isAttachedToWindow()||!consent.canRequestAds()||ad!=null)return;
            ad=new AdView(activity);
            ad.setAdUnitId(BANNER);
            ad.setAdSize(AdSize.getLargeAnchoredAdaptiveBannerAdSize(activity,width));
            slot.addView(ad,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL));
            ad.loadAd(new AdRequest.Builder().build());
        })),"goyo-test-ads").start();
    }
    void resume(){if(ad!=null)ad.resume();}
    void pause(){if(ad!=null)ad.pause();}
    void detach(){
        if(ad!=null){slot.removeAllViews();ad.destroy();ad=null;}
        slot=null;choices=null;started=false;
    }
    void close(){closed=true;detach();}
}
