package com.workbalance.app;

import java.util.*;

interface Store {
    List<Row> query(String sql, Object... params);

    void exec(String sql, Object... params);

    void transaction(Runnable action);

    default Row first(String sql, Object... params) {
        List<Row> rows = query(sql, params);
        return rows.isEmpty() ? new Row() : rows.get(0);
    }

    default int inserted() {
        return first("SELECT last_insert_rowid() id").id();
    }

    default double value(String expr, Object... params) {
        return first("SELECT " + expr, params).number("v");
    }
}
