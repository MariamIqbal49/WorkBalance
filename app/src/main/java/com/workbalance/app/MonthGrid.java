package com.workbalance.app;

import static com.workbalance.app.Dates.*;

import android.widget.*;

import java.util.*;

final class MonthGrid {
    private MonthGrid() {}

    static void add(MainActivity ui) {
        Calendar month = calendar(today());
        String period = month(today());
        month.set(Calendar.DAY_OF_MONTH, 1);
        Set<Integer> ends = new HashSet<>();
        for (Row event :
                ui.db.query(
                        "SELECT finish FROM requests WHERE status='Assigned' AND"
                                + " substr(finish,1,7)=? AND (?='HR' OR dept=?)",
                        period,
                        ui.role,
                        ui.dept)) ends.add(calendar(event.s("finish")).get(Calendar.DAY_OF_MONTH));
        ui.label(android.text.format.DateFormat.format("MMMM yyyy", month).toString());
        int offset = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int last = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        String[] days = {"M", "T", "W", "T", "F", "S", "S"};
        LinearLayout card = ui.box;
        for (int row = -1; row * 7 < offset + last; row++) {
            ui.box = card;
            ui.box = ui.add(R.layout.calendar_week);
            for (int col = 0; col < 7; col++) {
                int d = row * 7 + col - offset + 1;
                TextView cell = ui.add(R.layout.calendar_day);
                cell.setText(row < 0 ? days[col] : d < 1 || d > last ? "" : String.valueOf(d));
                if (ends.contains(d)) {
                    cell.setBackgroundResource(R.drawable.date_mark);
                    cell.setTextColor(ui.getColor(R.color.wb_white));
                    cell.setContentDescription("Handover due on " + d);
                }
            }
        }
        ui.box = card;
        ui.label(
                ends.isEmpty()
                        ? "No handovers due this month."
                        : "Highlighted dates mark upcoming handovers.");
    }
}
