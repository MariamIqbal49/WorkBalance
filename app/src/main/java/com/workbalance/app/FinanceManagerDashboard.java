package com.workbalance.app;

import static com.workbalance.app.Screen.fmt;

final class FinanceManagerDashboard extends Dashboard {
    FinanceManagerDashboard(MainActivity ui) {
        super(ui);
    }

    @Override
    void render() {
        start(R.layout.activity_finance_manager, "Welcome, Finance Manager", ui.finance::payroll);
        action(0, ui.finance::payroll, counters.payroll());
        action(1, ui.finance::slips, 0);
        action(2, ui.finance::concerns, counters.concerns());
        metrics(
                count("payroll"),
                count("payroll WHERE state!='Published'"),
                count("payroll WHERE net!=actual AND state!='Published'"),
                counters.concerns());
        ui.card("Payroll reconciliation");
        for (Row p : db.query("SELECT * FROM payroll ORDER BY period DESC,id DESC LIMIT 5")) {
            graph(
                    ui.name(p.n("staff")) + " · paid / expected (PKR)",
                    p.number("actual"),
                    p.number("net"));
        }
        ui.card("Payroll status");
        distribution("SELECT state label,count(*) total FROM payroll GROUP BY state");
        ui.card("Approved overtime awaiting payment");
        boolean empty = true;
        for (Row r :
                db.query(
                        "SELECT d.staff,substr(x.day,1,7) period,sum(x.hours) total FROM extra x"
                                + " JOIN duties d ON x.duty=d.id WHERE x.state='Approved' AND NOT"
                                + " EXISTS(SELECT 1 FROM payroll p WHERE p.staff=d.staff AND"
                                + " p.period=substr(x.day,1,7) AND p.state='Published') GROUP BY"
                                + " d.staff,substr(x.day,1,7)")) {
            empty = false;
            ui.secondary(
                    ui.name(r.n("staff"))
                            + " · "
                            + r.s("period")
                            + " · "
                            + fmt(r.number("total"))
                            + " h",
                    () ->
                            ui.navigate(
                                    () ->
                                            ui.finance.calculate(
                                                    ui.plan.employee(r.n("staff")),
                                                    r.s("period"))));
        }
        if (empty) ui.label("No unpaid approved hours.");
        ui.card("Payroll review queue");
        for (Row p :
                db.query("SELECT * FROM payroll WHERE state!='Published' ORDER BY period DESC")) {
            ui.secondary(
                    ui.name(p.n("staff"))
                            + " · "
                            + p.s("state")
                            + " · PKR "
                            + fmt(p.number("net") - p.number("actual"))
                            + " difference",
                    () ->
                            ui.navigate(
                                    () ->
                                            ui.finance.calculate(
                                                    ui.plan.employee(p.n("staff")),
                                                    p.s("period"))));
        }
        concerns("Salary correction requests");
    }
}
