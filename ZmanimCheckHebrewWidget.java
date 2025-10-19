package com.example.zmanimcheck;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.RemoteViews;
import android.widget.Toast;

import androidx.annotation.RequiresPermission;
import androidx.core.content.res.ResourcesCompat;

import com.kosherjava.zmanim.ZmanimCalendar;
import com.kosherjava.zmanim.util.GeoLocation;
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.Calendar;
import java.util.TimeZone;

public class ZmanimCheckHebrewWidget extends AppWidgetProvider {

    private static int retryCount = 0;
    private static final int MAX_RETRIES = 6;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        super.onUpdate(context, appWidgetManager, appWidgetIds);
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        updateAppWidget(context, appWidgetManager, appWidgetId);
    }

    // ------------------ Main widget update ------------------
    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_hebrew_date);

        // ----- GeoLocation & ZmanimCalendar -----
        GeoLocation geoLocation = new GeoLocation("Jerusalem", 31.7683, 35.2137, 0.0, TimeZone.getDefault());
        ZmanimCalendar zmanimCalendar = new ZmanimCalendar(geoLocation);
        JewishCalendar jewishCalendar = new JewishCalendar(zmanimCalendar.getCalendar());

        // ----- Safe Jewish Day Forwarding After Sunset (shkia) -----
        SharedPreferences prefs = context.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE);
        int lastForwardedDay = prefs.getInt("last_forwarded_day", -1);
        long nowMillis = System.currentTimeMillis();

        long sunsetMillis = zmanimCalendar.getSunset().getTime(); // use shkia
        int todayJewishDay = jewishCalendar.getJewishDayOfMonth();

        if (nowMillis >= sunsetMillis && lastForwardedDay != todayJewishDay) {
            jewishCalendar.forward(Calendar.DATE, 1);
            prefs.edit().putInt("last_forwarded_day", todayJewishDay).apply();
        }

        // Month mapping
        String[] hebrewMonthsLeap = {"ניסן","אייר","סיון","תמוז","אב","אלול",
                "תשרי","חשוון","כסלו","טבת","שבט","אדר","אדר ב׳"};
        String[] hebrewMonthsNonLeap = {"ניסן","אייר","סיון","תמוז","אב","אלול",
                "תשרי","חשוון","כסלו","טבת","שבט","אדר"};
        String[] monthsArray = jewishCalendar.isJewishLeapYear() ? hebrewMonthsLeap : hebrewMonthsNonLeap;
        String monthHebrew = monthsArray[jewishCalendar.getJewishMonth() - 1];

        Log.d("newZman", "Widget updated at: " + jewishCalendar.getJewishDayOfMonth());
        String dayHebrew = convertDayOrMonthNumber(jewishCalendar.getJewishDayOfMonth());
        String yearHebrew = convertYearToHebrew(jewishCalendar.getJewishYear());
        String hebrewDate = dayHebrew + " " + monthHebrew + " " + yearHebrew;

        // ----- Get user-selected color -----
        SharedPreferences colorPrefs = context.getSharedPreferences(WidgetSettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
        String color = colorPrefs.getString(WidgetSettingsActivity.PREF_COLOR, "black");
        int textColor = color.equals("white") ? 0xFFFFFFFF : 0xFF000000;

        // ----- Get widget size in pixels -----
        Bundle options = appWidgetManager.getAppWidgetOptions(appWidgetId);
        int widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH);
        int heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        float density = context.getResources().getDisplayMetrics().density;
        int widthPx = (int)(widthDp * density);
        int heightPx = (int)(heightDp * density);

        // ----- Create bitmap -----
        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setColor(textColor);
        paint.setTextAlign(Paint.Align.CENTER);

        // Load custom font
        Typeface typeface = ResourcesCompat.getFont(context, R.font.samsungonehebrew600);
        if (typeface != null) paint.setTypeface(typeface);

        // Set text size relative to widget height
        paint.setTextSize(heightPx / 4f);

        // Draw text centered
        canvas.drawText(hebrewDate, widthPx / 2f, heightPx / 2f + (paint.getTextSize()/3f), paint);

        // ----- Set bitmap to ImageView -----
        views.setImageViewBitmap(R.id.hebrewDateImage, bitmap);
        appWidgetManager.updateAppWidget(appWidgetId, views);

        // Show a toast every time the widget refreshes
        Toast.makeText(context, "Widget refreshed: " + hebrewDate, Toast.LENGTH_SHORT).show();

        // Schedule next update after shkia
        scheduleNextUpdate(context);
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        ComponentName thisWidget = new ComponentName(context, ZmanimCheckHebrewWidget.class);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget);
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    // ------------------ Hebrew Number Conversion ------------------
    static String convertDayOrMonthNumber(int number) {
        String[] letters = {"","א","ב","ג","ד","ה","ו","ז","ח","ט",
                "י","יא","יב","יג","יד","טו","טז","יז","יח","יט",
                "כ","כא","כב","כג","כד","כה","כו","כז","כח","כט",
                "ל","לא","לב","לג","לד","לה","לו","לז","לח","לט"};
        if(number > 0 && number < letters.length) return letters[number];
        return String.valueOf(number);
    }

    static String convertYearToHebrew(int year) {
        int millennium = year / 1000;
        String prefix = "";
        if (millennium >= 5) {
            String[] millPrefixes = {"", "", "", "", "", "ה","ו","ז","ח","ט"};
            prefix = millPrefixes[millennium];
        }
        int remainder = year % 1000;
        int hundreds = remainder / 100;
        int tensUnits = remainder % 100;
        String letters = "";
        String[] hundredsMap = {"", "ק", "ר", "ש", "ת", "תק", "תר", "תש", "תת"};
        if (hundreds > 0) letters += hundredsMap[hundreds];
        letters += convertTensUnits(tensUnits);
        return prefix + addGersh(letters);
    }

    static String convertTensUnits(int number) {
        String[] letters = {
                "", "א","ב","ג","ד","ה","ו","ז","ח","ט",
                "י","יא","יב","יג","יד","טו","טז","יז","יח","יט",
                "כ","כא","כב","כג","כד","כה","כו","כז","כח","כט",
                "ל","לא","לב","לג","לד","לה","לו","לז","לח","לט",
                "מ","מא","מב","מג","מד","מה","מו","מז","מח","מט",
                "נ","נא","נב","נג","נד","נה","נו","נז","נח","נט",
                "ס","סא","סב","סג","סד","סה","סו","סז","סח","סט",
                "ע","עא","עב","עג","עד","עה","עו","עז","עח","עט",
                "פ","פא","פב","פג","פד","פה","פו","פז","פח","פט",
                "צ","צא","צב","צג","צד","צה","צו","צז","צח","צט",
                "ק","קא","קב","קג","קד","קה","קו","קז","קח","קט"
        };
        if (number > 0 && number < letters.length) return letters[number];
        return String.valueOf(number);
    }

    static String addGersh(String letters) {
        if(letters.length() >= 2){
            int len = letters.length();
            return letters.substring(0,len-1) + "״" + letters.substring(len-1);
        } else if(letters.length() == 1){
            return letters + "׳";
        }
        return letters;
    }

    // ------------------ Schedule update after shkia ------------------

    static void scheduleNextUpdate(Context context) {
        try {
            // ----- GeoLocation & ZmanimCalendar -----
            GeoLocation geoLocation = new GeoLocation("Jerusalem", 31.7683, 35.2137, 0.0, TimeZone.getDefault());
            ZmanimCalendar zc = new ZmanimCalendar(geoLocation);

            // Schedule update at sunset (shkia) + 1 second buffer
            long sunsetMillis = zc.getSunset().getTime() + 10000;

            Intent intent = new Intent(context, ZmanimCheckHebrewWidget.class);
            intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);

            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, ZmanimCheckHebrewWidget.class));
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);

            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null) {

                boolean canScheduleExact = true;

                // ----- Android 12+ check -----
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    if (!alarmManager.canScheduleExactAlarms()) {
                        Log.w("ZmanWidget", "Cannot schedule exact alarms — user needs to grant permission");
                        canScheduleExact = false;
                    }
                }

                // ----- Schedule exact alarm if possible -----
                if (canScheduleExact) {
                    try {
                        alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                sunsetMillis,
                                pendingIntent
                        );
                        Log.d("ZmanWidget", "Exact alarm scheduled at shkia: " + sunsetMillis);
                    } catch (SecurityException e) {
                        e.printStackTrace();
                        Log.e("ZmanWidget", "Failed to schedule exact alarm, using fallback: " + e.getMessage());
                        alarmManager.set(AlarmManager.RTC_WAKEUP, sunsetMillis, pendingIntent);
                    }
                } else {
                    // Fallback if exact alarms are not allowed
                    alarmManager.set(AlarmManager.RTC_WAKEUP, sunsetMillis, pendingIntent);
                    Log.d("ZmanWidget", "Fallback alarm scheduled at shkia: " + sunsetMillis);
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ------------------ Boot/Unlock/Screen-On Receiver with retry loop ------------------
    public static class BootCompletedReceiver extends android.content.BroadcastReceiver {
        private static boolean bootDone = false;
        private static boolean unlockDone = false;
        private static boolean screenOnDone = false;

        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) return;
            switch (action) {
                case Intent.ACTION_BOOT_COMPLETED:
                    bootDone = true;
                    break;
                case Intent.ACTION_USER_UNLOCKED:
                    unlockDone = true;
                    break;
                case Intent.ACTION_SCREEN_ON:
                    screenOnDone = true;
                    break;
            }
            if (bootDone && unlockDone && screenOnDone) {
                ZmanimCheckHebrewWidget.scheduleNextUpdate(context);
                startRetryUpdates(context);
            }
        }
    }

    // ------------------ Retry update every 10 seconds after boot until stable ------------------
    private static void startRetryUpdates(Context context) {
        retryCount = 0;
        // Wait 30 seconds before starting the retry loop to give launcher time
        new Handler(Looper.getMainLooper()).postDelayed(() -> scheduleRetry(context), 30_000);
    }

    private static void scheduleRetry(Context context) {
        if (retryCount >= MAX_RETRIES) return;
        retryCount++;

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, ZmanimCheckHebrewWidget.class));

            if (ids != null && ids.length > 0) {
                updateAllWidgets(context);

                // 🔄 Force Samsung launcher to actually redraw the widget
                Intent forceUpdateIntent = new Intent(context, ZmanimCheckHebrewWidget.class);
                forceUpdateIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                forceUpdateIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                context.sendBroadcast(forceUpdateIntent);
            }

            if (retryCount < MAX_RETRIES) {
                scheduleRetry(context);
            }
        }, 10_000); // every 10 seconds
    }
}