package com.ashvin.yearcal;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class YearCalWidget extends AppWidgetProvider {

    static final String ACTION_MIDNIGHT = "com.ashvin.yearcal.MIDNIGHT_UPDATE";

    // ── colour palette ────────────────────────────────────────────────────────
    private static final int COL_BG      = Color.rgb(18,  18,  20);
    private static final int COL_FUTURE  = Color.rgb(215, 215, 220);  // days yet to come
    private static final int COL_PAST    = Color.rgb(52,  52,  57);   // days already gone
    private static final int COL_TODAY   = Color.rgb(210, 40,  40);   // today square + day-count
    private static final int COL_YEAR    = Color.rgb(200, 200, 205);  // "2026"
    private static final int COL_SUFFIX  = Color.rgb(110, 110, 118);  // " days left"

    // ── layout constants (in "cell" units) ───────────────────────────────────
    // 3 months per row, each month is 7 cols × 6 rows
    // gap between adjacent month blocks = GAP_RATIO × cell
    private static final int   MONTHS_PER_ROW = 3;
    private static final int   MONTH_COLS     = 7;   // Mon…Sun
    private static final int   MONTH_ROWS     = 6;   // max weeks
    private static final float GAP_RATIO      = 0.75f;

    // total units across: 3×7 + 2×gap = 21 + 1.5 = 22.5
    private static final float COL_UNITS =
            MONTHS_PER_ROW * MONTH_COLS + (MONTHS_PER_ROW - 1) * GAP_RATIO;
    // total units down:  4×6 + 3×gap = 24 + 2.25 = 26.25
    private static final float ROW_UNITS =
            4 * MONTH_ROWS + 3 * GAP_RATIO;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) updateWidget(ctx, mgr, id);
        scheduleMidnightAlarm(ctx);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        String action = intent.getAction();
        if (ACTION_MIDNIGHT.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(
                    new ComponentName(ctx, YearCalWidget.class));
            for (int id : ids) updateWidget(ctx, mgr, id);
            scheduleMidnightAlarm(ctx);
        }
    }

    // ── public so MidnightReceiver can call it ────────────────────────────────
    static void updateWidget(Context ctx, AppWidgetManager mgr, int widgetId) {
        Bitmap bmp = drawCalendar();
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_layout);
        views.setImageViewBitmap(R.id.widget_image, bmp);
        mgr.updateAppWidget(widgetId, views);
    }

    // ── drawing ───────────────────────────────────────────────────────────────
    private static Bitmap drawCalendar() {
        /*
         * Layout principle:
         *   - PAD_SIDE is the left AND right margin (equal, so grid is centred).
         *   - cell size is driven purely by the available width → grid always
         *     spans the full (W − 2×PAD_SIDE) width with no wasted space.
         *   - Height is derived: top-pad + grid-height + text-area + bottom-pad.
         *   - The text row sits in the bottom-pad zone so it never crowds the grid.
         */
        final int   W        = 600;
        final float PAD_SIDE = 24f;   // left = right = top padding
        final float TEXT_H   = 52f;   // height reserved for "2026  190 days left"
        final float PAD_BOT  = 18f;   // gap below text to widget edge

        // cell driven by width → always fills edge to edge
        final float cell  = (W - 2f * PAD_SIDE) / COL_UNITS;
        final float gap   = cell * GAP_RATIO;

        final float gridH = cell * ROW_UNITS;
        final int   H     = Math.round(PAD_SIDE + gridH + TEXT_H + PAD_BOT);

        final float dotR  = cell * 0.28f;   // circle radius for past/future dots
        final float sqSz  = cell * 0.60f;   // square half-size for today

        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c   = new Canvas(bmp);

        // background
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(COL_BG);
        c.drawRoundRect(new RectF(0, 0, W, H), 44, 44, bg);

        // today's date
        Calendar today  = Calendar.getInstance();
        int  todayYear  = today.get(Calendar.YEAR);
        int  todayMonth = today.get(Calendar.MONTH) + 1;  // 1-based
        int  todayDay   = today.get(Calendar.DAY_OF_MONTH);

        Paint pFuture = new Paint(Paint.ANTI_ALIAS_FLAG); pFuture.setColor(COL_FUTURE);
        Paint pPast   = new Paint(Paint.ANTI_ALIAS_FLAG); pPast.setColor(COL_PAST);
        Paint pToday  = new Paint(Paint.ANTI_ALIAS_FLAG); pToday.setColor(COL_TODAY);

        // draw each month
        for (int month = 1; month <= 12; month++) {
            int rowIdx = (month - 1) / MONTHS_PER_ROW;  // 0-3
            int colIdx = (month - 1) % MONTHS_PER_ROW;  // 0-2

            // pixel origin of this month block
            float mx = PAD_SIDE + colIdx * (MONTH_COLS * cell + gap);
            float my = PAD_SIDE + rowIdx * (MONTH_ROWS * cell + gap);

            // ISO weekday of the 1st (Mon=0 … Sun=6)
            Calendar cal = new GregorianCalendar(todayYear, month - 1, 1);
            int startWd  = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int numDays  = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

            for (int day = 1; day <= numDays; day++) {
                int linear  = startWd + (day - 1);
                int week    = linear / 7;
                int weekday = linear % 7;

                float cx = mx + weekday * cell + cell * 0.5f;
                float cy = my + week    * cell + cell * 0.5f;

                boolean isToday = (month == todayMonth && day == todayDay);
                boolean isPast  = (month < todayMonth)
                               || (month == todayMonth && day < todayDay);

                if (isToday) {
                    // red square, slightly bolder
                    c.drawRect(cx - sqSz / 2f, cy - sqSz / 2f,
                               cx + sqSz / 2f, cy + sqSz / 2f, pToday);
                } else if (isPast) {
                    c.drawCircle(cx, cy, dotR, pPast);
                } else {
                    c.drawCircle(cx, cy, dotR, pFuture);
                }
            }
        }

        // ── bottom text ───────────────────────────────────────────────────────
        float textSize = 26f;
        float textY    = PAD_SIDE + gridH + textSize + (TEXT_H - textSize) / 2f;

        Paint pYear = new Paint(Paint.ANTI_ALIAS_FLAG);
        pYear.setColor(COL_YEAR);
        pYear.setTextSize(textSize);
        pYear.setTypeface(Typeface.DEFAULT_BOLD);

        c.drawText(String.valueOf(todayYear), PAD_SIDE, textY, pYear);

        // days left: number in red, " days left" in dim
        Calendar endOfYear = new GregorianCalendar(todayYear, 11, 31);
        endOfYear.set(Calendar.HOUR_OF_DAY, 23);
        endOfYear.set(Calendar.MINUTE, 59);
        long diffMs   = endOfYear.getTimeInMillis() - today.getTimeInMillis();
        int  daysLeft = (int) (diffMs / (1000L * 60 * 60 * 24));

        String numStr    = String.valueOf(daysLeft);
        String suffixStr = " days left";

        Paint pNum = new Paint(Paint.ANTI_ALIAS_FLAG);
        pNum.setColor(COL_TODAY);
        pNum.setTextSize(textSize);
        pNum.setTypeface(Typeface.DEFAULT_BOLD);

        Paint pSuffix = new Paint(Paint.ANTI_ALIAS_FLAG);
        pSuffix.setColor(COL_SUFFIX);
        pSuffix.setTextSize(textSize);
        pSuffix.setTypeface(Typeface.DEFAULT);

        float numW    = pNum.measureText(numStr);
        float suffixW = pSuffix.measureText(suffixStr);
        float rx      = W - PAD_SIDE - numW - suffixW;

        c.drawText(numStr,    rx,        textY, pNum);
        c.drawText(suffixStr, rx + numW, textY, pSuffix);

        return bmp;
    }

    // ── midnight alarm ────────────────────────────────────────────────────────
    static void scheduleMidnightAlarm(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(ACTION_MIDNIGHT);
        i.setPackage(ctx.getPackageName());

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, i, flags);

        Calendar midnight = Calendar.getInstance();
        midnight.add(Calendar.DAY_OF_YEAR, 1);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 5);
        midnight.set(Calendar.MILLISECOND, 0);

        am.cancel(pi);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            try {
                am.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, midnight.getTimeInMillis(), pi);
            } catch (SecurityException e) {
                am.set(AlarmManager.RTC, midnight.getTimeInMillis(), pi);
            }
        } else {
            am.setExact(AlarmManager.RTC, midnight.getTimeInMillis(), pi);
        }
    }
}
