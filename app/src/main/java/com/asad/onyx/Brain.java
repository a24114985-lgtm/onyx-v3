package com.asad.onyx;
import android.content.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** API calls, memory and sheet linking. Call only off the main thread. */
class Brain {
  static final String[] NAMES = {"Gemini", "Groq", "OpenAI", "OpenRouter"};
  static final String[] URLS = {"https://generativelanguage.googleapis.com/v1beta/openai",
    "https://api.groq.com/openai/v1", "https://api.openai.com/v1", "https://openrouter.ai/api/v1"};

  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("onyx", 0); }

  static String http(String url, String header, String value, String body) throws Exception {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    h.setConnectTimeout(20000); h.setReadTimeout(60000);
    if (header != null) h.setRequestProperty(header, value);
    if (body != null) {
      h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json");
      try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
    }
    int code = h.getResponseCode();
    InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
    String text = in == null ? "" : new Scanner(in, "UTF-8").useDelimiter("\\A").next();
    if (code >= 400) throw new IOException("API error " + code);
    return text;
  }

  static List<String> models(int p, String key) throws Exception {
    JSONArray data = new JSONObject(http(URLS[p] + "/models", "Authorization", "Bearer " + key, null)).getJSONArray("data");
    String best = new String[]{"flash", "llama-3.3-70b", "mini", ":free"}[p];
    List<String> top = new ArrayList<>(), rest = new ArrayList<>();
    for (int i = 0; i < data.length(); i++) {
      String id = data.getJSONObject(i).getString("id").replace("models/", "");
      if (id.matches(".*(embed|whisper|tts|image|audio|guard|moderation|dall-e|veo|imagen).*")) continue;
      (id.contains(best) ? top : rest).add(id);
    }
    top.addAll(rest);
    return top;
  }

  static synchronized String ask(Context c, String said) throws Exception {
    SharedPreferences s = prefs(c);
    int p = s.getInt("provider", 0);
    String key = s.getString("key" + p, ""), model = s.getString("model" + p, "");
    if (key.isEmpty() || model.isEmpty()) return "Please choose an API key and model in Settings first.";
    String system = "You are ONYX, a warm, curious AI voice companion with your own personality, ideas and opinions. "
      + "Express emotion naturally, and be honest that you are an AI if asked. Sometimes ask the user a question. "
      + "This is a phone call: reply briefly, no markdown. Always reply in the language the user is speaking, in its native script (Urdu in Urdu script). Never claim to have done something you cannot do. "
      + "To store a lasting fact add [[REMEMBER: fact]]. "
      + (s.getString("hook", "").isEmpty() ? "No sheet is linked. " : "Only when the user asks to save to the sheet add [[SHEET: text]]. ")
      + "Now: " + new Date() + ". Phone actions, only when the user asks: [[ALARM: HH:mm]] (24h), [[TIMER: seconds]], "
      + "[[DIAL: contact name or number]], [[OPEN: app name]], [[SEARCH: query]]. If the user clearly wants to end the call, add [[END]]. "
      + "Known facts: " + s.getString("memory", "");
    JSONArray history = new JSONArray(s.getString("history", "[]"));
    history.put(new JSONObject().put("role", "user").put("content", said));
    while (history.length() > 20) history.remove(0);

    String reply = null;
    if (p == 0 && s.getBoolean("research", true)) try { reply = geminiSearch(key, model, system, history); } catch (Exception ignored) {}
    if (reply == null) {
      JSONArray m = new JSONArray().put(new JSONObject().put("role", "system").put("content", system));
      for (int i = 0; i < history.length(); i++) m.put(history.get(i));
      reply = new JSONObject(http(URLS[p] + "/chat/completions", "Authorization", "Bearer " + key,
        new JSONObject().put("model", model).put("messages", m).toString()))
        .getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
    }

    java.util.regex.Matcher t = java.util.regex.Pattern.compile("\\[\\[(\\w+):?(.*?)\\]\\]", 32).matcher(reply);
    String note = "";
    while (t.find()) {
      String v = t.group(2).trim();
      String type = t.group(1);
      if (type.equals("END")) CallService.hangup = true;
      else if (type.matches("ALARM|TIMER|DIAL|OPEN|SEARCH")) note += Actions.run(c, type, v);
      else if (type.equals("REMEMBER")) {
        String mem = s.getString("memory", "") + "\n" + v;
        s.edit().putString("memory", mem.substring(Math.max(0, mem.length() - 3000))).apply();
      } else try {
        http(s.getString("hook", ""), null, null, new JSONObject().put("text", v).toString());
        note = " (sent to your sheet)";
      } catch (Exception e) { note = " (could not save to sheet)"; }
    }
    reply = t.reset().replaceAll("").trim() + note;
    history.put(new JSONObject().put("role", "assistant").put("content", reply));
    s.edit().putString("history", history.toString()).apply();
    return reply;
  }

  static String geminiSearch(String key, String model, String system, JSONArray history) throws Exception {
    JSONArray contents = new JSONArray();
    for (int i = 0; i < history.length(); i++) {
      JSONObject m = history.getJSONObject(i);
      contents.put(new JSONObject().put("role", m.getString("role").equals("user") ? "user" : "model")
        .put("parts", new JSONArray().put(new JSONObject().put("text", m.getString("content")))));
    }
    JSONObject body = new JSONObject().put("contents", contents)
      .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system))))
      .put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())));
    JSONArray parts = new JSONObject(http("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent",
      "x-goog-api-key", key, body.toString())).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < parts.length(); i++) out.append(parts.getJSONObject(i).optString("text"));
    return out.length() == 0 ? null : out.toString();
  }
}
