package com.alexkmbk.justcalendar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class DayAdapter extends BaseAdapter {

    // Прозрачность дней соседних месяцев
    private static final float OTHER_MONTH_ALPHA = 0.35f;

    private final Context context;
    private final int padding;
    private final int colorText;
    private final int colorToday;
    private final int colorTodayCircle;
    private final int colorSaturday;
    private final int colorSunday;

    private List<Calendar> dayList = new ArrayList<>();
    private Calendar month;
    private Calendar today;

    public DayAdapter(Context context) {
        this.context = context;
        this.padding = Math.round(8 * context.getResources().getDisplayMetrics().density);
        this.colorText = context.getColor(R.color.text_primary);
        this.colorToday = context.getColor(R.color.text_today);
        this.colorTodayCircle = context.getColor(R.color.today_circle);
        this.colorSaturday = context.getColor(R.color.saturday);
        this.colorSunday = context.getColor(R.color.sunday);
    }

    public void setDays(List<Calendar> days, Calendar month, Calendar today) {
        this.dayList = days;
        this.month = month;
        this.today = today;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return dayList.size();
    }

    @Override
    public Object getItem(int position) {
        return dayList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    // Ячейки не кликабельны: GridView не рисует подсветку при касании
    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return false;
    }

    public static boolean isSameMonth(Calendar c1, Calendar c2) {
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.MONTH) == c2.get(Calendar.MONTH);
    }

    public static boolean isSameDay(Calendar c1, Calendar c2) {
        return isSameMonth(c1, c2) &&
                c1.get(Calendar.DAY_OF_MONTH) == c2.get(Calendar.DAY_OF_MONTH);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        TextView textView;
        if (convertView instanceof TextView) {
            textView = (TextView) convertView;
        } else {
            textView = new TextView(context);
            textView.setGravity(Gravity.CENTER);
            textView.setPadding(0, padding, 0, padding);
        }

        Calendar day = dayList.get(position);
        textView.setText(String.valueOf(day.get(Calendar.DAY_OF_MONTH)));

        if (isSameDay(day, today)) {
            textView.setBackground(new CircleDrawable(colorTodayCircle));
            textView.setTextColor(colorToday);
        } else {
            textView.setBackground(null);
            int dayOfWeek = day.get(Calendar.DAY_OF_WEEK);
            if (dayOfWeek == Calendar.SATURDAY) {
                textView.setTextColor(colorSaturday);
            } else if (dayOfWeek == Calendar.SUNDAY) {
                textView.setTextColor(colorSunday);
            } else {
                textView.setTextColor(colorText);
            }
        }

        textView.setAlpha(isSameMonth(month, day) ? 1f : OTHER_MONTH_ALPHA);
        return textView;
    }

    // Круг по центру ячейки с диаметром по меньшей стороне – не растягивается в овал
    private static final class CircleDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CircleDrawable(int color) {
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), Math.min(b.width(), b.height()) / 2f, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
