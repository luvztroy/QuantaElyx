package com.quanta.core;

import java.util.Map;

public class QuantaStrings {
    public static Map<String, String> strings;

    public static String get(String key, String defValue) {
        try {
            if (strings != null) {
                String v = strings.get(key);
                if (v != null) return v;
            }
        } catch (Exception ignored) {}
        return defValue;
    }
}
