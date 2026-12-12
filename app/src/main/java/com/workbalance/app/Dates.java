package com.workbalance.app;

import java.text.*;
import java.util.*;

final class Dates {
    static SimpleDateFormat format() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setLenient(false);
        return f;
    }

    static String today() {
        return format().format(new Date());
    }

    static Calendar calendar(String day) {
        Calendar c = Calendar.getInstance();
        try {
            c.setTime(format().parse(day));
            if (format().format(c.getTime()).equals(day)) return c;
        } catch (ParseException ignored) {
        }
        throw new IllegalArgumentException("Choose a valid date (YYYY-MM-DD).");
    }

    static String add(String day, int n) {
        Calendar c = calendar(day);
        c.add(Calendar.DATE, n);
        return format().format(c.getTime());
    }

    static String monday(String day) {
        return add(day, -((calendar(day).get(Calendar.DAY_OF_WEEK) + 5) % 7));
    }

    static String month(String day) {
        return day.substring(0, 7);
    }
}
