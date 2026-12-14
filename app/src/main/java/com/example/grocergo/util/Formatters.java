package com.example.grocergo.util;

import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.Locale;

public final class Formatters {
    private Formatters() {}

    public static String money(int amount) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount) + "đ";
    }

    public static String weight(int grams) {
        if (grams < 1000) return grams + " g";
        int remainder = grams % 1000;
        return grams / 1000 + (remainder == 0 ? "" : "," + String.format(Locale.ROOT, "%03d", remainder).replaceFirst("0+$", "")) + " kg";
    }

    public static String searchKey(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .replace('đ', 'd');
    }

    public static String digits(CharSequence value) {
        return value.toString().replaceAll("[^0-9]", "");
    }

    public static int number(CharSequence value) {
        try {
            return Integer.parseInt(digits(value));
        } catch (NumberFormatException error) {
            return 0;
        }
    }
}
