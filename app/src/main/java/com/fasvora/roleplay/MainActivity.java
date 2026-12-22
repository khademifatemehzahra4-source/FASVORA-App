package com.fasvora.roleplay;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import android.util.Base64;

public class MainActivity extends Activity {
    private final int bg=0xff090711, accent=0xffb45cff;
    private LinearLayout root, form;
    private EditText username, password;
    private TextView message;
    private boolean registerMode=false;
    private Accounts db;

    private static class Accounts extends SQLiteOpenHelper {
        Accounts(Context c){super(c,"fasvora_accounts.db",null,1);}
        public void onCreate(SQLiteDatabase d){
            d.execSQL("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL COLLATE NOCASE UNIQUE, salt TEXT NOT NULL, password_hash TEXT NOT NULL, created_at INTEGER NOT NULL)");
        }
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){}
        private String hash(String password, byte[] salt) throws Exception {
            PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,120000,256);
            byte[] out=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
            spec.clearPassword(); return Base64.encodeToString(out,Base64.NO_WRAP);
        }
        boolean register(String name,String pass) throws Exception {
            byte[] salt=new byte[16]; new SecureRandom().nextBytes(salt);
            SQLiteDatabase d=getWritableDatabase();
            android.content.ContentValues v=new android.content.ContentValues();
            v.put("username",name); v.put("salt",Base64.encodeToString(salt,Base64.NO_WRAP));
            v.put("password_hash",hash(pass,salt)); v.put("created_at",System.currentTimeMillis());
            return d.insert("accounts",null,v)!=-1;
        }
        boolean login(String name,String pass) throws Exception {
            Cursor c=getReadableDatabase().rawQuery("SELECT salt,password_hash FROM accounts WHERE username=? COLLATE NOCASE",new String[]{name});
            try {
                if(!c.moveToFirst()) return false;
                byte[] salt=Base64.decode(c.getString(0),Base64.NO_WRAP);
                return hash(pass,salt).equals(c.getString(1));
            } finally { c.close(); }
        }
    }

    private GradientDrawable shape(int color,int stroke){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(24);
        if(stroke!=0)d.setStroke(2,stroke); return d;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); t.setPadding(8,10,8,10);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private EditText field(String hint,boolean secret){
        EditText e=new EditText(this); e.setSingleLine(true); e.setHint(hint);
        e.setTextColor(Color.WHITE); e.setHintTextColor(0xffaa9bb8);
        e.setPadding(16,8,16,8); e.setBackground(shape(0xff21182d,0xff68408b));
        if(secret)e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else e.setInputType(InputType.TYPE_CLASS_TEXT);
        return e;
    }
    private void action(String title,Runnable run){
        TextView b=text(title,16,Color.WHITE,true); b.setBackground(shape(0xff54258a,accent));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,56); p.topMargin=12; form.addView(b,p);
        b.setOnClickListener(v->run.run());
    }
    private void showMessage(String s,boolean ok){
        message.setText(s); message.setTextColor(ok?0xff70e696:0xffff7777);
    }
    private void submit(){
        String u=username.getText().toString().trim();
        String p=password.getText().toString();
        if(!u.matches("[A-Za-z0-9_]{3,20}")){showMessage("نام کاربری باید ۳ تا ۲۰ حرف انگلیسی، عدد یا _ باشد.",false);return;}
        if(p.length()<8){showMessage("رمز عبور باید حداقل ۸ کاراکتر باشد.",false);return;}
        try{
            if(registerMode){
                if(db.register(u,p)){showMessage("حساب با موفقیت ساخته شد. اکنون وارد حساب شدی.",true);registerMode=false;refreshMode();}
                else showMessage("این نام کاربری قبلاً ثبت شده است.",false);
            }else{
                if(db.login(u,p)){showDashboard(u);}
                else showMessage("نام کاربری یا رمز عبور اشتباه است.",false);
            }
        }catch(Exception e){showMessage("خطا در ذخیره‌سازی حساب. دوباره تلاش کن.",false);}
    }
    private void refreshMode(){
        form.removeAllViews();
        form.addView(text(registerMode?"ساخت حساب جدید":"ورود به حساب",20,Color.WHITE,true));
        username=field("Username",false); form.addView(username,new LinearLayout.LayoutParams(-1,56));
        password=field("Password (minimum 8 characters)",true);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,56);p.topMargin=10;form.addView(password,p);
        action(registerMode?"CREATE ACCOUNT":"LOGIN",()->submit());
        action(registerMode?"Back to login":"Create new account",()->{registerMode=!registerMode;refreshMode();});
        message=text("",14,0xff70e696,false);form.addView(message);
        form.addView(text("حساب‌ها فعلاً روی همین دستگاه ذخیره می‌شوند.",12,0xffbca9cc,false));
    }

    private void addPanel(LinearLayout parent,String heading,String body){
        LinearLayout box=new LinearLayout(this); box.setOrientation(1); box.setPadding(16,12,16,12);
        box.setBackground(shape(0xff191225,0xff68408b));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=10;
        parent.addView(box,p);
        box.addView(text(heading,18,0xffd7a5ff,true));
        TextView detail=text(body,14,0xffe8e0ef,false); detail.setGravity(Gravity.RIGHT);
        box.addView(detail);
    }
    private void addTile(LinearLayout parent,String heading,String subtitle,Runnable click){
        TextView b=text(heading+"\n"+subtitle,16,Color.WHITE,true);
        b.setBackground(shape(0xff251735,0xff8d4bc1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=9;
        parent.addView(b,p); b.setOnClickListener(v->click.run());
    }
    private void showDashboard(String account){
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this); page.setOrientation(1);
        page.setPadding(18,22,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll); root=page;
        page.addView(text("♛",42,accent,true));
        page.addView(text("FASVORA",32,Color.WHITE,true));
        page.addView(text("DARK EMPIRE  •  ROLEPLAY",12,accent,true));
        addPanel(page,"خوش آمدی، "+account,"حساب کاربری محلی این دستگاه");
        addPanel(page,"وضعیت سرور","اتصال سرور هنوز پیکربندی نشده است. پس از تنظیم آدرس سرور، امکان اتصال واقعی فعال می‌شود.");
        addTile(page,"اتصال به سرور","CONNECT TO SERVER",()->new android.app.AlertDialog.Builder(this)
            .setTitle("اتصال به FASVORA")
            .setMessage("اتصال آنلاین هنوز راه‌اندازی نشده است. حساب فعلی فقط روی همین دستگاه ذخیره می‌شود.")
            .setPositiveButton("متوجه شدم",null).show());
        addPanel(page,"دسترسی سریع","بخش‌های اصلی برنامه");
        addTile(page,"پروفایل بازیکن","PLAYER PROFILE",()->showSection(account,"پروفایل","نام کاربری: "+account+"\nحساب فعلی: محلی روی این دستگاه"));
        addTile(page,"فروشگاه اسکین","SKIN SHOP",()->showSection(account,"فروشگاه اسکین","فروشگاه نمایشی آماده شده؛ خرید و موجودی آنلاین هنوز به سرویس امن سمت سرور نیاز دارد."));
        addTile(page,"اخبار و رویدادها","NEWS & EVENTS",()->showSection(account,"اخبار و رویدادها","اعلان‌های زنده پس از راه‌اندازی سرویس آنلاین نمایش داده می‌شوند."));
        addTile(page,"پشتیبانی","SUPPORT",()->showSection(account,"پشتیبانی","بخش پشتیبانی FASVORA"));
        addTile(page,"تنظیمات","SETTINGS",()->showSection(account,"تنظیمات","زبان فارسی و انگلیسی در نسخه‌های بعدی قابل تکمیل است."));
        addTile(page,"خروج از حساب","LOG OUT",()->{registerMode=false;setLoginScreen();});
        page.addView(text("FASVORA  •  PLAY ROLEPLAY BE LEGEND",11,0xffbca9cc,true));
    }
    private void showSection(String account,String title,String description){
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this); page.setOrientation(1); page.setPadding(20,24,20,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll);
        page.addView(text("♛",42,accent,true)); page.addView(text("FASVORA",30,Color.WHITE,true));
        addPanel(page,title,description);
        addTile(page,"بازگشت به داشبورد","BACK",()->showDashboard(account));
    }
    private void setLoginScreen(){
        ScrollView scroll=new ScrollView(this); root=new LinearLayout(this); root.setOrientation(1);
        root.setPadding(24,28,24,28); root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(root); setContentView(scroll);
        root.addView(text("♛",54,accent,true)); root.addView(text("FASVORA",36,Color.WHITE,true));
        root.addView(text("DARK EMPIRE  •  ROLEPLAY",13,accent,true));
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(16,16,16,16);
        card.setBackground(shape(0xff191225,accent)); LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.topMargin=24; root.addView(card,cp);
        card.addView(text("FASVORA ROLEPLAY",22,Color.WHITE,true)); card.addView(text("پنل حساب کاربری",15,accent,true));
        form=new LinearLayout(this); form.setOrientation(1); form.setPadding(0,12,0,0); card.addView(form); refreshMode();
    }
\n    @Override public void onCreate(Bundle state){
        super.onCreate(state); db=new Accounts(this);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        ScrollView scroll=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);
        root.setPadding(24,28,24,28);root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(root);setContentView(scroll);
        root.addView(text("♛",54,accent,true));root.addView(text("FASVORA",36,Color.WHITE,true));
        root.addView(text("DARK EMPIRE  •  ROLEPLAY",13,accent,true));
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(16,16,16,16);
        card.setBackground(shape(0xff191225,accent));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=24;root.addView(card,cp);
        card.addView(text("FASVORA ROLEPLAY",22,Color.WHITE,true));
        card.addView(text("پنل حساب کاربری",15,accent,true));
        form=new LinearLayout(this);form.setOrientation(1);form.setPadding(0,12,0,0);card.addView(form);
        refreshMode();
        root.addView(text("ACCOUNT  •  PROFILE  •  COMMUNITY",12,0xffc8bdd5,true));
    }
    @Override protected void onDestroy(){if(db!=null)db.close();super.onDestroy();}
}
