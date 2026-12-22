package com.asad.onyx;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity implements CallService.Ui {
  private TextView status, log;
  private Button call;
  private LinearLayout chat;
  private OrbView orb;

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = column();
    root.setBackgroundColor(0xFF07090F);
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView title = text(root, "ONYX");
    title.setTextColor(0xFFF1F5F9); title.setTextSize(28); title.setLetterSpacing(.4f);
    status = text(root, "Ready");
    orb = new OrbView(this);
    orb.setOnClickListener(v -> { if (CallService.running) startService(new Intent(this, CallService.class).setAction("skip")); });
    root.addView(orb, new LinearLayout.LayoutParams(-1, 0, 1.3f));
    chat = column();
    ScrollView scroll = new ScrollView(this);
    log = new TextView(this); log.setTextColor(0xFFCBD5E1); log.setTextSize(16);
    scroll.addView(log);
    log.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> scroll.fullScroll(View.FOCUS_DOWN));
    chat.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    EditText in = field(chat, "Type a message", "");
    button(chat, "Send", v -> {
      String q = in.getText().toString().trim();
      if (q.isEmpty()) return;
      in.setText(""); line("You: " + q);
      new Thread(() -> {
        String r;
        try { r = Brain.ask(this, q); } catch (Exception e) { r = "Error: " + e.getMessage(); }
        String reply = r;
        runOnUiThread(() -> line("ONYX: " + reply));
      }).start();
    });
    root.addView(chat, new LinearLayout.LayoutParams(-1, 0, 1));
    call = button(root, "", v -> toggle());
    call.setTextColor(0xFFFFFFFF); call.setTextSize(18);
    button(root, "Settings", v -> settings());
    setContentView(root);
  }

  protected void onResume() {
    super.onResume();
    CallService.ui = this;
    chat.setVisibility(Brain.prefs(this).getBoolean("chat", true) ? View.VISIBLE : View.GONE);
    state(CallService.running ? "On a call" : "Ready");
  }

  protected void onDestroy() { if (CallService.ui == this) CallService.ui = null; super.onDestroy(); }

  public void state(String s) {
    runOnUiThread(() -> {
      status.setText(s);
      orb.mode = !CallService.running ? 0 : s.startsWith("Think") ? 2 : s.startsWith("Speak") ? 3 : 1;
      paintCall();
    });
  }
  private void paintCall() {
    call.setText(CallService.running ? "End call" : "Start call");
    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
    bg.setColor(CallService.running ? 0xFFDC2626 : 0xFF0284C7); bg.setCornerRadius(dp(30));
    call.setBackground(bg);
  }
  public void line(String s) { runOnUiThread(() -> log.append(s + "\n\n")); }

  private void toggle() {
    Intent i = new Intent(this, CallService.class);
    if (CallService.running) { stopService(i); return; }
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) {
      requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"}, 1);
      return;
    }
    startForegroundService(i);
    CallService.running = true;
    state("Connecting…");
  }

  private void settings() {
    SharedPreferences s = Brain.prefs(this);
    LinearLayout box = column();
    Spinner provider = spinner(box, Arrays.asList(Brain.NAMES));
    EditText key = field(box, "API key", "");
    key.setInputType(129);
    Spinner model = spinner(box, new ArrayList<>());
    provider.setSelection(s.getInt("provider", 0));
    provider.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      public void onItemSelected(AdapterView<?> a, View v, int p, long id) {
        key.setText(s.getString("key" + p, ""));
        String m = s.getString("model" + p, "");
        fill(model, m.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(m)));
      }
      public void onNothingSelected(AdapterView<?> a) {}
    });
    button(box, "Load models (first is recommended)", v -> {
      int p = provider.getSelectedItemPosition();
      String k = key.getText().toString().trim();
      new Thread(() -> {
        try {
          List<String> list = Brain.models(p, k);
          runOnUiThread(() -> { if (provider.getSelectedItemPosition() == p) fill(model, list); });
        } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "Check your key or internet", 1).show()); }
      }).start();
    });
    EditText lang = field(box, "You speak (ur-PK, en-US, hi-IN)", s.getString("lang", "ur-PK"));
    EditText hook = field(box, "Google Sheet web app URL", s.getString("hook", ""));
    CheckBox research = check(box, "Web research (Gemini only)", s.getBoolean("research", true));
    CheckBox show = check(box, "Show chat", s.getBoolean("chat", true));
    button(box, "Allow phone control", v -> {
      requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 2);
      startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        android.net.Uri.parse("package:" + getPackageName())));
    });
    button(box, "Clear memory and history", v -> { s.edit().remove("memory").remove("history").apply(); log.setText(""); });
    ScrollView sc = new ScrollView(this); sc.addView(box);
    new AlertDialog.Builder(this).setTitle("ONYX settings").setView(sc).setNegativeButton("Close", null)
      .setPositiveButton("Save", (d, w) -> {
        int p = provider.getSelectedItemPosition();
        SharedPreferences.Editor e = s.edit().putInt("provider", p).putString("key" + p, key.getText().toString().trim())
          .putString("lang", lang.getText().toString().trim()).putString("hook", hook.getText().toString().trim())
          .putBoolean("research", research.isChecked()).putBoolean("chat", show.isChecked());
        if (model.getSelectedItem() != null) e.putString("model" + p, model.getSelectedItem().toString());
        e.apply();
        chat.setVisibility(show.isChecked() ? View.VISIBLE : View.GONE);
      }).show();
  }

  private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
  private LinearLayout column() {
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(14), dp(14), dp(14)); return l;
  }
  private TextView text(ViewGroup p, String s) {
    TextView t = new TextView(this); t.setText(s); t.setTextColor(0xFF7DD3FC); t.setTextSize(18); t.setGravity(Gravity.CENTER); p.addView(t); return t;
  }
  private Button button(ViewGroup p, String s, View.OnClickListener l) {
    Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setOnClickListener(l); p.addView(b); return b;
  }
  private EditText field(ViewGroup p, String hint, String value) {
    EditText e = new EditText(this); e.setHint(hint); e.setText(value); e.setSingleLine(); p.addView(e); return e;
  }
  private CheckBox check(ViewGroup p, String s, boolean on) {
    CheckBox c = new CheckBox(this); c.setText(s); c.setChecked(on); p.addView(c); return c;
  }
  private Spinner spinner(ViewGroup p, List<String> items) {
    Spinner s = new Spinner(this); fill(s, new ArrayList<>(items)); p.addView(s); return s;
  }
  private void fill(Spinner s, List<String> items) {
    s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
  }
}
