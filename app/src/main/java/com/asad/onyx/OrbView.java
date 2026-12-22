package com.asad.onyx;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Living voice core. mode: 0 idle, 1 listening, 2 thinking, 3 speaking. */
class OrbView extends View {
  int mode;
  static volatile float mic;
  private float level, phase;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path = new Path();
  private final RectF box = new RectF();
  private static final int[] COLORS = {0xFF64748B, 0xFF38BDF8, 0xFFA78BFA, 0xFF2DD4BF};

  OrbView(Context c) { super(c); }

  protected void onDraw(Canvas g) {
    float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) * .68f;
    if (r <= 0) return;
    float target = mode == 1 ? mic : mode == 3 ? .5f + .4f * (float) Math.sin(phase * 3.1f) : mode == 2 ? .25f : .08f;
    level += (target - level) * .15f;
    phase += mode == 2 ? .09f : .05f;
    int color = COLORS[mode], rgb = color & 0xFFFFFF;

    float glow = r * (1.25f + level * .2f);
    p.setStyle(Paint.Style.FILL);
    p.setShader(new RadialGradient(cx, cy, glow, new int[]{0x66000000 | rgb, 0x22000000 | rgb, rgb}, null, Shader.TileMode.CLAMP));
    g.drawCircle(cx, cy, glow, p);
    p.setShader(null);

    p.setStyle(Paint.Style.STROKE);
    p.setStrokeCap(Paint.Cap.ROUND);
    for (int k = 0; k < 3; k++) {
      float rr = r * (1f - k * .12f) + level * r * .06f;
      box.set(cx - rr, cy - rr, cx + rr, cy + rr);
      p.setColor(color); p.setAlpha(220 - k * 60); p.setStrokeWidth(7 - k * 2);
      float turn = (float) Math.toDegrees(phase) * (k == 1 ? -.7f : .45f + k * .2f);
      for (int a = 0; a < 3; a++) g.drawArc(box, turn + a * 120, 65 + level * 40, false, p);
    }

    p.setStrokeWidth(3);
    float w = r * .7f;
    for (int k = 0; k < 6; k++) {
      path.reset();
      for (int i = 0; i <= 80; i++) {
        float t = i / 80f, env = (float) Math.sin(Math.PI * t);
        float y = cy + env * env * (float) Math.sin(t * 13 + phase * 3 + k * .45f) * r * (.04f + level * .42f) * (1 - k * .12f);
        if (i == 0) path.moveTo(cx - w, y); else path.lineTo(cx - w + 2 * w * t, y);
      }
      p.setColor(color); p.setAlpha(240 - k * 36);
      g.drawPath(path, p);
    }
    postInvalidateOnAnimation();
  }
}
