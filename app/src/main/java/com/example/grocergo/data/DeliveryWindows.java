package com.example.grocergo.data;

import java.text.SimpleDateFormat;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// quản lý ngày giao và giờ chốt theo giờ địa phương
public final class DeliveryWindows {
    private static final Locale VI=Locale.forLanguageTag("vi-VN");
    private static final Pattern SAVED_WINDOW=Pattern.compile("(\\d{2}/\\d{2}) · \\d{2}:\\d{2} – (\\d{2}:\\d{2})$");

    public static final class Slot {
        public final String label;
        final int cutoffMinutes,endMinutes;

        Slot(String start,String end,int cutoffMinutes) {
            label=start+" – "+end;
            this.cutoffMinutes=cutoffMinutes;
            endMinutes=minutes(end);
        }

        public boolean available(long date,long now) { return now<=dateAt(date,cutoffMinutes); }
        long deadline(long date) { return dateAt(date,endMinutes); }
    }

    private DeliveryWindows() {}

    public static long day(long now,int offset) {
        Calendar date=Calendar.getInstance();
        date.setTimeInMillis(now);
        date.set(Calendar.HOUR_OF_DAY,0);
        date.set(Calendar.MINUTE,0);
        date.set(Calendar.SECOND,0);
        date.set(Calendar.MILLISECOND,0);
        date.add(Calendar.DAY_OF_MONTH,offset);
        return date.getTimeInMillis();
    }

    public static String label(long date) { return new SimpleDateFormat("EEE, dd/MM",VI).format(date); }

    // lấy lại hạn giao của đơn cũ có lưu ngày và giờ dưới dạng nhãn
    static long legacyDeadline(String window,long now) {
        Matcher saved=SAVED_WINDOW.matcher(window);
        if(!saved.find()) return 0;
        Calendar date=Calendar.getInstance();
        date.setTimeInMillis(now);
        SimpleDateFormat format=new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT);
        format.setLenient(false);
        try {
            date.setTime(format.parse(saved.group(1)+"/"+date.get(Calendar.YEAR)+" "+saved.group(2)));
            long halfYear=183L*24*60*60*1000;
            if(date.getTimeInMillis()-now>halfYear) date.add(Calendar.YEAR,-1);
            else if(now-date.getTimeInMillis()>halfYear) date.add(Calendar.YEAR,1);
            return date.getTimeInMillis();
        } catch(ParseException invalid) {
            return 0;
        }
    }

    // lấy ca sáng từ cấu hình cho giỏ có đồ tươi và dùng ca cố định cho giỏ đồ khô
    static List<Slot> slots(boolean fresh,List<AdminStore.Area> areas) {
        List<Slot> choices=new ArrayList<>();
        if(fresh) {
            for(AdminStore.Area area:areas) {
                int start=minutes(area.start), end=minutes(area.end), cutoff=minutes(area.cutoff);
                if(area.active && start>=0 && end>start && end<=720 && cutoff>=0 && cutoff<start
                        && choices.stream().noneMatch(slot -> slot.label.equals(area.start+" – "+area.end))) {
                    choices.add(new Slot(area.start,area.end,cutoff));
                }
            }
        } else {
            for(int hour=9;hour<=19;hour+=2) {
                choices.add(new Slot(String.format(Locale.ROOT,"%02d:00",hour),
                    String.format(Locale.ROOT,"%02d:00",hour+2),(hour-1)*60));
            }
        }
        return choices;
    }

    private static long dateAt(long date,int minutes) {
        Calendar cutoff=Calendar.getInstance();
        cutoff.setTimeInMillis(date);
        cutoff.set(Calendar.HOUR_OF_DAY,minutes/60);
        cutoff.set(Calendar.MINUTE,minutes%60);
        return cutoff.getTimeInMillis();
    }

    private static int minutes(String value) {
        if(!value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return -1;
        return Integer.parseInt(value.substring(0,2))*60+Integer.parseInt(value.substring(3));
    }
}
