package com.workbalance.app;

import static com.workbalance.app.Dates.*;
import static com.workbalance.app.Screen.fmt;

import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.*;

abstract class Dashboard {
    final MainActivity ui;
    final Store db;
    final Counters counters;
    final String day = today();
    final int[] actions = {
        R.id.action_0,
        R.id.action_1,
        R.id.action_2,
        R.id.action_3,
        R.id.action_4,
        R.id.action_5,
        R.id.action_6
    };
    private View root;

    Dashboard(MainActivity ui) {
        this.ui = ui;
        db = ui.db;
        counters = new Counters(db, ui.role, ui.dept, ui.self);
    }

    abstract void render();

    void start(int layout, String welcome, Runnable primary) {
        ((TextView) ui.findViewById(R.id.title)).setText(welcome);
        root = ui.add(layout);
        ((TextView) root.findViewById(R.id.date_label))
                .setText(
                        android.text.format.DateFormat.getMediumDateFormat(ui)
                                .format(calendar(day).getTime()));
        root.findViewById(R.id.primary_action)
                .setOnClickListener(v -> ui.safe(() -> ui.navigate(primary)));
    }

    void action(int index, Runnable destination, int count) {
        Button b = root.findViewById(actions[index]);
        if (count > 0) {
            int len = b.length();
            SpannableString s = new SpannableString(counters.tag(b.getText().toString(), count));
            s.setSpan(new ForegroundColorSpan(ui.getColor(R.color.rose)), len, s.length(), 0);
            b.setText(s);
        }
        b.setOnClickListener(v -> ui.safe(() -> ui.navigate(destination)));
    }

    void metrics(Object... values) {
        int[] ids = {R.id.value_0, R.id.value_1, R.id.value_2, R.id.value_3};
        for (int i = 0; i < ids.length; i++)
            ((TextView) root.findViewById(ids[i])).setText(String.valueOf(values[i]));
    }

    int count(String source, Object... args) {
        return (int) db.value("count(*) v FROM " + source, args);
    }

    void graph(String label, double value, double capacity) {
        ui.label(label + "   ·   " + fmt(value) + " / " + fmt(capacity));
        ProgressBar bar = ui.add(R.layout.progress);
        bar.setProgress((int) Math.round(100 * value / Math.max(1, capacity)));
        bar.setContentDescription(label);
    }

    void calendarPage() {
        ui.calendarPage(month(day));
    }

    void concerns(String title) {
        ui.card(title);
        boolean empty = true;
        for (Row r :
                db.query(
                        "SELECT c.* FROM concerns c JOIN staff s ON s.id=c.staff WHERE"
                            + " c.state!='Resolved' AND (?='HR' OR (?='Manager' AND"
                            + " c.category='Workload' AND s.dept=?) OR (?='Finance' AND"
                            + " c.category='Salary') OR (?='Employee' AND c.staff=?)) ORDER BY c.id"
                            + " DESC LIMIT 4",
                        ui.role,
                        ui.role,
                        ui.dept,
                        ui.role,
                        ui.role,
                        ui.self)) {
            empty = false;
            ui.label(r.s("title") + " · " + r.s("state"));
        }
        if (empty) ui.label("No unresolved concerns.");
    }

    void staffing(boolean hr) {
        ui.card(hr ? "Department workload" : "Department capacity");
        for (String department : Accounts.DEPTS) {
            if (!hr && !department.equals(ui.dept)) continue;
            double hours = 0, capacity = 0;
            for (Row e : db.query("SELECT * FROM staff WHERE dept=?", department)) {
                hours += ui.plan.week(e);
                capacity += e.n("capacity");
            }
            if (capacity > 0) graph(department + " · hours", hours, capacity);
        }
        ui.card(hr ? "Coverage overview" : "Coverage pipeline");
        distribution(
                "SELECT status label,count(*) total FROM requests WHERE ?='HR' OR dept=? GROUP BY"
                        + " status",
                ui.role,
                ui.dept);
        ui.card(hr ? "Recent coverage requests" : "Requests requiring review");
        for (Row r :
                db.query(
                        "SELECT r.*,s.name FROM requests r JOIN staff s ON s.id=r.absent WHERE"
                                + " ?='HR' OR (r.dept=? AND r.status NOT IN ('Closed','Assigned'))"
                                + " ORDER BY r.id DESC LIMIT 5",
                        ui.role,
                        ui.dept)) {
            ui.label(
                    "CR-"
                            + r.id()
                            + " · "
                            + r.s("name")
                            + " · "
                            + r.s("status")
                            + "\n"
                            + r.s("title")
                            + " · "
                            + r.n("hours")
                            + " h/week");
        }
        ui.secondary(
                hr ? "All requests" : "Review requests", () -> ui.navigate(ui.coverage::requests));
        ui.card("Coverage calendar");
        MonthGrid.add(ui);
    }

    void distribution(String sql, Object... params) {
        java.util.List<Row> values = db.query(sql, params);
        if (values.isEmpty()) {
            ui.label("No records yet.");
            return;
        }
        StatusRing ring = ui.add(R.layout.status_ring);
        ring.bind(values);
        for (int i = 0; i < values.size(); i++) {
            Row r = values.get(i);
            TextView label = ui.label("●   " + r.s("label") + "   " + r.n("total"));
            SpannableString text = new SpannableString(label.getText());
            text.setSpan(new ForegroundColorSpan(ring.color(i)), 0, 1, 0);
            label.setText(text);
        }
    }
}
