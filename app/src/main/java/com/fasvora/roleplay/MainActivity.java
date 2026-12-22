package com.fasvora.roleplay;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private final int bg = Color.rgb(9, 7, 17), purple = Color.rgb(171, 91, 255);
    private LinearLayout root;
    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(26);
        if (stroke != 0) d.setStroke(2, stroke); return d;
    }
    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(color); t.setTextSize(size);
        t.setGravity(Gravity.CENTER); t.setPadding(8,10,8,10);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private void button(String s, String msg) {
        TextView b=label(s,16,Color.WHITE,true); b.setBackground(shape(0xff54258a,purple));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,58); p.topMargin=12; root.addView(b,p);
        b.setOnClickListener(v -> Toast.makeText(this,msg,Toast.LENGTH_LONG).show());
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        ScrollView scroll=new ScrollView(this); root=new LinearLayout(this); root.setOrientation(1);
        root.setPadding(24,30,24,28); root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(root); setContentView(scroll);
        root.addView(label("♛",54,purple,true)); root.addView(label("FASVORA",36,Color.WHITE,true));
        root.addView(label("DARK EMPIRE  •  ROLEPLAY",13,purple,true));
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(16,16,16,16);
        card.setBackground(shape(0xff191225,purple)); LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.topMargin=26; root.addView(card,cp);
        card.addView(label("●  SERVER STATUS",14,0xff70e696,true));
        card.addView(label("FASVORA ROLEPLAY",23,Color.WHITE,true));
        card.addView(label("Your next roleplay world awaits.",14,0xffc8bdd5,false));
        root.addView(label("WELCOME TO FASVORA",20,Color.WHITE,true));
        root.addView(label("ورود به دنیای فاس‌وورا",16,purple,true));
        EditText user=new EditText(this); user.setSingleLine(true); user.setHint("Username"); user.setTextColor(-1); user.setHintTextColor(0xffa99bb8); user.setBackground(shape(0xff21182d,purple)); root.addView(user,new LinearLayout.LayoutParams(-1,56));
        EditText pass=new EditText(this); pass.setSingleLine(true); pass.setHint("Password"); pass.setInputType(129); pass.setTextColor(-1); pass.setHintTextColor(0xffa99bb8); pass.setBackground(shape(0xff21182d,purple)); LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,56); pp.topMargin=10; root.addView(pass,pp);
        button("LOGIN","Login service will be connected to the game server.");
        button("CONNECT TO SERVER","Server connection settings will be added next.");
        root.addView(label("NEWS  •  SHOP  •  SUPPORT",13,0xffc8bdd5,true));
        root.addView(label("PLAY  •  ROLEPLAY  •  BE LEGEND",12,purple,true));
    }
}
