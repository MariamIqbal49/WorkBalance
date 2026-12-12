package com.workbalance.app;

import static com.workbalance.app.Screen.fmt;

final class EmployeeDashboard extends Dashboard {
    EmployeeDashboard(MainActivity ui) {
        super(ui);
    }

    @Override
    void render() {
        int id = ui.self;
        Row person = ui.plan.employee(id);
        start(R.layout.activity_employee, "Welcome, " + person.s("name"), this::selectDuty);
        action(0, ui.duties::list, counters.duties());
        action(1, ui.duties::hours, 0);
        action(2, ui.finance::slips, 0);
        action(3, ui.finance::concerns, 0);
        action(4, this::calendarPage, 0);
        double hours = ui.plan.week(person);
        double approved =
                db.value(
                        "coalesce(sum(x.hours),0) v FROM extra x JOIN duties d ON d.id=x.duty WHERE"
                                + " d.staff=? AND x.state='Approved'",
                        id);
        metrics(
                fmt(hours) + " h",
                count("duties WHERE staff=? AND state='Active'", id),
                fmt(approved) + " h",
                count("concerns WHERE staff=? AND state!='Resolved'", id));
        ui.card("My workload");
        graph("Hours this week", hours, person.n("capacity"));
        ui.label(
                "Regular "
                        + person.n("regular")
                        + " h · Additional "
                        + fmt(hours - person.n("regular"))
                        + " h\nAvailable for coverage "
                        + fmt(Math.max(0, Planner.limit(person.n("capacity")) - hours))
                        + " h");
        for (Row x :
                db.query(
                        "SELECT x.state,sum(x.hours) total FROM extra x JOIN duties d ON"
                                + " d.id=x.duty WHERE d.staff=? AND x.day BETWEEN ? AND ? GROUP BY"
                                + " x.state",
                        id,
                        Dates.monday(day),
                        Dates.add(Dates.monday(day), 6)))
            ui.label(x.s("state") + " · " + fmt(x.number("total")) + " h logged");
        ui.card("Latest published payslip");
        Row p =
                db.first(
                        "SELECT * FROM payroll WHERE staff=? AND state='Published' ORDER BY period"
                                + " DESC LIMIT 1",
                        id);
        if (p.isEmpty()) ui.label("No published payslips yet.");
        else {
            ui.label(
                    p.s("period")
                            + " · Net pay PKR "
                            + fmt(p.number("net"))
                            + "\nBasic "
                            + fmt(p.number("basic"))
                            + " · Allowance "
                            + fmt(p.number("allowance"))
                            + "\nOvertime "
                            + fmt(p.number("hours") * p.number("rate"))
                            + " · Tax and deductions "
                            + fmt(p.number("tax") + p.number("deductions")));
            ui.secondary("View payslip", () -> ui.navigate(() -> ui.finance.showSlip(p)));
        }
        ui.card("My temporary duties");
        for (Row r :
                db.query(
                        "SELECT d.*,r.title FROM duties d JOIN requests r ON r.id=d.request WHERE"
                                + " d.staff=? AND d.state IN ('Active','Pending','Accepted')",
                        id))
            ui.label(r.s("title") + " · " + r.s("state") + " · " + r.s("hours") + " h/week");
        ui.secondary("All duties", () -> ui.navigate(ui.duties::list));
        ui.card("Recent additional hours");
        for (Row x :
                db.query(
                        "SELECT x.* FROM extra x JOIN duties d ON d.id=x.duty WHERE d.staff=? ORDER"
                                + " BY day DESC LIMIT 5",
                        id)) ui.label(x.s("day") + " · " + x.s("hours") + " h · " + x.s("state"));
        ui.secondary("View entries", () -> ui.navigate(ui.duties::hours));
    }

    private void selectDuty() {
        ui.show("Record additional hours");
        ui.card("Choose a temporary duty");
        boolean empty = true;
        for (Row d :
                db.query(
                        "SELECT * FROM duties WHERE staff=? AND state IN ('Active','Closed') ORDER"
                                + " BY id DESC",
                        ui.self)) {
            Row r = db.first("SELECT * FROM requests WHERE id=?", d.n("request"));
            empty = false;
            ui.button(
                    r.s("title") + " · " + d.s("state"),
                    () -> ui.navigate(() -> ui.duties.record(d, r)));
        }
        if (empty) ui.label("No approved duties yet.");
    }
}
