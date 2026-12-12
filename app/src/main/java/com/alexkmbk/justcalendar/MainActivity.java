package com.alexkmbk.justcalendar;

import android.app.Activity;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.TextView;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String STATE_YEAR = "year";
    private static final String STATE_MONTH = "month";
    private static final String STATE_TODAY = "today";

    private Calendar currentMonth;
    private Calendar today;
    private TextView monthText;
    private DayAdapter adapter;

    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        today = Calendar.getInstance();
        currentMonth = Calendar.getInstance();
        if (savedInstanceState != null) {
            currentMonth.set(savedInstanceState.getInt(STATE_YEAR), savedInstanceState.getInt(STATE_MONTH), 1);
            // Дата, на момент которой было сохранено состояние: если она уже сменилась,
            // onResume() вернёт календарь к текущему месяцу
            today.setTimeInMillis(savedInstanceState.getLong(STATE_TODAY));
        }

        monthText = findViewById(R.id.monthText);
        GridView daysGrid = findViewById(R.id.daysGrid);
        adapter = new DayAdapter(this);
        daysGrid.setAdapter(adapter);

        ImageButton prevButton = findViewById(R.id.prevButton);
        ImageButton nextButton = findViewById(R.id.nextButton);
        prevButton.setOnClickListener(v -> changeMonth(-1));
        nextButton.setOnClickListener(v -> changeMonth(1));

        // Days headers
        Locale currentLocale = Locale.getDefault();
        GridLayout weekHeader = findViewById(R.id.weekHeader);
        String[] weekDays = new DateFormatSymbols(currentLocale).getShortWeekdays();

        int firstDay = Calendar.getInstance(currentLocale).getFirstDayOfWeek();
        int colorHeader = getColor(R.color.text_secondary);
        int colorSaturday = getColor(R.color.saturday);
        int colorSunday = getColor(R.color.sunday);

        for (int i = 0; i < 7; i++) {
            int dayIndex = (firstDay + i - 1) % 7 + 1;

            TextView tv = new TextView(this);
            tv.setText(weekDays[dayIndex]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            if (dayIndex == Calendar.SATURDAY) {
                tv.setTextColor(colorSaturday);
            } else if (dayIndex == Calendar.SUNDAY) {
                tv.setTextColor(colorSunday);
            } else {
                tv.setTextColor(colorHeader);
            }
            tv.setGravity(Gravity.CENTER);

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            params.columnSpec = GridLayout.spec(i, 1f); // columnWeight=1
            tv.setLayoutParams(params);

            weekHeader.addView(tv);
        }

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            private static final int SWIPE_THRESHOLD = 100;
            private static final int SWIPE_VELOCITY_THRESHOLD = 100;

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null) {
                    return false;
                }
                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();

                if (Math.abs(diffX) > Math.abs(diffY)) {
                    if (Math.abs(diffX) > SWIPE_THRESHOLD && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                        // Свайп вправо – предыдущий месяц, влево – следующий
                        changeMonth(diffX > 0 ? -1 : 1);
                        return true;
                    }
                } else if (Math.abs(diffY) > SWIPE_THRESHOLD && Math.abs(velocityY) > SWIPE_VELOCITY_THRESHOLD) {
                    // Свайп вниз – предыдущий месяц, вверх – следующий
                    changeMonth(diffY > 0 ? -1 : 1);
                    return true;
                }
                return false;
            }
        });

        // Отступы под системные панели (на Android 15+ приложение рисуется edge-to-edge)
        View root = findViewById(R.id.rootLayout);
        int pl = root.getPaddingLeft(), pt = root.getPaddingTop();
        int pr = root.getPaddingRight(), pb = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(pl + insets.getSystemWindowInsetLeft(), pt + insets.getSystemWindowInsetTop(),
                    pr + insets.getSystemWindowInsetRight(), pb + insets.getSystemWindowInsetBottom());
            return insets;
        });

        updateCalendar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Если с прошлого показа сменилась дата – возвращаемся к текущему месяцу
        Calendar now = Calendar.getInstance();
        if (!DayAdapter.isSameDay(now, today)) {
            today = now;
            currentMonth = (Calendar) now.clone();
            updateCalendar();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_YEAR, currentMonth.get(Calendar.YEAR));
        outState.putInt(STATE_MONTH, currentMonth.get(Calendar.MONTH));
        outState.putLong(STATE_TODAY, today.getTimeInMillis());
    }

    // Жесты перехватываются до дочерних View, иначе GridView забирает касания себе
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean handled = gestureDetector.onTouchEvent(event);
        if (handled) {
            // Отменяем касание у дочерних View, чтобы кнопки не сработали после свайпа
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private void changeMonth(int delta) {
        currentMonth.add(Calendar.MONTH, delta);
        updateCalendar();
    }

    private void updateCalendar() {

        Locale currentLocale = Locale.getDefault();

        String formattedDate = new SimpleDateFormat("LLLL yyyy", currentLocale)
                .format(currentMonth.getTime());
        monthText.setText(Character.toUpperCase(formattedDate.charAt(0)) + formattedDate.substring(1));

        // Days grid

        List<Calendar> days = new ArrayList<>();
        Calendar tempCal = (Calendar) currentMonth.clone();
        tempCal.set(Calendar.DAY_OF_MONTH, 1);

        int firstDayOfWeek = tempCal.getFirstDayOfWeek(); // понедельник или воскресенье
        int dayOfWeekOfFirst = tempCal.get(Calendar.DAY_OF_WEEK);

        // Рассчитываем сдвиг
        int shift = (7 + (dayOfWeekOfFirst - firstDayOfWeek)) % 7;

        for (int i = 1; i <= shift; i++) {
            Calendar prevMonth = (Calendar) tempCal.clone();
            prevMonth.add(Calendar.MONTH, -1);
            prevMonth.set(Calendar.DAY_OF_MONTH, prevMonth.getActualMaximum(Calendar.DAY_OF_MONTH) - shift + i);
            days.add(prevMonth);
        }
        int maxDay = currentMonth.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (int i = 1; i <= maxDay; i++) {
            Calendar day = (Calendar) tempCal.clone();
            day.set(Calendar.DAY_OF_MONTH, i);
            days.add(day);
        }

        // Add the remaining days of the next month before the end of the week
        int remainingDays = 7 - (days.size() % 7);
        if (remainingDays < 7) {
            for (int i = 1; i <= remainingDays; i++) {
                Calendar nextMonth = (Calendar) tempCal.clone();
                nextMonth.add(Calendar.MONTH, 1);
                nextMonth.set(Calendar.DAY_OF_MONTH, i);
                days.add(nextMonth);
            }
        }
        adapter.setDays(days, tempCal, today);
    }
}
