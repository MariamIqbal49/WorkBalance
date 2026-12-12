package com.workbalance.app;

final class HrDashboard extends Dashboard {
    HrDashboard(MainActivity ui) {
        super(ui);
    }

    @Override
    void render() {
        start(R.layout.activity_hr, "Welcome, Dear HR", ui.coverage::create);
        action(0, ui.coverage::directory, 0);
        action(1, ui.coverage::requests, 0);
        action(2, ui.duties::list, counters.duties());
        action(3, ui.coverage::analytics, 0);
        action(4, ui.finance::concerns, counters.concerns());
        action(5, this::calendarPage, 0);
        ui.findViewById(R.id.action_6).setOnClickListener(v -> ui.saveDatabase());
        int away = 0;
        for (Row e : db.query("SELECT * FROM staff")) if (ui.plan.away(e, day, day)) away++;
        metrics(
                count("staff"),
                away,
                count("requests WHERE status IN ('Pending','Manual review')"),
                count("duties WHERE state='Active'"));
        staffing(true);
        concerns("Employee concerns");
    }
}
