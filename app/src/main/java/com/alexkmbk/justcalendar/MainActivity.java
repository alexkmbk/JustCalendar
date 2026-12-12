package com.alexkmbk.justcalendar;

import android.app.Activity;
import android.os.Bundle;

import java.util.Calendar;

public class MainActivity extends Activity {

    private static final String STATE_MONTH = "month";
    private static final String STATE_TODAY = "today";

    private CalendarView calendarView;
    private Calendar today;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        calendarView = new CalendarView(this);
        today = Calendar.getInstance();
        if (savedInstanceState != null) {
            calendarView.centerOn(savedInstanceState.getInt(STATE_MONTH));
            // Дата, на момент которой было сохранено состояние: если она уже сменилась,
            // onResume() вернёт календарь к текущему месяцу
            today.setTimeInMillis(savedInstanceState.getLong(STATE_TODAY));
        }

        // Отступы под системные панели (на Android 15+ приложение рисуется edge-to-edge)
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        calendarView.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(padding + insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    padding + insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        setContentView(calendarView);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Если с прошлого показа сменилась дата – возвращаемся к текущему месяцу
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.YEAR) != today.get(Calendar.YEAR)
                || now.get(Calendar.DAY_OF_YEAR) != today.get(Calendar.DAY_OF_YEAR)) {
            today = now;
            calendarView.setToday(now);
            calendarView.centerOn(calendarView.getTodayMonth());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_MONTH, calendarView.getCenterMonth());
        outState.putLong(STATE_TODAY, today.getTimeInMillis());
    }
}
