package com.asad.onyx;
import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import java.util.*;

/** The call: listen, think, speak, repeat. Runs with the screen off. */
public class CallService extends Service {
  interface Ui { void state(String s); void line(String s); }
  static Ui ui;
  static boolean running;
  static volatile boolean hangup;
  private final Handler main = new Handler(Looper.getMainLooper());
  private SpeechRecognizer ear;
  private TextToSpeech voice;
  private PowerManager.WakeLock lock;
  private boolean alive;

  public IBinder onBind(Intent i) { return null; }

  public int onStartCommand(Intent i, int f, int id) {
    if (i == null || "end".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
    if (alive) {
      if ("skip".equals(i.getAction()) && voice.isSpeaking()) { voice.stop(); later(); }
      return START_NOT_STICKY;
    }
    alive = running = true;
    hangup = false;
    getSystemService(NotificationManager.class).createNotificationChannel(
      new NotificationChannel("call", "ONYX call", NotificationManager.IMPORTANCE_LOW));
    PendingIntent end = PendingIntent.getService(this, 1, new Intent(this, CallService.class).setAction("end"), PendingIntent.FLAG_IMMUTABLE);
    startForeground(1, new Notification.Builder(this, "call").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("ONYX is on a call")
      .addAction(new Notification.Action.Builder(null, "End call", end).build()).build());
    lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "onyx:call");
    lock.acquire();
    ear = SpeechRecognizer.createSpeechRecognizer(this);
    ear.setRecognitionListener(new RecognitionListener() {
      public void onResults(Bundle b) {
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (r == null || r.isEmpty()) later(); else heard(r.get(0));
      }
      public void onError(int e) { later(); }
      public void onReadyForSpeech(Bundle b) { show("Listening…"); }
      public void onBeginningOfSpeech() {}
      public void onRmsChanged(float v) { OrbView.mic = Math.max(0, Math.min(1, (v + 2) / 12)); }
      public void onBufferReceived(byte[] b) {}
      public void onEndOfSpeech() {}
      public void onPartialResults(Bundle b) {}
      public void onEvent(int t, Bundle b) {}
    });
    voice = new TextToSpeech(this, status -> {
      if (!alive) return;
      if (status != TextToSpeech.SUCCESS) { show("Voice engine not found"); return; }
      voice.setLanguage(Locale.forLanguageTag(Brain.prefs(this).getString("lang", "ur-PK")));
      voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        public void onStart(String u) {}
        public void onDone(String u) { if (hangup) main.post(CallService.this::stopSelf); else later(); }
        public void onError(String u) { later(); }
      });
      listen();
    });
    return START_NOT_STICKY;
  }

  private void show(String s) { if (ui != null) ui.state(s); }

  private void later() { main.removeCallbacksAndMessages(null); main.postDelayed(this::listen, 600); }

  private void listen() {
    if (!alive || voice.isSpeaking()) return;
    ear.cancel();
    ear.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Brain.prefs(this).getString("lang", "ur-PK")));
  }

  private void heard(String said) {
    if (ui != null) ui.line("You: " + said);
    show("Thinking…");
    new Thread(() -> {
      String r;
      try { r = Brain.ask(this, said); } catch (Exception e) { r = "I could not get a reply. Check your internet, API key and model."; }
      String reply = r;
      main.post(() -> {
        if (!alive) return;
        if (ui != null) ui.line("ONYX: " + reply);
        show("Speaking…");
        String spoken = reply.length() > 3500 ? reply.substring(0, 3500) : reply;
        String tag = spoken.matches("(?s).*[\\u0600-\\u06FF].*") ? "ur-PK" : spoken.matches("(?s).*[\\u0900-\\u097F].*") ? "hi-IN" : "en-US";
        voice.setLanguage(Locale.forLanguageTag(tag));
        if (voice.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "r") != TextToSpeech.SUCCESS) later();
      });
    }).start();
  }

  public void onDestroy() {
    alive = running = false;
    main.removeCallbacksAndMessages(null);
    if (ear != null) ear.destroy();
    if (voice != null) voice.shutdown();
    if (lock != null && lock.isHeld()) lock.release();
    show("Call ended");
  }
}
