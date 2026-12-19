package com.example.grocergo.data;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// quản lý ngày giao và giờ chốt theo múi giờ Asia/Ho_Chi_Minh và đồng hồ server (NEW-07)
public final class DeliveryWindows {
  public static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
  private static final Locale VI = Locale.forLanguageTag("vi-VN");
  private static final Pattern SAVED_WINDOW =
      Pattern.compile("(\\d{2}/\\d{2}) · \\d{2}:\\d{2} – (\\d{2}:\\d{2})$");

  private static volatile boolean serverClockSynced;
  private static volatile long serverBaseMillis;
  private static volatile long serverBaseMonoNanos;

  public static final class Slot {
    public final String label;
    final int cutoffMinutes, endMinutes;

    Slot(String start, String end, int cutoffMinutes) {
      label = start + " – " + end;
      this.cutoffMinutes = cutoffMinutes;
      endMinutes = minutes(end);
    }

    public boolean available(long date, long now) {
      return now <= dateAt(date, cutoffMinutes);
    }

    long deadline(long date) {
      return dateAt(date, endMinutes);
    }
  }

  private DeliveryWindows() {}

  /** Ghi mốc giờ server kèm đồng hồ đơn điệu (nanoTime) để chống chỉnh giờ máy. */
  public static void syncServerTime(long serverMillis) {
    syncServerTime(serverMillis, System.nanoTime());
  }

  public static void syncServerTime(long serverMillis, long monotonicNanos) {
    if (serverMillis <= 0) return;
    serverBaseMillis = serverMillis;
    serverBaseMonoNanos = monotonicNanos;
    serverClockSynced = true;
  }

  public static void resetServerTime() {
    serverClockSynced = false;
    serverBaseMillis = 0;
    serverBaseMonoNanos = 0;
  }

  public static long now() {
    return now(System.nanoTime(), System.currentTimeMillis());
  }

  public static long now(long monotonicNanos, long fallbackDeviceWallMillis) {
    if (!serverClockSynced) return fallbackDeviceWallMillis;
    long elapsedMs = Math.max(0L, (monotonicNanos - serverBaseMonoNanos) / 1_000_000L);
    return serverBaseMillis + elapsedMs;
  }

  public static long day(long now, int offset) {
    Calendar date = Calendar.getInstance(ZONE);
    date.setTimeInMillis(now);
    date.set(Calendar.HOUR_OF_DAY, 0);
    date.set(Calendar.MINUTE, 0);
    date.set(Calendar.SECOND, 0);
    date.set(Calendar.MILLISECOND, 0);
    date.add(Calendar.DAY_OF_MONTH, offset);
    return date.getTimeInMillis();
  }

  public static String label(long date) {
    SimpleDateFormat format = new SimpleDateFormat("EEE, dd/MM", VI);
    format.setTimeZone(ZONE);
    return format.format(date);
  }

  // lấy lại hạn giao của đơn cũ có lưu ngày và giờ dưới dạng nhãn
  static long legacyDeadline(String window, long now) {
    Matcher saved = SAVED_WINDOW.matcher(window);
    if (!saved.find()) return 0;
    Calendar date = Calendar.getInstance(ZONE);
    date.setTimeInMillis(now);
    SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT);
    format.setTimeZone(ZONE);
    format.setLenient(false);
    try {
      date.setTime(
          format.parse(saved.group(1) + "/" + date.get(Calendar.YEAR) + " " + saved.group(2)));
      long halfYear = 183L * 24 * 60 * 60 * 1000;
      if (date.getTimeInMillis() - now > halfYear) date.add(Calendar.YEAR, -1);
      else if (now - date.getTimeInMillis() > halfYear) date.add(Calendar.YEAR, 1);
      return date.getTimeInMillis();
    } catch (ParseException invalid) {
      return 0;
    }
  }

  private static final String[][] DRY_SLOTS = {
    {"09:00", "11:00", "08:00"},
    {"11:00", "13:00", "10:00"},
    {"13:00", "15:00", "12:00"},
    {"15:00", "17:00", "14:00"},
    {"17:00", "19:00", "16:00"},
    {"19:00", "21:00", "18:00"}
  };

  // lấy ca sáng từ cấu hình cho giỏ có đồ tươi và dùng 6 ca cố định (cách ≥ 60 phút) cho giỏ đồ khô
  public static List<Slot> slots(boolean fresh, List<AdminStore.Area> areas) {
    List<Slot> choices = new ArrayList<>();
    boolean hasActive = false;
    for (AdminStore.Area area : areas) {
      if (area.active) {
        hasActive = true;
        break;
      }
    }
    if (!hasActive) return choices;
    if (!fresh) {
      for (String[] slot : DRY_SLOTS) {
        choices.add(new Slot(slot[0], slot[1], minutes(slot[2])));
      }
      return choices;
    }
    for (AdminStore.Area area : areas) {
      int start = minutes(area.start), end = minutes(area.end), cutoff = minutes(area.cutoff);
      if (area.active
          && start >= 0
          && end > start
          && end <= 720
          && cutoff >= 0
          && cutoff < start
          && choices.stream()
              .noneMatch(slot -> slot.label.equals(area.start + " – " + area.end))) {
        choices.add(new Slot(area.start, area.end, cutoff));
      }
    }
    return choices;
  }

  private static long dateAt(long date, int minutes) {
    Calendar cutoff = Calendar.getInstance(ZONE);
    cutoff.setTimeInMillis(date);
    cutoff.set(Calendar.HOUR_OF_DAY, minutes / 60);
    cutoff.set(Calendar.MINUTE, minutes % 60);
    cutoff.set(Calendar.SECOND, 0);
    cutoff.set(Calendar.MILLISECOND, 0);
    return cutoff.getTimeInMillis();
  }

  private static int minutes(String value) {
    if (!value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return -1;
    return Integer.parseInt(value.substring(0, 2)) * 60 + Integer.parseInt(value.substring(3));
  }
}
