package com.piw.ttslive;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;

public class FloatingService extends Service {
    private WindowManager wm; private View bubble; private WindowManager.LayoutParams params;
    @Override public void onCreate(){
        super.onCreate();
        if(Build.VERSION.SDK_INT>=23 && !Settings.canDrawOverlays(this)){stopSelf();return;}
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        TextView v=new TextView(this);v.setText("PT");v.setTextColor(Color.WHITE);v.setTextSize(16);v.setTypeface(null,Typeface.BOLD);
        v.setGravity(Gravity.CENTER);v.setBackgroundColor(0xFF16A36A);v.setPadding(18,12,18,12);
        bubble=v;
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        params=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.START;params.x=40;params.y=240;
        wm.addView(bubble,params);
        bubble.setOnTouchListener(new View.OnTouchListener(){
            int sx,sy;float tx,ty;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){sx=params.x;sy=params.y;tx=e.getRawX();ty=e.getRawY();return true;}
                if(e.getAction()==MotionEvent.ACTION_MOVE){params.x=sx+(int)(e.getRawX()-tx);params.y=sy+(int)(e.getRawY()-ty);wm.updateViewLayout(bubble,params);return true;}
                if(e.getAction()==MotionEvent.ACTION_UP){
                    if(Math.abs(e.getRawX()-tx)<12&&Math.abs(e.getRawY()-ty)<12){
                        Intent i=new Intent(FloatingService.this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);
                    } return true;
                }return true;
            }
        });
    }
    @Override public void onDestroy(){if(wm!=null&&bubble!=null)try{wm.removeView(bubble);}catch(Exception ignored){}super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}