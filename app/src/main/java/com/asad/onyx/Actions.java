package com.asad.onyx;
import android.app.Activity;
import android.app.SearchManager;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.*;

/** Phone control. Returns "" on success, otherwise a short note for the user. */
class Actions {
  static String run(Context c, String type, String v) {
    if (!(c instanceof Activity) && !Settings.canDrawOverlays(c)) return " (allow phone control in Settings)";
    try {
      Intent i = null;
      if (type.equals("ALARM")) {
        String[] t = v.split(":");
        i = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(t[0].trim()))
          .putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(t[1].trim())).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
      } else if (type.equals("TIMER")) {
        i = new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Integer.parseInt(v)).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
      } else if (type.equals("SEARCH")) {
        i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, v);
      } else if (type.equals("DIAL")) {
        String number = v.matches("[+0-9 -]+") ? v : contact(c, v);
        if (number == null) return " (contact not found)";
        i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
      } else {
        PackageManager pm = c.getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
          if (r.loadLabel(pm).toString().toLowerCase().contains(v.toLowerCase())) {
            i = pm.getLaunchIntentForPackage(r.activityInfo.packageName);
            break;
          }
        if (i == null) return " (app not found)";
      }
      c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      return "";
    } catch (Exception e) { return " (that action failed)"; }
  }

  static String contact(Context c, String name) {
    try (Cursor q = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", new String[]{"%" + name + "%"}, null)) {
      return q != null && q.moveToFirst() ? q.getString(0) : null;
    }
  }
}
