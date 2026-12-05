package dz.farsi.photohide;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.widget.Toast;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** One simple screen: is it on or off, and a button to turn it on. */
public class MainActivity extends Activity {

    private TextView status;
    private Button mainButton;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(24);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad * 2, pad, pad);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = text("Hide Photos", 28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);

        TextView sub = text("Hides profile pictures in WhatsApp and Viber.", 16);
        sub.setPadding(0, dp(8), 0, dp(24));
        box.addView(sub);

        status = text("", 22);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setPadding(0, 0, 0, dp(24));
        box.addView(status);

        mainButton = new Button(this);
        mainButton.setTextSize(18);
        mainButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        box.addView(mainButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));

        TextView help = text(
                "How to turn it on:\n\n"
                + "1. Tap the green button.\n"
                + "2. Find \"Hide Photos\" (it may be under \"Installed apps\" or \"Downloaded apps\").\n"
                + "3. Turn it on and tap \"Allow\".\n\n"
                + "If the switch is grey and will not turn on:\n"
                + "tap the button below, then tap ⋮ (top right) → \"Allow restricted settings\", "
                + "then do steps 1 to 3 again.", 15);
        help.setGravity(Gravity.START);
        help.setPadding(0, dp(28), 0, dp(12));
        box.addView(help);

        Button appInfo = new Button(this);
        appInfo.setText("Open app settings");
        appInfo.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        box.addView(appInfo, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView off = text("To stop hiding photos: tap the green button and turn it off.", 14);
        off.setPadding(0, dp(20), 0, 0);
        off.setTextColor(Color.GRAY);
        box.addView(off);

        TextView rep = text("If photos still show in Viber:\n"
                + "1. Tap \"Viber report\". Viber opens. Wait 3 seconds.\n"
                + "2. Come back here and tap \"Copy report\".\n"
                + "3. Paste it to Claude. (It has no names or messages.)", 14);
        rep.setGravity(Gravity.START);
        rep.setPadding(0, dp(28), 0, dp(8));
        box.addView(rep);

        Button startRep = new Button(this);
        startRep.setText("Viber report");
        startRep.setOnClickListener(v -> {
            HideService.lastReport = null;
            HideService.wantReport = true;
            Intent i = getPackageManager().getLaunchIntentForPackage("com.viber.voip");
            if (i != null) startActivity(i);
            else Toast.makeText(this, "Viber not found", Toast.LENGTH_LONG).show();
        });
        box.addView(startRep, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button copyRep = new Button(this);
        copyRep.setText("Copy report");
        copyRep.setOnClickListener(v -> {
            String r = HideService.lastReport;
            if (r == null) {
                Toast.makeText(this, "No report yet. Turn the app ON, then tap Viber report.", Toast.LENGTH_LONG).show();
                return;
            }
            HideService.wantReport = false;
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            cm.setPrimaryClip(ClipData.newPlainText("report", r));
            Toast.makeText(this, "Copied. Now paste it to Claude.", Toast.LENGTH_LONG).show();
        });
        box.addView(copyRep, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        scroll.addView(box);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = isServiceOn();
        status.setText(on ? "● ON — photos are hidden" : "● OFF");
        status.setTextColor(on ? 0xFF1B7F5B : 0xFFC62828);
        mainButton.setText(on ? "Turn off" : "Turn on");
        mainButton.setBackgroundColor(0xFF1B7F5B);
        mainButton.setTextColor(Color.WHITE);
    }

    private boolean isServiceOn() {
        String list = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list == null) return false;
        ComponentName me = new ComponentName(this, HideService.class);
        for (String s : list.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (me.equals(c)) return true;
        }
        return false;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xFF212121);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
