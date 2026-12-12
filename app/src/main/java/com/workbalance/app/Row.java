package com.workbalance.app;

import java.util.*;

final class Row extends LinkedHashMap<String, String> {
    String s(String key) {
        String v = get(key);
        return v == null ? "" : v;
    }

    double number(String key) {
        return s(key).isEmpty() ? 0 : Double.parseDouble(s(key));
    }

    int n(String key) {
        return (int) number(key);
    }

    int id() {
        return n("id");
    }

    boolean is(String key, String value) {
        return s(key).equals(value);
    }
}
