package com.savior.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private Brain brain;
    private LinearLayout chat;
    private ScrollView scroll;
    private EditText input;
    private TextView wake;
    private boolean listening, wakeAsked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        brain = new Brain();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(16, 18, 24));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(14), dp(12), dp(10));
        top.addView(text("Savior", 22, Color.WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        wake = (TextView) button("", Color.rgb(48, 54, 68), new View.OnClickListener() {
            public void onClick(View v) { toggleWake(); }
        });
        top.addView(wake);
        root.addView(top);

        scroll = new ScrollView(this);
        chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        chat.setPadding(dp(12), 0, dp(12), dp(8));
        scroll.addView(chat);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(10));
        input = new EditText(this);
        input.setHint("Type here");
        input.setHintTextColor(Color.rgb(130, 136, 150));
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(round(Color.rgb(32, 36, 46)));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) { send(); return true; }
        });
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("Send", Color.rgb(48, 54, 68), new View.OnClickListener() {
            public void onClick(View v) { send(); }
        }));
        bar.addView(button("\ud83c\udfa4 Talk", Color.rgb(76, 100, 230), new View.OnClickListener() {
            public void onClick(View v) { listen(); }
        }));
        root.addView(bar);
        setContentView(root);
        showWake(WakeService.running);
        bubble("Hi, I'm Savior. Type, tap Talk, or turn on Hey Savior at the top.\n\nTry:\n\u2022 open WhatsApp\n\u2022 how's my phone\n\u2022 battery\n\u2022 why so hot\n\u2022 storage\n\u2022 take a photo", false);
        onWake(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); onWake(i); }

    @Override protected void onResume() {
        super.onResume();
        showWake(WakeService.running);
        if (!listening) tellService(WakeService.RESUME);
    }

    private void onWake(Intent i) {
        if (i == null || !i.getBooleanExtra("wake", false)) return;
        i.removeExtra("wake");
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        listen();
    }

    private void tellService(String action) {
        if (!WakeService.running) return;
        try { startForegroundService(new Intent(this, WakeService.class).setAction(action)); }
        catch (Exception ignored) { }
    }

    private void showWake(boolean on) { wake.setText(on ? "Hey Savior: ON" : "Hey Savior: OFF"); }

    private void toggleWake() {
        if (WakeService.running) {
            stopService(new Intent(this, WakeService.class));
            WakeService.running = false;
            showWake(false);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            wakeAsked = true;
            List<String> need = new ArrayList<String>();
            need.add(Manifest.permission.RECORD_AUDIO);
            if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(need.toArray(new String[0]), 2);
            return;
        }
        startForegroundService(new Intent(this, WakeService.class));
        showWake(true);
        bubble("Hey Savior is on. The first start takes a few seconds.", false);
        if (!Settings.canDrawOverlays(this)) {
            bubble("So I can pop up when you call me, turn on \"Display over other apps\" for Savior on the next screen, then come back.", false);
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
            catch (Exception ignored) { }
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        if (req != 2 || !wakeAsked) return;
        wakeAsked = false;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) toggleWake();
        else bubble("I need the microphone to hear you.", false);
    }

    private void send() {
        String s = input.getText().toString().trim();
        if (s.length() == 0) return;
        input.setText("");
        handle(s);
    }

    private void listen() {
        if (listening) return;
        listening = true;
        tellService(WakeService.PAUSE);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to Savior");
        try { startActivityForResult(i, 1); }
        catch (Exception e) {
            listening = false;
            tellService(WakeService.RESUME);
            bubble("This phone has no speech-to-text ready. Install or turn on the Google app, or type instead.", false);
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 1) return;
        listening = false;
        if (res != RESULT_OK || data == null) return;
        ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r != null && !r.isEmpty()) handle(r.get(0));
    }

    private void handle(String said) {
        bubble(said, true);
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        List<String> names = new ArrayList<String>();
        for (ResolveInfo a : apps) names.add(a.loadLabel(pm).toString());

        String what = brain.understand(said);
        int named = Brain.findApp(said, names);
        boolean question = what.equals(Brain.BATTERY) || what.equals(Brain.HEAT) || what.equals(Brain.STORAGE)
                || what.equals(Brain.RAM) || what.equals(Brain.PHONE);

        if (named >= 0 && (Brain.saysOpen(said) || !question)) { open(apps.get(named), names.get(named)); return; }
        if (Brain.saysOpen(said) && (what.equals(Brain.OPEN) || what.equals(Brain.NONE))) {
            bubble("I can't find that app. Say its name the way it shows on your home screen.", false); return;
        }
        if (what.equals(Brain.CHAT)) openFirst(apps, names, "whatsapp", "telegram", "wechat", "messages");
        else if (what.equals(Brain.VIDEO)) openFirst(apps, names, "youtube", "tiktok");
        else if (what.equals(Brain.CAMERA)) {
            try { startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); bubble("Opening camera.", false); }
            catch (Exception e) { openFirst(apps, names, "camera"); }
        }
        else if (what.equals(Brain.BATTERY)) bubble(battery(), false);
        else if (what.equals(Brain.HEAT)) bubble(heat(), false);
        else if (what.equals(Brain.STORAGE)) bubble(storage(), false);
        else if (what.equals(Brain.RAM)) bubble(ram(), false);
        else if (what.equals(Brain.PHONE)) bubble(battery() + "\n\n" + heat() + "\n\n" + storage() + "\n\n" + ram(), false);
        else if (what.equals(Brain.HELLO)) bubble("Yes, I'm here. I can open your apps and check your battery, heat, storage and RAM.", false);
        else if (what.equals(Brain.OPEN)) bubble("Which app? For example: open WhatsApp.", false);
        else bubble("I don't understand that yet.", false);
    }

    private void open(ResolveInfo a, String name) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(a.activityInfo.packageName, a.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); bubble("Opening " + name + ".", false); }
        catch (Exception e) { bubble("I couldn't open " + name + ".", false); }
    }

    private void openFirst(List<ResolveInfo> apps, List<String> names, String... wanted) {
        for (String w : wanted)
            for (int i = 0; i < names.size(); i++)
                if (Brain.clean(names.get(i)).replace(" ", "").startsWith(w)) { open(apps.get(i), names.get(i)); return; }
        bubble("I can't find an app for that.", false);
    }

    private Intent power() { return registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }

    private String battery() {
        Intent p = power();
        if (p == null) return "Battery: I can't read it.";
        int level = p.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, p.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        int status = p.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        return "🔋 Battery: " + level + "%" + (charging ? " (charging)" : level <= 20 ? " (low, charge soon)" : "");
    }

    private String heat() {
        Intent p = power();
        int t = p == null ? 0 : p.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        if (t <= 0) return "Heat: I can't read it.";
        float c = t / 10f;
        String note = c >= 43 ? "Hot. Stop heavy apps and charging for a while." : c >= 38 ? "Warm." : "Normal.";
        return "🌡️ Battery temperature: " + String.format(Locale.US, "%.1f", c) + "°C\n" + note;
    }

    private String storage() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        double free = s.getAvailableBytes() / 1e9, total = s.getTotalBytes() / 1e9;
        return "💾 Storage: " + String.format(Locale.US, "%.1f GB free of %.0f GB", free, total)
                + (free < total * 0.1 ? "\nAlmost full." : "");
    }

    private String ram() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
        return "⚡ RAM: " + String.format(Locale.US, "%.1f GB free of %.1f GB", m.availMem / 1e9, m.totalMem / 1e9)
                + (m.lowMemory ? "\nVery low. Close some apps." : "");
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(18));
        return g;
    }

    private View button(String label, int color, View.OnClickListener l) {
        TextView t = text(label, 15, Color.WHITE);
        t.setBackground(round(color));
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(8);
        t.setLayoutParams(p);
        return t;
    }

    private void bubble(String s, boolean mine) {
        TextView t = text(s, 16, Color.WHITE);
        t.setBackground(round(mine ? Color.rgb(76, 100, 230) : Color.rgb(32, 36, 46)));
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = dp(8);
        p.gravity = mine ? Gravity.END : Gravity.START;
        if (mine) p.leftMargin = dp(48); else p.rightMargin = dp(48);
        chat.addView(t, p);
        scroll.post(new Runnable() { public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
    }
}
