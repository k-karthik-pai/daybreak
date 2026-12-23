package com.kovlen.daybreak;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

final class Ui {
    static final int BG = 0xff15191d;
    static final int PANEL = 0xff20262b;
    static final int PANEL_UP = 0xff2c3339;
    static final int BORDER = 0xff323b43;
    static final int TEXT = 0xfff8f3eb;
    static final int MUTED = 0xffadb6bf;
    static final int AMBER = 0xffffca7e;
    static final int INK = 0xff292016;
    static final int RED = 0xffffa092;
    static final int FILL = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);

    private Ui() {}

    static int dp(Context context, float size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }

    @SuppressWarnings("deprecation")
    static void install(Activity activity, LinearLayout root) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            activity.getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, window) -> {
                android.graphics.Insets edge = window.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int ime = window.getInsets(WindowInsets.Type.ime()).bottom;
                root.setPadding(edge.left, edge.top, edge.right, Math.max(edge.bottom, ime));
                return window;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        root.setBackgroundColor(BG);
        activity.setContentView(root);
    }

    static TextView text(Context context, CharSequence content, float size, int color, Typeface font) {
        TextView text = new TextView(context);
        text.setText(content);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(font);
        text.setIncludeFontPadding(false);
        return text;
    }

    static TextView caption(Context context, String content, int color) {
        TextView text = text(context, content, 11, color, MEDIUM);
        text.setLetterSpacing(.15f);
        return text;
    }

    static LinearLayout column(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    static LinearLayout row(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    static void pad(View view, int left, int top, int right, int bottom) {
        Context c = view.getContext();
        view.setPadding(dp(c, left), dp(c, top), dp(c, right), dp(c, bottom));
    }

    static void add(LinearLayout container, View child) {
        container.addView(child, new LinearLayout.LayoutParams(FILL, WRAP));
    }

    static void gap(LinearLayout container, int size) {
        container.addView(new View(container.getContext()), new LinearLayout.LayoutParams(1, dp(container.getContext(), size)));
    }

    static void line(LinearLayout container) {
        View line = new View(container.getContext());
        line.setBackgroundColor(BORDER);
        container.addView(line, new LinearLayout.LayoutParams(FILL, dp(container.getContext(), 1)));
    }

    static GradientDrawable shape(Context context, int fill, int rounding, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, rounding));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static RippleDrawable ripple(Context context, int fill, int round, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x22ffffff), shape(context, fill, round, stroke),
                shape(context, Color.WHITE, round, Color.TRANSPARENT));
    }

    static TextView button(Context context, String label, boolean primary, Runnable action) {
        TextView button = text(context, label, 15, primary ? INK : TEXT, MEDIUM);
        button.setGravity(Gravity.CENTER);
        pad(button, 14, 12, 14, 12);
        button.setMinHeight(dp(context, 49));
        button.setBackground(ripple(context, primary ? AMBER : PANEL, 15, primary ? Color.TRANSPARENT : BORDER));
        onClick(button, action);
        return button;
    }

    static void onClick(View view, Runnable action) {
        view.setOnClickListener(ignored -> action.run());
        view.setFocusable(true);
    }

    static LinearLayout scroll(LinearLayout parent) {
        ScrollView scroll = new ScrollView(parent.getContext());
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout contents = column(parent.getContext());
        scroll.addView(contents, new ScrollView.LayoutParams(FILL, WRAP));
        parent.addView(scroll, new LinearLayout.LayoutParams(FILL, 0, 1));
        return contents;
    }

    static LinearLayout iconButton(Context context, String icon, String label, Runnable action) {
        LinearLayout button = row(context);
        button.setGravity(Gravity.CENTER);
        button.addView(new Glyph(context, icon, TEXT), new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
        button.setMinimumWidth(dp(context, 48));
        button.setMinimumHeight(dp(context, 48));
        button.setBackground(ripple(context, PANEL, 15, BORDER));
        button.setContentDescription(label);
        onClick(button, action);
        return button;
    }

    static Switch toggle(Context context, boolean checked) {
        Switch view = new Switch(context);
        int[][] states = {{android.R.attr.state_checked}, {}};
        view.setThumbTintList(new ColorStateList(states, new int[]{AMBER, 0xffa4aeb5}));
        view.setTrackTintList(new ColorStateList(states, new int[]{0xff80613d, 0xff4b555d}));
        view.setChecked(checked);
        view.setMinWidth(dp(context, 48));
        view.setMinHeight(dp(context, 48));
        return view;
    }

    static String time(Context context, long epoch) {
        return android.text.format.DateFormat.getTimeFormat(context).format(new Date(epoch));
    }

    static String alarmTime(Context context, Alarm alarm) {
        DateFormat formatter = android.text.format.DateFormat.getTimeFormat(context);
        Calendar time = Calendar.getInstance();
        time.clear();
        time.set(2024, Calendar.JANUARY, 15, alarm.hour, alarm.minute);
        return formatter.format(time.getTime());
    }

    static String date(long epoch, String pattern) {
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(epoch));
    }

    static String days(Alarm alarm) {
        if (alarm.days == 0) return "Once";
        if (alarm.days == 127) return "Every day";
        if (alarm.days == 31) return "Weekdays";
        if (alarm.days == 96) return "Weekends";
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        StringBuilder label = new StringBuilder();
        for (int index = 0; index < days.length; index++) {
            if ((alarm.days & (1 << index)) == 0) continue;
            if (label.length() > 0) label.append(" ");
            label.append(days[index]);
        }
        return label.toString();
    }

    static final class Glyph extends View {
        private static final int[] BAR_POSITIONS = {4, 8, 11, 16, 20};
        private final String icon;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Glyph(Context context) { this(context, "clock", AMBER); }

        Glyph(Context context, String icon, int color) {
            super(context);
            this.icon = icon;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(1.65f);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            float scale = Math.min(getWidth(), getHeight()) / 24f;
            canvas.translate((getWidth() - scale * 24) / 2, (getHeight() - scale * 24) / 2);
            canvas.scale(scale, scale);
            switch (icon) {
                case "sun":
                    canvas.drawArc(5, 7, 19, 21, 180, 180, false, paint);
                    canvas.drawLine(2, 14, 22, 14, paint);
                    canvas.drawLine(6, 18, 18, 18, paint);
                    canvas.drawLine(9, 21, 15, 21, paint);
                    canvas.drawLine(12, 3, 12, 4, paint);
                    canvas.drawLine(4, 7, 5, 8, paint);
                    canvas.drawLine(20, 7, 19, 8, paint);
                    break;
                case "clock":
                    canvas.drawCircle(12, 12, 8.3f, paint);
                    canvas.drawLine(12, 7.5f, 12, 12.3f, paint);
                    canvas.drawLine(12, 12.3f, 15.5f, 14, paint);
                    break;
                case "missions":
                    canvas.drawCircle(12, 12, 8.5f, paint);
                    canvas.drawCircle(12, 12, 3.8f, paint);
                    canvas.drawLine(12, 2, 12, 6, paint);
                    canvas.drawLine(12, 18, 12, 22, paint);
                    canvas.drawLine(2, 12, 6, 12, paint);
                    canvas.drawLine(18, 12, 22, 12, paint);
                    break;
                case "night":
                    canvas.drawArc(3, 3, 21, 21, 15, 240, false, paint);
                    canvas.drawArc(9, -2, 26, 15, 120, 95, false, paint);
                    canvas.drawLine(17, 3, 17, 9, paint);
                    canvas.drawLine(14, 6, 20, 6, paint);
                    break;
                case "settings":
                    for (int i = 0; i < 3; i++) {
                        int y = 6 + 6 * i;
                        int x = 8 + (i % 2) * 8;
                        canvas.drawLine(3, y, x - 2, y, paint);
                        canvas.drawLine(x + 2, y, 21, y, paint);
                        canvas.drawCircle(x, y, 2, paint);
                    }
                    break;
                case "back":
                    canvas.drawLine(5, 12, 19, 12, paint);
                    canvas.drawLine(5, 12, 11, 6, paint);
                    canvas.drawLine(5, 12, 11, 18, paint);
                    break;
                case "next":
                    canvas.drawLine(9, 6, 15, 12, paint);
                    canvas.drawLine(15, 12, 9, 18, paint);
                    break;
                case "MATH":
                    canvas.drawLine(3, 7, 11, 7, paint);
                    canvas.drawLine(7, 3, 7, 11, paint);
                    canvas.drawLine(13, 15, 21, 15, paint);
                    canvas.drawLine(13, 19, 21, 19, paint);
                    break;
                case "SHAKE":
                    canvas.drawRoundRect(8, 3, 16, 21, 2, 2, paint);
                    canvas.drawArc(2, 6, 8, 18, 112, 136, false, paint);
                    canvas.drawArc(16, 6, 22, 18, -68, 136, false, paint);
                    canvas.drawLine(11, 17, 13, 17, paint);
                    break;
                case "WALK":
                    canvas.drawOval(4, 3, 10, 13, paint);
                    canvas.drawLine(6, 16, 9, 16, paint);
                    canvas.drawOval(14, 8, 20, 18, paint);
                    canvas.drawLine(15, 21, 18, 21, paint);
                    break;
                case "SQUAT":
                    canvas.drawCircle(13, 5, 2, paint);
                    canvas.drawLine(12, 9, 6, 14, paint);
                    canvas.drawLine(11, 10, 20, 10, paint);
                    canvas.drawLine(6, 14, 15, 14, paint);
                    canvas.drawLine(15, 14, 12, 20, paint);
                    canvas.drawLine(12, 20, 17, 20, paint);
                    break;
                case "MEMORY":
                    for (int row = 0; row < 2; row++) for (int col = 0; col < 2; col++) {
                        int x = 4 + col * 9;
                        int y = 4 + row * 9;
                        canvas.drawRoundRect(x, y, x + 7, y + 7, 1.2f, 1.2f, paint);
                    }
                    break;
                case "TYPE":
                    canvas.drawLine(5, 5, 19, 5, paint);
                    canvas.drawLine(12, 5, 12, 20, paint);
                    canvas.drawLine(8, 20, 16, 20, paint);
                    break;
                case "BARCODE":
                    for (int x : BAR_POSITIONS) canvas.drawLine(x, 5, x, 19, paint);
                    break;
                case "PHOTO":
                    canvas.drawRoundRect(3, 6, 21, 19, 2, 2, paint);
                    canvas.drawCircle(12, 12.5f, 3.2f, paint);
                    canvas.drawLine(8, 4, 15, 4, paint);
                    break;
                case "HUNT":
                    canvas.drawCircle(8, 9, 5, paint);
                    canvas.drawCircle(16, 9, 5, paint);
                    canvas.drawCircle(12, 16, 5, paint);
                    break;
                case "HABIT":
                    canvas.drawCircle(12, 12, 10, paint);
                    canvas.drawLine(7, 12, 10, 15, paint);
                    canvas.drawLine(10, 15, 17, 8, paint);
                    break;
                case "TAP":
                    canvas.drawLine(5, 12, 10, 17, paint);
                    canvas.drawLine(10, 17, 19, 7, paint);
                    break;
                default:
                    canvas.drawCircle(12, 12, 8, paint);
                    canvas.drawLine(12, 8, 12, 12, paint);
            }
            canvas.restore();
        }
    }

    static FrameLayout artwork(Context c) {
        FrameLayout frame = new Sunrise(c);
        frame.setBackground(shape(c, 0xff241f1f, 25, 0xff4d392c));
        frame.setClipToOutline(true);
        return frame;
    }

    private static final class Sunrise extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private Shader sky;
        private Shader sun;

        Sunrise(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            float center = w * .80f, horizon = h * .73f;
            float radius = Math.min(h * .36f, w * .145f);
            if (radius <= 0) return;
            sky = new RadialGradient(center, horizon, radius * 3.5f,
                    new int[]{0xff5a3428, 0xff28201f, 0xff1d1c20}, null, Shader.TileMode.CLAMP);
            sun = new LinearGradient(center, horizon - radius, center, horizon,
                    0xffffcf8e, 0xffdc7548, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float center = w * .80f;
            float horizon = h * .73f;
            float radius = Math.min(h * .36f, w * .145f);
            if (radius <= 0) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(sky);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            paint.setStrokeWidth(dp(getContext(), 1));
            paint.setStyle(Paint.Style.STROKE);
            for (int n = 1; n <= 3; n++) {
                float orbit = radius * (1 + n * .31f);
                paint.setColor(0xff78513b - n * 0x00080403);
                canvas.drawArc(center - orbit, horizon - orbit, center + orbit, horizon + orbit, 180, 180, false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(sun);
            bounds.set(center - radius, horizon - radius, center + radius, horizon + radius);
            canvas.drawArc(bounds, 180, 180, true, paint);
            paint.setShader(null);
            for (int n = 0; n < 7; n++) {
                paint.setColor(Color.argb(145 - n * 17, 227, 141, 88));
                float y = horizon + radius * (.06f + n * .12f);
                canvas.drawLine(center - radius * (1.6f - n * .115f), y, center + radius * (1.6f - n * .115f), y, paint);
            }
            paint.setColor(0xffb47754);
            canvas.drawCircle(center - radius * 1.4f, h * .29f, dp(getContext(), 1.2f), paint);
            canvas.drawCircle(center + radius * .89f, h * .22f, dp(getContext(), 1.5f), paint);
            canvas.drawCircle(center + radius * 1.21f, h * .41f, dp(getContext(), 1), paint);
        }
    }
}
