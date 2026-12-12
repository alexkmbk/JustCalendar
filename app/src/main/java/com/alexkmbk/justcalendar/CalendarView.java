package com.alexkmbk.justcalendar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Scroller;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;

/**
 * Бесконечная вертикальная лента месяцев, отрисовываемая на Canvas.
 * Месяц адресуется абсолютным индексом: год * 12 + месяц (0..11).
 */
public class CalendarView extends View {

    // Прозрачность месяцев, кроме текущего
    private static final int INACTIVE_ALPHA = 115;
    // Доводка: месяц выравнивается по центру, если его центр ближе этой доли высоты экрана
    private static final float SNAP_FRACTION = 0.08f;
    private static final int SNAP_DURATION = 400;
    private static final int NONE = Integer.MIN_VALUE;

    private static final String[] DAY_TEXT = new String[32];

    static {
        for (int i = 1; i < DAY_TEXT.length; i++) {
            DAY_TEXT[i] = String.valueOf(i);
        }
    }

    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint weekdayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float monthGap, titleHeight, weekdayHeight, rowHeight, circleInset;

    private final int colorText, colorSecondary, colorToday, colorSaturday, colorSunday;

    private final int firstDayOfWeek;
    private final String[] shortWeekdayLabels = new String[7];
    private final String[] narrowWeekdayLabels = new String[7];
    private String[] weekdayLabels = shortWeekdayLabels;
    private final float titleTextSize;
    private int fittedWidth = -1;
    private final int[] columnDayOfWeek = new int[7];

    private final GregorianCalendar cal;
    private final SimpleDateFormat titleFormat;
    private final SparseArray<String> titles = new SparseArray<>();
    private int loadedMonth = NONE, loadedOffset, loadedDays;

    private final GestureDetector detector;
    private final Scroller scroller;
    private int lastScrollerY;

    // Положение ленты: месяц, блок которого содержит верхний край области, и смещение от начала блока
    private int topMonth;
    private float topOffset;
    private int pendingCenterMonth = NONE;

    private int todayMonth, todayDay;

    public CalendarView(Context context) {
        super(context);

        Locale locale = Locale.getDefault();
        cal = new GregorianCalendar(locale);
        firstDayOfWeek = cal.getFirstDayOfWeek();
        titleFormat = new SimpleDateFormat("LLLL yyyy", locale);
        String[] shortWeekdays = new DateFormatSymbols(locale).getShortWeekdays();
        SimpleDateFormat narrowFormat = new SimpleDateFormat("EEEEE", locale);
        for (int c = 0; c < 7; c++) {
            int dayOfWeek = (firstDayOfWeek + c - 1) % 7 + 1;
            columnDayOfWeek[c] = dayOfWeek;
            shortWeekdayLabels[c] = shortWeekdays[dayOfWeek];
            // 7 января 2024 – воскресенье (Calendar.SUNDAY == 1)
            cal.clear();
            cal.set(2024, Calendar.JANUARY, 6 + dayOfWeek);
            narrowWeekdayLabels[c] = narrowFormat.format(cal.getTime());
        }

        colorText = context.getColor(R.color.text_primary);
        colorSecondary = context.getColor(R.color.text_secondary);
        colorToday = context.getColor(R.color.text_today);
        colorSaturday = context.getColor(R.color.saturday);
        colorSunday = context.getColor(R.color.sunday);

        titleTextSize = sp(21.6f);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setTextSize(titleTextSize);
        titlePaint.setTypeface(Typeface.DEFAULT_BOLD);
        weekdayPaint.setTextAlign(Paint.Align.CENTER);
        weekdayPaint.setTextSize(sp(16));
        dayPaint.setTextAlign(Paint.Align.CENTER);
        dayPaint.setTextSize(sp(16));

        // Размеры растут вместе с системным масштабом шрифта, но не меньше базовых значений
        monthGap = dp(12);
        titleHeight = Math.max(dp(48), textHeight(titlePaint) * 1.6f);
        weekdayHeight = Math.max(dp(32), textHeight(weekdayPaint) * 1.8f);
        rowHeight = Math.max(dp(44), textHeight(dayPaint) * 2.4f);
        circleInset = dp(4);
        circlePaint.setColor(context.getColor(R.color.today_circle));

        scroller = new Scroller(context);
        detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                scrollContent(distanceY);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                lastScrollerY = 0;
                scroller.fling(0, 0, 0, Math.round(-velocityY),
                        0, 0, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2);
                // Доводка встроена в инерцию: точка остановки сдвигается к центру месяца,
                // и лента тормозит одним плавным движением
                int finalY = scroller.getFinalY();
                scroller.setFinalY(finalY + Math.round(snapDelta(finalY)));
                postInvalidateOnAnimation();
                return true;
            }
        });

        setToday(Calendar.getInstance());
        pendingCenterMonth = todayMonth;
    }

    public static int monthIndex(Calendar c) {
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
    }

    public void setToday(Calendar today) {
        todayMonth = monthIndex(today);
        todayDay = today.get(Calendar.DAY_OF_MONTH);
        invalidate();
    }

    public int getTodayMonth() {
        return todayMonth;
    }

    /** Поставить месяц по центру области (применяется при ближайшей отрисовке). */
    public void centerOn(int month) {
        scroller.forceFinished(true);
        pendingCenterMonth = month;
        invalidate();
    }

    /** Месяц, блок которого находится в центре области. */
    public int getCenterMonth() {
        if (pendingCenterMonth != NONE) {
            return pendingCenterMonth;
        }
        float center = viewportCenter();
        float y = getPaddingTop() - topOffset;
        int m = topMonth;
        while (true) {
            float h = monthHeight(m);
            if (y + h > center) {
                return m;
            }
            y += h;
            m++;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean handled = detector.onTouchEvent(event);
        int action = event.getActionMasked();
        if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && scroller.isFinished()) {
            snap();
        }
        return handled || super.onTouchEvent(event);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int y = scroller.getCurrY();
            scrollContent(y - lastScrollerY);
            lastScrollerY = y;
            postInvalidateOnAnimation();
        }
    }

    private void scrollContent(float dy) {
        topOffset += dy;
        while (topOffset < 0) {
            topMonth--;
            topOffset += monthHeight(topMonth);
        }
        while (topOffset >= monthHeight(topMonth)) {
            topOffset -= monthHeight(topMonth);
            topMonth++;
        }
        invalidate();
    }

    // Доводка после медленного перетаскивания
    private void snap() {
        float delta = snapDelta(0);
        if (Math.abs(delta) >= 1) {
            lastScrollerY = 0;
            scroller.startScroll(0, 0, 0, Math.round(delta), SNAP_DURATION);
            postInvalidateOnAnimation();
        }
    }

    /**
     * Насколько нужно дополнительно прокрутить ленту, чтобы после прокрутки на ahead пикселей
     * ближайший месяц оказался точно по центру. 0, если ближайший месяц дальше порога доводки.
     */
    private float snapDelta(float ahead) {
        int m = topMonth;
        float offset = topOffset + ahead;
        while (offset < 0) {
            m--;
            offset += monthHeight(m);
        }
        while (offset >= monthHeight(m)) {
            offset -= monthHeight(m);
            m++;
        }
        float top = getPaddingTop();
        float bottom = getHeight() - getPaddingBottom();
        float center = (top + bottom) / 2;
        float best = Float.MAX_VALUE;
        for (float y = top - offset; y < bottom; m++) {
            float h = monthHeight(m);
            float delta = y + h / 2 - center;
            if (Math.abs(delta) < Math.abs(best)) {
                best = delta;
            }
            y += h;
        }
        return Math.abs(best) < (bottom - top) * SNAP_FRACTION ? best : 0;
    }

    private float viewportCenter() {
        return (getPaddingTop() + getHeight() - getPaddingBottom()) / 2f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int top = getPaddingTop();
        int bottom = getHeight() - getPaddingBottom();

        int width = getWidth() - getPaddingLeft() - getPaddingRight();
        if (width != fittedWidth) {
            fitToWidth(width);
        }

        if (pendingCenterMonth != NONE) {
            topMonth = pendingCenterMonth;
            topOffset = 0;
            pendingCenterMonth = NONE;
            scrollContent(monthHeight(topMonth) / 2f - (bottom - top) / 2f);
        }

        canvas.save();
        canvas.clipRect(0, top, getWidth(), bottom);
        float y = top - topOffset;
        for (int m = topMonth; y < bottom; m++) {
            drawMonth(canvas, m, y);
            y += monthHeight(m);
        }
        canvas.restore();
    }

    private void drawMonth(Canvas canvas, int month, float y) {
        loadMonth(month);
        int offset = loadedOffset;
        int days = loadedDays;
        boolean active = month == todayMonth;
        int alpha = active ? 255 : INACTIVE_ALPHA;

        float left = getPaddingLeft();
        float colWidth = (getWidth() - left - getPaddingRight()) / 7f;

        // Подпись месяца
        titlePaint.setColor(colorText);
        titlePaint.setAlpha(alpha);
        canvas.drawText(title(month), left + colWidth * 3.5f,
                baseline(y + monthGap + titleHeight / 2, titlePaint), titlePaint);

        // Дни недели
        float weekdayBaseline = baseline(y + monthGap + titleHeight + weekdayHeight / 2, weekdayPaint);
        for (int c = 0; c < 7; c++) {
            weekdayPaint.setColor(columnColor(c, colorSecondary));
            weekdayPaint.setAlpha(alpha);
            canvas.drawText(weekdayLabels[c], left + colWidth * (c + 0.5f), weekdayBaseline, weekdayPaint);
        }

        // Числа
        float rowsTop = y + monthGap + titleHeight + weekdayHeight;
        float radius = Math.min(colWidth, rowHeight) / 2 - circleInset;
        for (int d = 1; d <= days; d++) {
            int cell = offset + d - 1;
            int c = cell % 7;
            float cx = left + colWidth * (c + 0.5f);
            float cy = rowsTop + (cell / 7) * rowHeight + rowHeight / 2;
            if (active && d == todayDay) {
                canvas.drawCircle(cx, cy, radius, circlePaint);
                dayPaint.setColor(colorToday);
            } else {
                dayPaint.setColor(columnColor(c, colorText));
                dayPaint.setAlpha(alpha);
            }
            canvas.drawText(DAY_TEXT[d], cx, baseline(cy, dayPaint), dayPaint);
        }
    }

    // Подгонка текста под ширину: однобуквенные дни недели и уменьшение подписи месяца
    private void fitToWidth(int width) {
        fittedWidth = width;
        float colWidth = width / 7f;
        weekdayLabels = shortWeekdayLabels;
        for (String label : shortWeekdayLabels) {
            if (weekdayPaint.measureText(label) > colWidth * 0.9f) {
                weekdayLabels = narrowWeekdayLabels;
                break;
            }
        }

        titlePaint.setTextSize(titleTextSize);
        float maxTitleWidth = 0;
        for (int m = 0; m < 12; m++) {
            maxTitleWidth = Math.max(maxTitleWidth, titlePaint.measureText(title(2000 * 12 + m)));
        }
        if (maxTitleWidth > width) {
            titlePaint.setTextSize(titleTextSize * width / maxTitleWidth);
        }
    }

    private static float textHeight(Paint paint) {
        return paint.descent() - paint.ascent();
    }

    private int columnColor(int column, int defaultColor) {
        int dayOfWeek = columnDayOfWeek[column];
        if (dayOfWeek == Calendar.SATURDAY) {
            return colorSaturday;
        } else if (dayOfWeek == Calendar.SUNDAY) {
            return colorSunday;
        }
        return defaultColor;
    }

    private float monthHeight(int month) {
        loadMonth(month);
        int rows = (loadedOffset + loadedDays + 6) / 7;
        return monthGap + titleHeight + weekdayHeight + rows * rowHeight;
    }

    private void loadMonth(int month) {
        if (month == loadedMonth) {
            return;
        }
        setCalendarMonth(month);
        loadedMonth = month;
        loadedDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        loadedOffset = (7 + cal.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek) % 7;
    }

    private String title(int month) {
        String title = titles.get(month);
        if (title == null) {
            setCalendarMonth(month);
            String s = titleFormat.format(cal.getTime());
            title = Character.toUpperCase(s.charAt(0)) + s.substring(1);
            titles.put(month, title);
        }
        return title;
    }

    private void setCalendarMonth(int month) {
        cal.clear();
        cal.set(Math.floorDiv(month, 12), Math.floorMod(month, 12), 1);
    }

    private static float baseline(float centerY, Paint paint) {
        return centerY - (paint.ascent() + paint.descent()) / 2;
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }
}
