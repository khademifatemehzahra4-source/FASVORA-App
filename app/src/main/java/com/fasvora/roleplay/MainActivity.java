package com.fasvora.roleplay;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import android.media.MediaPlayer;
import android.net.Uri;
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
    private MediaPlayer themePlayer;

    private static class Accounts extends SQLiteOpenHelper {
        Accounts(Context c){super(c,"fasvora_accounts.db",null,2);}
        public void onCreate(SQLiteDatabase d){
            d.execSQL("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL COLLATE NOCASE UNIQUE, salt TEXT NOT NULL, password_hash TEXT NOT NULL, created_at INTEGER NOT NULL, role TEXT NOT NULL DEFAULT 'PLAYER')");
            createGameTables(d);
        }
        private void createGameTables(SQLiteDatabase d){
            d.execSQL("CREATE TABLE IF NOT EXISTS player_data (account_id INTEGER PRIMARY KEY, cash INTEGER NOT NULL DEFAULT 5000, bank INTEGER NOT NULL DEFAULT 10000, faction TEXT NOT NULL DEFAULT 'شهروند', rank TEXT NOT NULL DEFAULT 'شهروند', level INTEGER NOT NULL DEFAULT 1, xp INTEGER NOT NULL DEFAULT 0)");
            d.execSQL("CREATE TABLE IF NOT EXISTS transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id INTEGER NOT NULL, kind TEXT NOT NULL, amount INTEGER NOT NULL, note TEXT NOT NULL, created_at INTEGER NOT NULL)");
            d.execSQL("CREATE TABLE IF NOT EXISTS chat_messages (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id INTEGER NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL)");
        }
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){
            if(oldV<2){
                d.execSQL("ALTER TABLE accounts ADD COLUMN role TEXT NOT NULL DEFAULT 'PLAYER'");
                d.execSQL("UPDATE accounts SET role='OWNER' WHERE id=(SELECT MIN(id) FROM accounts)");
                createGameTables(d);
            }
        }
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
            Cursor count=d.rawQuery("SELECT COUNT(*) FROM accounts",null);
            boolean first=false; try{if(count.moveToFirst())first=count.getInt(0)==0;}finally{count.close();}
            v.put("role",first?"OWNER":"PLAYER");
            long id=d.insert("accounts",null,v);
            if(id==-1)return false;
            ensureProfile(name); return true;
        }
        boolean login(String name,String pass) throws Exception {
            Cursor c=getReadableDatabase().rawQuery("SELECT salt,password_hash FROM accounts WHERE username=? COLLATE NOCASE",new String[]{name});
            try{if(!c.moveToFirst())return false; byte[] salt=Base64.decode(c.getString(0),Base64.NO_WRAP); return hash(pass,salt).equals(c.getString(1));}
            finally{c.close();}
        }
        private long accountId(String name){
            Cursor c=getReadableDatabase().rawQuery("SELECT id FROM accounts WHERE username=? COLLATE NOCASE",new String[]{name});
            try{return c.moveToFirst()?c.getLong(0):-1;}finally{c.close();}
        }
        void ensureProfile(String name){
            long id=accountId(name); if(id<0)return;
            android.content.ContentValues v=new android.content.ContentValues();
            v.put("account_id",id); v.put("cash",5000); v.put("bank",10000);
            v.put("faction","شهروند"); v.put("rank","شهروند"); v.put("level",1); v.put("xp",0);
            getWritableDatabase().insertWithOnConflict("player_data",null,v,SQLiteDatabase.CONFLICT_IGNORE);
        }
        String role(String name){
            Cursor c=getReadableDatabase().rawQuery("SELECT role FROM accounts WHERE username=? COLLATE NOCASE",new String[]{name});
            try{return c.moveToFirst()?c.getString(0):"PLAYER";}finally{c.close();}
        }
        String[] stats(String name){
            ensureProfile(name); long id=accountId(name);
            Cursor c=getReadableDatabase().rawQuery("SELECT cash,bank,faction,rank,level,xp FROM player_data WHERE account_id=?",new String[]{String.valueOf(id)});
            try{if(!c.moveToFirst())return new String[]{"0","0","شهروند","شهروند","1","0"};
                return new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5)};}
            finally{c.close();}
        }
        void setFaction(String name,String faction,String rank){
            long id=accountId(name); if(id<0)return;
            android.content.ContentValues v=new android.content.ContentValues(); v.put("faction",faction); v.put("rank",rank);
            getWritableDatabase().update("player_data",v,"account_id=?",new String[]{String.valueOf(id)});
        }
        boolean work(String name){
            long id=accountId(name); if(id<0)return false;
            SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
            try{
                d.execSQL("UPDATE player_data SET cash=cash+1500, xp=xp+25 WHERE account_id=?",new Object[]{id});
                android.content.ContentValues v=new android.content.ContentValues();
                v.put("account_id",id); v.put("kind","JOB"); v.put("amount",1500); v.put("note","پاداش شغل آزمایشی"); v.put("created_at",System.currentTimeMillis());
                d.insert("transactions",null,v); d.setTransactionSuccessful(); return true;
            }finally{d.endTransaction();}
        }
        boolean bankMove(String name,long amount,boolean deposit){
            if(amount<=0)return false; long id=accountId(name); if(id<0)return false;
            SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
            try{
                String sql=deposit
                    ?"UPDATE player_data SET cash=cash-?, bank=bank+? WHERE account_id=? AND cash>=?"
                    :"UPDATE player_data SET bank=bank-?, cash=cash+? WHERE account_id=? AND bank>=?";
                d.execSQL(sql,new Object[]{amount,amount,id,amount});
                Cursor c=d.rawQuery("SELECT changes()",null); boolean changed=false;
                try{changed=c.moveToFirst()&&c.getInt(0)==1;}finally{c.close();}
                if(!changed)return false;
                android.content.ContentValues v=new android.content.ContentValues();
                v.put("account_id",id); v.put("kind",deposit?"DEPOSIT":"WITHDRAW");
                v.put("amount",amount); v.put("note",deposit?"واریز به بانک":"برداشت از بانک");
                v.put("created_at",System.currentTimeMillis()); d.insert("transactions",null,v);
                d.setTransactionSuccessful(); return true;
            }finally{d.endTransaction();}
        }
        String history(String name){
            long id=accountId(name); StringBuilder out=new StringBuilder();
            Cursor c=getReadableDatabase().rawQuery("SELECT kind,amount,note FROM transactions WHERE account_id=? ORDER BY id DESC LIMIT 15",new String[]{String.valueOf(id)});
            try{while(c.moveToNext())out.append(c.getString(2)).append(" • ").append(c.getString(1)).append(" $").append("\n");}
            finally{c.close();}
            return out.length()==0?"هنوز تراکنشی ثبت نشده است.":out.toString();
        }
        void sendChat(String name,String body){
            long id=accountId(name); if(id<0)return;
            android.content.ContentValues v=new android.content.ContentValues(); v.put("account_id",id); v.put("body",body); v.put("created_at",System.currentTimeMillis());
            getWritableDatabase().insert("chat_messages",null,v);
        }
        String chatHistory(){
            StringBuilder out=new StringBuilder();
            Cursor c=getReadableDatabase().rawQuery("SELECT a.username,a.role,m.body FROM chat_messages m JOIN accounts a ON a.id=m.account_id ORDER BY m.id DESC LIMIT 40",null);
            try{while(c.moveToNext()){
                if("OWNER".equals(c.getString(1)))out.append("👑 OWNER | ");
                out.append(c.getString(0)).append(": ").append(c.getString(2)).append("\n");
            }}finally{c.close();}
            return out.length()==0?"هنوز پیامی ثبت نشده است.":out.toString();
        }
    }

    private int dp(float value){ return (int)(value*getResources().getDisplayMetrics().density+0.5f); }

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
        TextView b=text(title,18,Color.WHITE,true);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(70));
        b.setPadding(dp(18),dp(18),dp(18),dp(18));
        b.setBackground(shape(0xff54258a,accent));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(70));
        p.topMargin=dp(12); p.bottomMargin=dp(12);
        form.addView(b,p); b.setOnClickListener(v->run.run());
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
                if(db.login(u,p)){db.ensureProfile(u);showDashboard(u);}
                else showMessage("نام کاربری یا رمز عبور اشتباه است.",false);
            }
        }catch(Exception e){showMessage("خطا در ذخیره‌سازی حساب. دوباره تلاش کن.",false);}
    }
    private void refreshMode(){
        form.removeAllViews();
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(0,dp(22),0,dp(12));

        TextView heading=text(registerMode?"ساخت حساب جدید":"ورود به حساب",23,Color.WHITE,true);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.bottomMargin=dp(28);
        form.addView(heading,hp);

        TextView userLabel=text("نام کاربری",16,0xffd7a5ff,true);
        userLabel.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        userLabel.setPadding(dp(6),dp(8),dp(6),dp(8));
        form.addView(userLabel,new LinearLayout.LayoutParams(-1,-2));
        username=field("نام کاربری خود را وارد کن",false);
        username.setTextSize(17);
        username.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        username.setMinHeight(dp(70));
        LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(-1,dp(70));
        up.topMargin=dp(8); up.bottomMargin=dp(26);
        form.addView(username,up);

        TextView passLabel=text("رمز عبور",16,0xffd7a5ff,true);
        passLabel.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        passLabel.setPadding(dp(6),dp(8),dp(6),dp(8));
        form.addView(passLabel,new LinearLayout.LayoutParams(-1,-2));
        password=field("رمز عبور (حداقل ۸ کاراکتر)",true);
        password.setTextSize(17);
        password.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        password.setMinHeight(dp(70));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(70));
        pp.topMargin=dp(8); pp.bottomMargin=dp(28);
        form.addView(password,pp);

        action(registerMode?"ساخت حساب کاربری":"ورود به حساب",()->submit());
        action(registerMode?"بازگشت به صفحه ورود":"ساخت حساب جدید",()->{registerMode=!registerMode;refreshMode();});

        message=text("",15,0xff70e696,false);
        message.setMinHeight(dp(52));
        message.setLineSpacing(dp(3),1.08f);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);
        mp.topMargin=dp(16); mp.bottomMargin=dp(10);
        form.addView(message,mp);

        TextView local=text("حساب‌ها فعلاً روی همین دستگاه ذخیره می‌شوند.",13,0xffbca9cc,false);
        local.setGravity(Gravity.CENTER);
        local.setPadding(dp(4),dp(10),dp(4),dp(10));
        form.addView(local,new LinearLayout.LayoutParams(-1,-2));
    }

    private void addPanel(LinearLayout parent,String heading,String body){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(18),dp(16),dp(18),dp(16));
        box.setMinimumHeight(dp(84));
        box.setBackground(shape(0xff191225,0xff68408b));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(8); p.bottomMargin=dp(8);
        parent.addView(box,p);
        TextView titleView=text(heading,17,0xffd7a5ff,true);
        titleView.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        titleView.setPadding(dp(4),dp(4),dp(4),dp(8));
        box.addView(titleView,new LinearLayout.LayoutParams(-1,-2));
        TextView detail=text(body,14,0xffe8e0ef,false);
        detail.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        detail.setLineSpacing(dp(3),1.12f);
        detail.setPadding(dp(4),dp(4),dp(4),dp(4));
        box.addView(detail,new LinearLayout.LayoutParams(-1,-2));
    }
    private void addTile(LinearLayout parent,String heading,String subtitle,Runnable click){
        TextView b=text(heading+"\\n"+subtitle,16,Color.WHITE,true);
        b.setGravity(Gravity.CENTER); b.setIncludeFontPadding(true);
        b.setMinHeight(dp(82));
        b.setPadding(dp(18),dp(16),dp(18),dp(16));
        b.setLineSpacing(dp(5),1.08f);
        b.setBackground(shape(0xff251735,0xff8d4bc1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(8); p.bottomMargin=dp(8);
        parent.addView(b,p); b.setOnClickListener(v->click.run());
    }

    private void showCatalog(String account,String title,String[] rows){
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this); page.setOrientation(1); page.setPadding(18,22,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll);
        page.addView(text("♛",40,accent,true)); page.addView(text("FASVORA",30,Color.WHITE,true));
        addPanel(page,title,"راهنمای داخل اپ • نسخه نمایشی؛ اجرای فرمان‌ها باید توسط سرور تأیید شود.");
        for(String row:rows) addPanel(page,row.split("\\|",2)[0],row.contains("|")?row.split("\\|",2)[1]:"");
        addTile(page,"بازگشت به داشبورد","BACK",()->showDashboard(account));
    }
    private void showJobs(String account){
        String[] jobs={
            "پلیس | کارآموز ← افسر تازه‌کار ← افسر ← سرگروهبان ← ستوان ← کاپیتان ← معاون رئیس ← رئیس پلیس",
            "اورژانس | دانشجو ← امدادگر ← تکنسین ← پزشک ← پزشک ارشد ← سرپرست شیفت ← معاون رئیس ← رئیس اورژانس",
            "مکانیکی | کارآموز ← تعمیرکار ← مکانیک ارشد ← متخصص موتور ← سرپرست تعمیرگاه ← معاون رئیس ← رئیس مکانیکی",
            "تاکسی‌رانی | راننده آزمایشی ← راننده ← راننده ارشد ← راهنمای مسیر ← هماهنگ‌کننده ← معاون مدیر ← مدیر تاکسی‌رانی",
            "دولت | کارمند ← کارشناس ← مدیر بخش ← معاون وزیر ← وزیر ← معاون رئیس دولت ← رئیس دولت",
            "خبرنگاری | کارآموز ← خبرنگار ← خبرنگار ارشد ← سردبیر ← مدیر خبر ← معاون شبکه ← مدیر شبکه",
            "گروه خلافکار/گنگ | عضو تازه‌وارد ← عضو رسمی ← عضو ارشد ← سرگروه ← دست راست لیدر ← معاون لیدر ← لیدر",
            "ارتش | سرباز آموزشی ← سرباز ← سرجوخه ← گروهبان ← ستوان ← سروان ← سرگرد ← فرمانده",
            "FBI | کارآموز تحقیقاتی ← مأمور تازه‌کار ← مأمور ویژه ← بازپرس ارشد ← سرپرست پرونده ← معاون مدیر ← مدیر FBI (ورود فقط پس از ارتش و پلیس)",
            "دادگستری | کارآموز حقوقی ← کارشناس ← بازپرس ← دادستان ← معاون دادستان کل ← دادستان کل",
            "قاضی | کارآموز قضایی ← قاضی پایه ← قاضی ارشد ← رئیس شعبه ← رئیس دادگاه",
            "دادگاه | منشی دادگاه ← مسئول ثبت ← مدیر جلسات ← مدیر بایگانی ← رئیس اداری دادگاه",
            "مدیک/بیمارستان | دانشجو ← امدادگر ← تکنسین ← پزشک ← پزشک ارشد ← سرپرست شیفت ← معاون رئیس ← رئیس اورژانس",
            "راننده کامیون | راننده آزمایشی ← راننده ← راننده ارشد ← سرپرست ناوگان",
            "شهروند/تاجر | فروشنده ← کسبه رسمی ← تاجر ← مدیر کسب‌وکار",
            "مشاور املاک | کارآموز ← مشاور ← مشاور ارشد ← ارزیاب ← مدیر دفتر",
            "خلبان و هواپیمایی | کارآموز پرواز ← کمک‌خلبان ← خلبان ← کاپیتان ← مدیر عملیات",
            "آتش‌نشانی | کارآموز ← آتش‌نشان ← آتش‌نشان ارشد ← سرگروه ← فرمانده ایستگاه",
            "لجستیک و انبارداری | کارگر انبار ← مسئول بارگیری ← هماهنگ‌کننده ← مدیر لجستیک",
            "رسانه و تلویزیون | دستیار تولید ← تصویربردار ← مجری ← تهیه‌کننده ← مدیر شبکه"
        };
        showCatalog(account,"شغل‌ها و رتبه‌بندی",jobs);
    }
    private void showUserCommands(String account){
        String[] commands={
            "/help | نمایش راهنمای فرمان‌ها",
            "/stats | نمایش آمار و وضعیت شخصیت",
            "/profile | نمایش پروفایل بازیکن",
            "/inventory | نمایش وسایل و موجودی",
            "/report [متن] | ارسال گزارش به تیم پشتیبانی",
            "/rules | نمایش قوانین سرور",
            "/time | نمایش ساعت و زمان بازی",
            "/gps [مکان] | مسیریابی به مکان‌های مجاز",
            "/pay [id] [مبلغ] | انتقال وجه طبق محدودیت‌های سرور",
            "/job | نمایش شغل و رتبه فعلی",
            "/faction | نمایش اطلاعات گروه یا سازمان",
            "/rank | نمایش رتبه و شرایط ارتقا"
        };
        showCatalog(account,"دستورهای بازیکنان",commands);
    }
    private void showAdminCommands(String account){
        String[] commands={
            "/a [متن] | چت مخصوص مدیران",
            "/spec [id] | مشاهده وضعیت بازیکن برای رسیدگی",
            "/goto [id] | رفتن به موقعیت بازیکن با مجوز لازم",
            "/gethere [id] | انتقال بازیکن با ثبت دلیل",
            "/warn [id] [دلیل] | ثبت اخطار رسمی",
            "/mute [id] [مدت] [دلیل] | محدودیت چت با ثبت گزارش",
            "/kick [id] [دلیل] | اخراج طبق قوانین",
            "/ban [id] [مدت] [دلیل] | محرومیت با ثبت لاگ",
            "/jail [id] [مدت] [دلیل] | زندان مدیریتی طبق قوانین",
            "/unban [نام] | لغو محرومیت با سطح دسترسی مجاز",
            "/setrank [id] [رتبه] | تغییر رتبه فقط با مجوز بالاتر",
            "/announce [متن] | پیام رسمی سرور"
        };
        showCatalog(account,"دستورهای ادمین‌ها",commands);
    }

    private void showProfile(String account){
        String[] p=db.stats(account); String role=db.role(account);
        String tag="OWNER".equals(role)?"\n👑 OWNER | مالک اصلی":"\nبازیکن";
        showSection(account,"پروفایل شخصیت","نام: "+account+tag+"\nفکشن: "+p[2]+"\nرتبه: "+p[3]+"\nسطح: "+p[4]+"\nامتیاز تجربه: "+p[5]+"\nپول نقد: "+p[0]+"\nبانک: "+p[1]+"\n\nاطلاعات این نسخه فقط روی همین دستگاه ذخیره می‌شود.");
    }
    private void showEconomy(String account){
        String[] p=db.stats(account);
        ScrollView scroll=new ScrollView(this); LinearLayout page=new LinearLayout(this);
        page.setOrientation(1); page.setPadding(18,20,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll);
        page.addView(text("کیف پول و بانک",25,Color.WHITE,true));
        addPanel(page,"موجودی نقد","$"+p[0]); addPanel(page,"موجودی بانک","$"+p[1]);
        addTile(page,"واریز به بانک","DEPOSIT",()->bankDialog(account,true));
        addTile(page,"برداشت از بانک","WITHDRAW",()->bankDialog(account,false));
        addTile(page,"سوابق تراکنش","TRANSACTION HISTORY",()->showSection(account,"سوابق مالی",db.history(account)));
        addTile(page,"بازگشت","BACK",()->showDashboard(account));
    }
    private void bankDialog(String account,boolean deposit){
        EditText amount=field("مبلغ به عدد",false); amount.setInputType(InputType.TYPE_CLASS_NUMBER);
        new android.app.AlertDialog.Builder(this).setTitle(deposit?"واریز به بانک":"برداشت از بانک").setView(amount)
            .setNegativeButton("لغو",null).setPositiveButton("تأیید",(d,w)->{
                try{
                    long value=Long.parseLong(amount.getText().toString().trim());
                    boolean ok=db.bankMove(account,value,deposit);
                    new android.app.AlertDialog.Builder(this).setMessage(ok?"تراکنش با موفقیت ثبت شد.":"مبلغ نامعتبر است یا موجودی کافی نیست.")
                        .setPositiveButton("باشه",(x,y)->showEconomy(account)).show();
                }catch(Exception e){new android.app.AlertDialog.Builder(this).setMessage("مبلغ واردشده معتبر نیست.").setPositiveButton("باشه",null).show();}
            }).show();
    }
    private void showFaction(String account){
        final String[] factions={"شهروند","پلیس","FBI","مدیک","آتش‌نشانی","ارتش","دولت","خبرنگاری","مکانیکی","تاکسی‌رانی"};
        new android.app.AlertDialog.Builder(this).setTitle("انتخاب فکشن آزمایشی")
            .setItems(factions,(d,which)->{
                String faction=factions[which]; db.setFaction(account,faction,"عضو آزمایشی");
                new android.app.AlertDialog.Builder(this).setMessage("فکشن محلی روی این دستگاه به‌روزرسانی شد. این انتخاب تأیید استخدام یا دسترسی واقعی نیست.")
                    .setPositiveButton("باشه",(x,y)->showProfile(account)).show();
            }).setNegativeButton("لغو",null).show();
    }
    private void showChat(String account){
        ScrollView scroll=new ScrollView(this); LinearLayout page=new LinearLayout(this);
        page.setOrientation(1); page.setPadding(18,20,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll);
        page.addView(text("چت محلی FASVORA",24,Color.WHITE,true));
        addPanel(page,"پیام‌ها",db.chatHistory());
        addTile(page,"ارسال پیام","SEND MESSAGE",()->{
            EditText body=field("پیام خود را بنویس",false);
            new android.app.AlertDialog.Builder(this).setTitle("پیام جدید").setView(body)
                .setNegativeButton("لغو",null).setPositiveButton("ارسال",(d,w)->{
                    String value=body.getText().toString().trim();
                    if(!value.isEmpty()&&value.length()<=300){db.sendChat(account,value);showChat(account);}
                }).show();
        });
        addTile(page,"بازگشت","BACK",()->showDashboard(account));
    }
    private void doWork(String account){
        boolean ok=db.work(account);
        new android.app.AlertDialog.Builder(this).setMessage(ok?"پاداش آزمایشی ۱۵۰۰ دلار ثبت شد.":"ثبت فعالیت انجام نشد.")
            .setPositiveButton("باشه",(d,w)->showEconomy(account)).show();
    }
    private void showDashboard(String account){
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this); page.setOrientation(1);
        page.setPadding(18,22,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll); root=page;
        ImageView crest=new ImageView(this);
        crest.setImageResource(R.drawable.emblem_art);
        crest.setAdjustViewBounds(true);
        crest.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams crestParams=new LinearLayout.LayoutParams(-1,132);
        crestParams.bottomMargin=8;
        page.addView(crest,crestParams);
        page.addView(text("FASVORA",32,Color.WHITE,true));
        page.addView(text("DARK EMPIRE  •  ROLEPLAY",12,accent,true));
        ImageView hero=new ImageView(this);
        hero.setImageResource(R.drawable.dashboard_art);
        hero.setAdjustViewBounds(false);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,190);
        heroParams.topMargin=14; heroParams.bottomMargin=12;
        page.addView(hero,heroParams);
        String ownerMark="OWNER".equals(db.role(account))?"  👑 OWNER | مالک اصلی":"";
        addPanel(page,"خوش آمدی، "+account+ownerMark,"حساب کاربری محلی این دستگاه");
        addPanel(page,"وضعیت سرور","اتصال سرور هنوز پیکربندی نشده است. پس از تنظیم آدرس سرور، امکان اتصال واقعی فعال می‌شود.");
        addTile(page,"اتصال به سرور","CONNECT TO SERVER",()->new android.app.AlertDialog.Builder(this)
            .setTitle("اتصال به FASVORA")
            .setMessage("اتصال آنلاین هنوز راه‌اندازی نشده است. حساب فعلی فقط روی همین دستگاه ذخیره می‌شود.")
            .setPositiveButton("متوجه شدم",null).show());
        addPanel(page,"دسترسی سریع","بخش‌های اصلی برنامه");
        addTile(page,"پروفایل بازیکن","PLAYER PROFILE",()->showProfile(account));
        addTile(page,"اقتصاد و بانک","WALLET & BANK",()->showEconomy(account));
        addTile(page,"فکشن و رتبه آزمایشی","FACTION & RANK",()->showFaction(account));
        addTile(page,"چت محلی","LOCAL CHAT",()->showChat(account));
        addTile(page,"گوشی و مخاطبین","IN-GAME PHONE",()->showPhone(account));
        addTile(page,"کارت پزشکی و بیماری‌ها","MEDICAL ID",()->showMedicalCard(account));
        addTile(page,"ناوگان و پارکینگ فکشن‌ها","FACTION VEHICLES",()->showVehicleFleet(account));
        addTile(page,"مسیر عضویت ارتش، پلیس و FBI","FACTION CAREER PATH",()->showCareerPath(account));
        addTile(page,"دسترسی رتبه‌ها و چت فکشن","RANK PERMISSIONS & FACTION CHAT",()->showFactionPermissions(account));
        addTile(page,"پاسپورت و مدارک","PASSPORT & ID",()->showPassport(account));
        addTile(page,"دستورهای اختصاصی شغل‌ها","JOB COMMANDS",()->showJobCommands(account));
        addTile(page,"فروشگاه اسکین","SKIN SHOP",()->showSection(account,"فروشگاه اسکین","فروشگاه نمایشی آماده شده؛ خرید و موجودی آنلاین هنوز به سرویس امن سمت سرور نیاز دارد."));
        addTile(page,"قوانین و سیستم‌های سرور","SERVER DESIGN",()->showServerDesign(account));
        addTile(page,"شغل‌ها و رتبه‌بندی","JOBS & RANKS",()->showJobs(account));
        addTile(page,"انجام فعالیت شغلی آزمایشی","WORK • +$1500",()->doWork(account));
        addTile(page,"راهنمای دستورهای بازیکنان","PLAYER COMMANDS",()->showUserCommands(account));
        addTile(page,"راهنمای دستورهای ادمین‌ها","ADMIN COMMANDS",()->showAdminCommands(account));
        addTile(page,"اخبار دولتی و اطلاعیه‌ها","GOVERNMENT NEWS",()->showGovernmentNews(account));
        addTile(page,"مناطق فکشن‌ها و مجوز ورود","FACTION ZONES & ACCESS",()->showZones(account));
        addTile(page,"پشتیبانی و پیام به ادمین","ADMIN SUPPORT",()->showSupport(account));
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
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        root.setPadding(22,20,22,30);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);

        ImageView crest=new ImageView(this);
        crest.setImageResource(R.drawable.emblem_art);
        crest.setAdjustViewBounds(true);
        crest.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams crestParams=new LinearLayout.LayoutParams(-1,126);
        crestParams.bottomMargin=8;
        root.addView(crest,crestParams);

        TextView brand=text("FASVORA",32,Color.WHITE,true);
        root.addView(brand,new LinearLayout.LayoutParams(-1,-2));
        TextView tagline=text("DARK EMPIRE  •  ROLEPLAY",12,accent,true);
        LinearLayout.LayoutParams tagParams=new LinearLayout.LayoutParams(-1,-2);
        tagParams.bottomMargin=18;
        root.addView(tagline,tagParams);

        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24),dp(26),dp(24),dp(28));
        card.setBackground(shape(0xff191225,accent));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.topMargin=dp(12);
        cp.bottomMargin=16;
        root.addView(card,cp);

        card.addView(text("FASVORA ROLEPLAY",21,Color.WHITE,true),
            new LinearLayout.LayoutParams(-1,-2));
        card.addView(text("پنل حساب کاربری",14,accent,true),
            new LinearLayout.LayoutParams(-1,-2));

        form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(0,dp(18),0,0);
        card.addView(form,new LinearLayout.LayoutParams(-1,-2));
        refreshMode();
    }

    private void startIntro(){
        try{
            themePlayer=MediaPlayer.create(this,R.raw.empire_theme);
            if(themePlayer!=null){themePlayer.setLooping(true);themePlayer.setVolume(0.35f,0.35f);themePlayer.start();}
            VideoView video=new VideoView(this);
            video.setBackgroundColor(bg);
            setContentView(video);
            video.setVideoURI(Uri.parse("android.resource://"+getPackageName()+"/"+R.raw.intro));
            video.setOnCompletionListener(mp->setLoginScreen());
            video.setOnErrorListener((mp,what,extra)->{setLoginScreen();return true;});
            video.start();
        }catch(Exception e){setLoginScreen();}
    }


    private void showZones(String account){
        String[] rows={
            "سطح عمومی | فضاهای شهری و مکان‌های عمومی؛ ورود آزاد طبق قوانین عمومی سرور.",
            "سطح محدود | مناطق کاری و فکشن؛ ورود اعضای مجاز یا بازیکنانی که مجوز معتبر و زمان‌دار گرفته‌اند.",
            "سطح فوق‌محدود | پایگاه‌ها، اتاق‌های امنیتی و مناطق حساس؛ فقط نقش‌ها و رتبه‌های مشخص یا مجوز ویژه تأییدشده.",
            "درخواست ورود | /requestaccess [Faction] [Reason] برای ارسال درخواست همراه دلیل به مسئولان منطقه.",
            "بررسی درخواست | /accessapprove [ID] برای تأیید و /accessdeny [ID] برای رد درخواست توسط لیدر یا جانشین مجاز.",
            "فهرست و وضعیت | /accesslist و /accessinfo [ID] برای دیدن درخواست‌ها و جزئیات مجوز.",
            "مجوز منطقه | /fpermit، /fpermitlist، /fpermitaccept [ID]، /fpermitdeny [ID]، /fpermitrevoke [ID] و /fpermitstatus؛ این فرمان‌ها در پیاده‌سازی نهایی زیر یک سامانه واحد مدیریت می‌شوند.",
            "قوانین امنیتی | مجوز باید محدوده، سطح منطقه، دلیل، صادرکننده و زمان انقضا داشته باشد؛ ورود و خروج و تصمیم‌ها در سرور لاگ می‌شوند.",
            "عدم دسترسی | تلاش برای ورود بدون مجوز معتبر رد می‌شود؛ نمایش این راهنما به‌تنهایی مجوز ورود صادر نمی‌کند."
        };
        showCatalog(account,"مناطق فکشن‌ها و سامانه مجوز ورود",rows);
    }
    private void showGovernmentNews(String account){
        String[] rows={
            "انتشار سراسری | خبرها و اطلاعیه‌های دولتی برای تمام بازیکنان آنلاین نمایش داده می‌شوند.",
            "خبر رسمی دولت | /govnews [Text] انتشار خبر عادی توسط مقام دولتی مجاز.",
            "اطلاعیه مهم | /govannounce [Text] انتشار اطلاعیه مهم برای همه بازیکنان آنلاین.",
            "خبر فوری | /govurgent [Text] انتشار پیام فوری با نمایش برجسته برای همه بازیکنان آنلاین.",
            "مشاهده خبرها | /news نمایش خبرهای جاری و /newsarchive مشاهده آرشیو.",
            "خبر فکشن | /fnews [Text] انتشار خبر داخلی فقط برای اعضای همان فکشن.",
            "مدیریت خبر | /newsdelete [ID] حذف خبر فقط با مجوز و ثبت دلیل؛ سوابق انتشار و تغییرات در لاگ نگهداری می‌شوند.",
            "اطلاعات انتشار | هر خبر باید متن، سمت منتشرکننده، تاریخ و ساعت داشته باشد.",
            "کنترل دسترسی | فقط نقش‌های تعیین‌شده دولت اجازه انتشار اخبار رسمی دارند؛ سایر بازیکنان صرفاً خبرها را مشاهده می‌کنند.",
            "وضعیت اتصال | این صفحه در نسخه فعلی راهنمای قابلیت است؛ انتشار زنده پس از اتصال API امن و پیاده‌سازی سرویس سمت سرور فعال می‌شود."
        };
        showCatalog(account,"اخبار دولتی و اطلاعیه‌های سراسری",rows);
    }

    private void showPhone(String account){
        String[] items={
            "تماس | تماس با بازیکن‌های آنلاین پس از اتصال سرویس تلفن",
            "پیامک | ارسال و دریافت پیام خصوصی با فیلتر ضداسپم",
            "مخاطبین | ذخیره مخاطب‌های داخل بازی",
            "بانک | نمایش موجودی و تراکنش‌ها پس از اتصال امن به سرور",
            "GPS | مسیریابی به مکان‌های عمومی و شغلی",
            "تنظیمات | زنگ، حالت سکوت و حریم خصوصی"
        };
        showCatalog(account,"گوشی داخل بازی",items);
    }
    private void showPassport(String account){
        String[] items={
            "نام شخصیت | "+account,
            "پاسپورت واحد | هر حساب فقط یک پاسپورت اصلی و یک شناسه یکتا دارد؛ پاسپورت تکراری صادر نمی‌شود",
            "شماره پاسپورت | شناسه یکتایی که سرور هنگام ساخت حساب/شخصیت اصلی تولید می‌کند",
            "شماره تلفن | شماره مجازی داخل بازی که سرور تخصیص می‌دهد",
            "تاریخ صدور | زمان ساخت شخصیت در سرور",
            "شغل و رتبه | اطلاعات رسمی شغلی بازیکن",
            "مجوزها | گواهینامه رانندگی و مجوزهای قابل دریافت",
            "سوابق | سوابق قانونی و اداری قابل مشاهده برای خود بازیکن",
            "وضعیت قضایی | احضاریه، پرونده دادگاه یا وضعیت بازداشت در صورت وجود"
        };
        showCatalog(account,"پاسپورت و مدارک هویتی",items);
    }
    private void showMedicalCard(String account){
        String[] rows={
            "کارت پزشکی | کارت نمایشی شخصیت؛ اطلاعات واقعی پزشکی افراد در این اپ ذخیره نمی‌شود",
            "نمایش به پزشک | بازیکن می‌تواند کارت را هنگام مراجعه به مدیک نشان دهد",
            "وضعیت بیماری | فقط وضعیت‌های داستانی و غیرواقعی بازی با سطح شدت ثبت می‌شوند",
            "درمان | پزشک پس از بررسی، هزینه را اعلام می‌کند؛ درمان فقط با تأیید بیمار و ثبت تراکنش انجام می‌شود",
            "حریم خصوصی | کارت فقط با رضایت بازیکن به پزشک نمایش داده می‌شود؛ دسترسی اضطراری باید ثبت و محدود باشد"
        };
        showCatalog(account,"کارت پزشکی شخصیت",rows);
    }
    private void showVehicleFleet(String account){
        String[] rows={
            "پلیس | خودروهای گشتی و هلیکوپتر سازمانی؛ تحویل از پارکینگ پلیس با رتبه مجاز",
            "مدیک | آمبولانس و خودرو امدادی؛ پارکینگ بیمارستان",
            "ارتش | ناوگان پایگاه و هلیکوپتر سازمانی؛ دسترسی بر اساس رتبه و شیفت",
            "FBI | خودروهای تحقیقاتی و هلیکوپتر سازمانی؛ دسترسی مأموران مجاز",
            "مکانیکی | یدک‌کش و خودرو خدماتی؛ پارکینگ تعمیرگاه",
            "تاکسی‌رانی | تاکسی‌های سازمانی؛ پارکینگ شرکت",
            "دولت و خبرنگاری | خودروهای اداری و رسانه‌ای؛ پارکینگ اختصاصی",
            "گنگ‌ها | پارکینگ گروهی با مجوز لیدر و محدودیت رتبه",
            "فرمان‌های ناوگان | /fleet /vehicle /returnvehicle /garage؛ همه تحویل‌ها و بازگشت‌ها باید سمت سرور ثبت شوند"
        };
        showCatalog(account,"خودروها، هلیکوپترها و پارکینگ‌ها",rows);
    }
    private void showFactionPermissions(String account){
        String[] rows={
            "دسترسی رتبه‌ای | هر رتبه فقط وظایف و فرمان‌های تعیین‌شده برای همان سطح را دارد؛ همه دستورات در سرور کنترل می‌شوند.",
            "عضوگیری | فقط لیدر و جانشین یا رتبه ارشدِ دارای مجوز می‌تواند عضو جدید دعوت کند.",
            "اخراج از فکشن | فقط لیدر یا جانشین مجاز می‌تواند عضو را با ثبت دلیل از فکشن خارج کند.",
            "چت متنی | اعضای همان فکشن با /f یا /factionchat پیام اختصاصی می‌فرستند.",
            "بی‌سیم اختصاصی | هر فکشن کانال رادیویی جداگانه و شناسه فرکانس مخصوص خود را دارد؛ اعضا با /radio روشن/خاموش و /freq مشاهده کانال مجاز خود از بی‌سیم استفاده می‌کنند.",
            "فرمان‌های بی‌سیم | /radio روشن یا خاموش‌کردن • /freq مشاهده کانال • /r [متن] ارسال پیام رادیویی • /radiohelp راهنما؛ تغییر فرکانس فقط برای مسئولان مجاز و از طریق مدیریت فکشن ممکن است.",
            "مکالمه صوتی | /voice ورود به کانال صوتی فکشن و /ptt حالت فشردن برای صحبت؛ فقط اعضای همان فکشن مجازند.",
            "تفکیک کانال‌ها | پلیس، مدیک، ارتش، FBI، دولت، مکانیکی، تاکسی، خبرنگاری و هر گنگ کانال مستقل دارند؛ پیام رادیویی به فکشن‌های دیگر نمی‌رسد مگر کانال مشترک مجاز تعریف شود.",
            "حریم خصوصی | مجوز میکروفون با انتخاب کاربر فعال می‌شود؛ بی‌صداکردن و گزارش سوءاستفاده وجود دارد و ضبط خودکار مکالمات انجام نمی‌شود.",
            "امنیت | دعوت، اخراج، ارتقا و دسترسی صوتی باید سمت سرور بررسی و در گزارش مدیریتی ثبت شوند."
        };
        showCatalog(account,"دسترسی رتبه‌ها و چت فکشن",rows);
    }

    private void showCareerPath(String account){
        String[] rows={
            "ورود به پلیس | ابتدا تکمیل دوره و سابقه ارتش؛ سپس ثبت درخواست استخدام پلیس و قبولی در ارزیابی",
            "ورود به FBI | سابقه قابل قبول ارتش، سپس خدمت در پلیس، سپس آزمون و تأیید مدیر FBI",
            "استقلال قضایی | قاضی و دادگاه مستقل از فرماندهی پلیس و FBI هستند؛ حکم قضایی باید ثبت شود",
            "ارتقای Hybrid | سابقه فعالیت، آزمون یا ارزیابی و تأیید مسئول مجاز لازم است"
        };
        showCatalog(account,"مسیرهای استخدام و ارتقا",rows);
    }

    private void showSupport(String account){
        LinearLayout layout=new LinearLayout(this); layout.setOrientation(1); layout.setPadding(20,20,20,20);
        layout.setBackgroundColor(bg);
        EditText subject=field("موضوع پیام",false); layout.addView(subject);
        EditText body=field("متن پیام برای تیم ادمین",false);
        body.setSingleLine(false); body.setMinLines(4); layout.addView(body);
        new android.app.AlertDialog.Builder(this).setTitle("ارسال درخواست پشتیبانی")
            .setView(layout).setNegativeButton("لغو",null)
            .setPositiveButton("ارسال", (d,w)->{
                String a=subject.getText().toString().trim(), b=body.getText().toString().trim();
                if(a.isEmpty()||b.isEmpty()){
                    new android.app.AlertDialog.Builder(this).setMessage("موضوع و متن پیام را کامل کن.").setPositiveButton("باشه",null).show();
                }else{
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("درخواست آماده شد")
                        .setMessage("در نسخه فعلی اتصال آنلاین فعال نیست؛ پیام هنوز به ادمین واقعی ارسال نشده است. پس از راه‌اندازی API امن، تیکت با شناسه و وضعیت پیگیری ثبت می‌شود.")
                        .setPositiveButton("متوجه شدم",null).show();
                }
            }).show();
    }
    private void showJobCommands(String account){
        String[] jobs={
            "پلیس | /duty شروع/پایان شیفت • /mdc بررسی پرونده • /ticket ثبت جریمه • /cuff دستبند • /escort همراهی متهم • /backup درخواست نیروی کمکی • /impound توقیف خودرو • /evidence ثبت مدرک",
            "اورژانس | /duty شروع/پایان شیفت • /heal درمان با مجوز و شرایط RP • /revive احیای مجاز • /medic درخواست آمبولانس • /carry حمل بیمار • /report ثبت گزارش درمان • /hospital انتقال به بیمارستان",
            "مکانیکی | /duty شروع/پایان شیفت • /repair تعمیر خودرو • /refuel سوخت‌رسانی • /tow یدک‌کش • /inspect بررسی فنی • /invoice صدور فاکتور • /workshop وضعیت تعمیرگاه",
            "تاکسی‌رانی | /duty شروع/پایان شیفت • /fare تعیین کرایه • /accept قبول درخواست سفر • /taxi درخواست تاکسی • /meter تاکسی‌متر • /route مسیر سفر • /taxilog ثبت سفر",
            "دولت | /duty شروع/پایان شیفت • /meeting جلسه رسمی • /law پیشنهاد قانون • /permit بررسی مجوز • /budget گزارش بودجه • /press نشست خبری • /appoint انتصاب با سطح دسترسی",
            "خبرنگاری | /duty شروع/پایان شیفت • /news انتشار خبر • /interview مصاحبه • /live پخش زنده • /headline تیتر خبر • /correction اصلاحیه • /presspass مجوز خبرنگاری",
            "پلیس | /duty شیفت • /mdc بررسی پرونده • /search [id] بازرسی موجودی طبق قانون و ثبت لاگ • /seize [id] [item] ضبط مورد غیرمجاز با دلیل • /license [id] بررسی مجوز • /ticket جریمه • /cuff دستبند • /escort همراهی متهم • /backup درخواست پشتیبانی • /impound توقیف خودرو • /evidence ثبت مدرک • /jail فقط با حکم معتبر",
            "اورژانس/مدیک | /duty شیفت • /medcard نمایش کارت پزشکی به پزشک • /diagnose ارزیابی داستانی بیمار • /treat [id] [fee] درمان با اعلام هزینه و تأیید بیمار • /heal درمان مجاز • /revive احیای مجاز • /ambulance اعزام آمبولانس • /hospital انتقال بیمار • /medreport ثبت گزارش",
            "مکانیکی | /duty • /repair تعمیر • /refuel سوخت‌رسانی • /tow یدک‌کش • /inspect بررسی فنی • /invoice فاکتور • /workshop تعمیرگاه • /parts قطعات",
            "تاکسی‌رانی | /duty • /fare کرایه • /accept قبول سفر • /taxi درخواست تاکسی • /meter تاکسی‌متر • /route مسیر • /taxilog سوابق سفر • /taxigarage پارکینگ تاکسی",
            "دولت | /duty • /meeting جلسه • /law پیشنهاد قانون • /permit مجوز • /budget بودجه • /press نشست خبری • /appoint انتصاب مجاز • /governmentgarage ناوگان دولت",
            "خبرنگاری | /duty • /news انتشار خبر • /interview مصاحبه • /live پخش زنده • /headline تیتر • /correction اصلاحیه • /presspass مجوز خبرنگاری • /media van خودروی رسانه",
            "همه فکشن‌ها | /f یا /factionchat چت متنی • /voice ورود به مکالمه صوتی فکشن • /ptt نگه‌داشتن برای صحبت • /voicemute بی‌صداکردن عضو طبق مجوز",
            "بی‌سیم فکشن | /radio روشن/خاموش • /freq کانال اختصاصی • /r [متن] پیام رادیویی • /radiohelp راهنما؛ هر فکشن کانال جداگانه و دسترسی کنترل‌شده دارد",
            "مدیریت فکشن | /members فهرست اعضا • /ranks رتبه‌ها • /invite دعوت فقط برای رتبه مجاز • /factionkick اخراج عضو فقط برای لیدر/جانشین با ثبت دلیل • /promote پیشنهاد ارتقا • /garage پارکینگ • /storage انبار",
            "گنگ‌ها | /faction • /members • /ranks • /invite • /promote پیشنهاد ارتقا • /garage پارکینگ اختصاصی • /storage انبار • /factionchat چت گروه • /territory وضعیت محدوده",
            "ارتش | /duty • /roster فهرست نیروها • /training برنامه آموزشی • /rank رتبه • /vehicle تحویل وسیله مجاز • /returnvehicle بازگرداندن وسیله • /garage پارکینگ پایگاه • /report گزارش خدمت",
            "FBI | /duty • /case پرونده • /investigate بررسی پرونده • /evidence ثبت مدرک • /interview مصاحبه رسمی • /warrant درخواست حکم قضایی • /backup پشتیبانی • /fleet ناوگان اختصاصی",
            "دادگستری | /case پرونده ارجاعی • /summon احضاریه • /review بررسی • /prosecutor درخواست دادستانی • /hearing جلسه • /verdict نتیجه مجاز • /archive بایگانی",
            "قاضی | /docket فهرست جلسات • /hearing جلسه • /review مستندات • /verdict رأی • /sentence حکم در چارچوب قوانین بازی",
            "قواعد رتبه‌ها | اعضای عادی وظایف پایه، رتبه‌های میانی مسئولیت‌های تخصصی و لیدر/جانشین مدیریت عضوگیری و اخراج را با ثبت دلیل دارند.",
            "دادگاه | /schedule برنامه جلسات • /summon احضاریه • /records بایگانی • /courtroom سالن دادگاه • /archive آرای ثبت‌شده",
            "راننده کامیون | /duty • /delivery شروع/پایان مأموریت • /load بارگیری مجاز • /unload تخلیه • /route مسیر • /truckgarage پارکینگ ناوگان",
            "تاجر | /business مدیریت کسب‌وکار • /stock موجودی فروشگاه • /sell فروش کالاهای مجاز • /invoice فاکتور • /businessbank حساب کسب‌وکار"
        };
        showCatalog(account,"راهنمای فرمان‌های هر شغل",jobs);
    }

    private void showServerDesign(String account){
        String[] policies={
            "سبک Serious RP | تعامل‌ها باید منطقی، قانون‌مند و هماهنگ با شخصیت داخل بازی باشند. رفتار خارج از نقش و سوءاستفاده از باگ‌ها طبق قوانین رسیدگی می‌شود.",
            "اقتصاد Fast | درآمد شغل‌ها و فعالیت‌ها سریع‌تر است؛ قیمت‌ها، پاداش‌ها و هزینه‌ها طوری تنظیم می‌شوند که پول ارزش خود را حفظ کند.",
            "ارتقای Hybrid | ارتقا بر پایه سابقه و فعالیت ثبت‌شده، ارزیابی یا آزمون متناسب با رتبه و تأیید مسئول مجاز انجام می‌شود.",
            "شفافیت مدیریتی | تغییر رتبه، جریمه و تصمیم‌های مهم باید دلیل و گزارش ثبت‌شده داشته باشند.",
            "عدالت رقابتی | خریدهای ظاهری نباید مزیت ناعادلانه در رقابت یا دسترسی مدیریتی ایجاد کنند."
        };
        showCatalog(account,"قوانین و سیستم‌های FASVORA",policies);
    }

    private void showCommands(String account,boolean admin){
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this); page.setOrientation(1); page.setPadding(18,20,18,24);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff190c2a,bg,0xff0d0818}));
        scroll.addView(page); setContentView(scroll);
        page.addView(text("FASVORA COMMAND CENTER",22,Color.WHITE,true));
        if(!admin){
            addPanel(page,"دستورهای بازیکنان","دستورهای عمومی قابل استفاده توسط بازیکنان");
            String[][] commands={
                {"/help","نمایش راهنمای دستورها"},{"/stats","نمایش آمار و مشخصات بازیکن"},
                {"/report","ارسال گزارش به تیم مدیریت"},{"/pm [id] [text]","ارسال پیام خصوصی"},
                {"/pay [id] [amount]","انتقال پول در صورت داشتن موجودی کافی"},{"/gps","نمایش راهنمای مسیرها"},
                {"/rules","مشاهده قوانین سرور"},{"/me [text]","نمایش کنش نقش‌آفرینی"},
                {"/do [text]","توصیف وضعیت در نقش‌آفرینی"},{"/inventory","نمایش وسایل بازیکن"},
                {"/shop","باز کردن فروشگاه"},{"/admins","نمایش مدیران آنلاین"},{"/job","راهنمای شغل‌ها"}
            };
            for(String[] c:commands)addPanel(page,c[0],c[1]);
        }else{
            addPanel(page,"دستورهای ادمین‌ها","این فهرست فقط مرجع است. اجرای دستورهای مدیریتی باید با سطح دسترسی تأییدشده در خود سرور انجام شود.");
            String[][] commands={
                {"/a [text]","چت مخصوص تیم مدیریت"},{"/kick [id] [reason]","اخراج بازیکن با ثبت دلیل"},
                {"/ban [id] [reason]","محروم‌سازی طبق قوانین و ثبت گزارش"},{"/mute [id] [minutes]","محدودکردن موقت چت"},
                {"/unmute [id]","برداشتن محدودیت چت"},{"/warn [id] [reason]","ثبت اخطار برای بازیکن"},
                {"/freeze [id]","توقف موقت حرکت بازیکن"},{"/jail [id] [duration] [reason]","انتقال بازیکن به زندان مدیریتی با ثبت دلیل و مدت"},
                {"/unjail [id]","آزادسازی بازیکن با ثبت دلیل"},{"/goto [id]","رفتن به موقعیت بازیکن"},
                {"/gethere [id]","انتقال بازیکن به مدیر"},{"/setskin [id] [skin]","تغییر اسکین طبق مجوز"},
                {"/setmoney [id] [amount]","تنظیم موجودی با ثبت لاگ"},{"/setadmin [id] [level]","تغییر سطح دسترسی توسط مالک مجاز"}
            };
            for(String[] c:commands)addPanel(page,c[0],c[1]);
            addPanel(page,"امنیت","نمایش این فهرست به‌تنهایی هیچ دسترسی مدیریتی ایجاد نمی‌کند. سرور باید هویت و سطح دسترسی هر مدیر را در هر درخواست بررسی کند.");
        }
        addTile(page,"بازگشت به داشبورد","BACK",()->showDashboard(account));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state); db=new Accounts(this);
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        // Open the login UI immediately; intro video must never block the first screen.
        setLoginScreen();
    }
    @Override protected void onDestroy(){if(themePlayer!=null){if(themePlayer.isPlaying())themePlayer.stop();themePlayer.release();themePlayer=null;} if(db!=null)db.close();super.onDestroy();}
}
