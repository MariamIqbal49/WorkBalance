package com.workbalance.app;

final class DepartmentManagerDashboard extends Dashboard {
    DepartmentManagerDashboard(MainActivity ui) {
        super(ui);
    }

    @Override
    void render() {
        start(R.layout.activity_dept_manager, ui.dept + " Department", ui.coverage::requests);
        action(0, ui.coverage::requests, counters.recommendations());
        action(1, ui.duties::list, counters.duties());
        action(2, ui.duties::hours, counters.overtime());
        action(3, ui.finance::concerns, counters.concerns());
        action(4, this::calendarPage, 0);
        metrics(
                counters.recommendations(),
                count(
                        "duties d JOIN requests r ON r.id=d.request WHERE r.dept=? AND"
                                + " d.state='Active'",
                        ui.dept),
                counters.overtime(),
                counters.concerns());
        staffing(false);
        ui.card("Overtime approvals");
        if (counters.overtime() == 0) ui.label("No pending entries.");
        for (Row x :
                db.query(
                        "SELECT x.*,d.staff FROM extra x JOIN duties d ON d.id=x.duty JOIN requests"
                                + " r ON r.id=d.request WHERE r.dept=? AND x.state='Pending'",
                        ui.dept)) {
            ui.secondary(
                    ui.name(x.n("staff")) + " · " + x.s("day") + " · " + x.s("hours") + " h",
                    () -> ui.navigate(ui.duties::hours));
        }
        concerns("Workload concerns");
    }
}
