package com.example.grocergo.data;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/** Sale dates follow the market timezone, independent of a customer's device timezone. */
public final class SaleDay {
  private SaleDay() {}

  public static String date(int offset) {
    return date(System.currentTimeMillis(), offset);
  }

  public static String date(long now, int offset) {
    Calendar day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    day.setTimeInMillis(now);
    day.add(Calendar.DAY_OF_MONTH, offset);
    SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
    format.setTimeZone(day.getTimeZone());
    return format.format(day.getTime());
  }
}
