package com.workbalance.app;

import static com.workbalance.app.Dates.*;
import static com.workbalance.app.Planner.*;
import static com.workbalance.app.Screen.*;

import android.widget.*;

import java.util.*;

final class Finance {
    final MainActivity ui;
    final Planner plan;
    final Store db;

    Finance(MainActivity ui) {
        this.ui = ui;
        plan = ui.plan;
        db = ui.db;
    }

    void payroll() {
        ui.show("Payroll review");
        ui.card("Create payroll");
        List<Row> all = db.query("SELECT * FROM staff ORDER BY name");
        Spinner choice = ui.pick("Employee", ui.names(all));
        EditText day = ui.date("Choose a date in the payroll month", today());
        ui.button(
                "Calculate payroll",
                () ->
                        ui.navigate(
                                () ->
                                        calculate(
                                                all.get(choice.getSelectedItemPosition()),
                                                month(need(day)))));
        ui.card("Coverage compensation");
        ui.label(
                "Estimates use PKR "
                        + RATE
                        + "/h. Payroll uses approved hours at the verified rate.");
        for (Row row :
                db.query(
                        "SELECT d.*,r.title,coalesce((SELECT sum(hours) FROM extra x WHERE"
                            + " x.duty=d.id AND x.state='Approved'),0) verified FROM duties d JOIN"
                            + " requests r ON d.request=r.id WHERE d.state IN ('Active','Closed')"
                            + " ORDER BY d.id DESC")) {
            ui.label(
                    "CR-"
                            + row.n("request")
                            + " · "
                            + ui.name(row.n("staff"))
                            + " · "
                            + row.s("state")
                            + "\n"
                            + row.s("title")
                            + "\n"
                            + row.n("hours")
                            + " h/week × "
                            + RATE
                            + " = PKR "
                            + fmt(row.n("hours") * RATE)
                            + "/week\nApproved "
                            + fmt(row.number("verified"))
                            + " h · Estimated PKR "
                            + fmt(row.number("verified") * RATE)
                            + "\nMonthly allowance PKR "
                            + fmt(row.number("pay")));
        }
        ui.card("Approved hours awaiting payment");
        for (Row row :
                db.query(
                        "SELECT d.staff,substr(x.day,1,7) period,sum(x.hours) hours FROM extra x"
                                + " JOIN duties d ON d.id=x.duty WHERE x.state='Approved' AND NOT"
                                + " EXISTS(SELECT 1 FROM payroll p WHERE p.staff=d.staff AND"
                                + " p.period=substr(x.day,1,7) AND p.state='Published') GROUP BY"
                                + " d.staff,substr(x.day,1,7)")) {
            ui.secondary(
                    ui.name(row.n("staff"))
                            + " · "
                            + row.s("period")
                            + " · "
                            + fmt(row.number("hours"))
                            + " h",
                    () ->
                            ui.navigate(
                                    () ->
                                            calculate(
                                                    plan.employee(row.n("staff")),
                                                    row.s("period"))));
        }
        for (Row p :
                db.query("SELECT * FROM payroll WHERE state!='Published' ORDER BY period DESC")) {
            ui.card(ui.name(p.n("staff")) + " · " + p.s("period"));
            ui.label(
                    p.s("state")
                            + " · Difference PKR "
                            + fmt(p.number("net") - p.number("actual")));
            ui.secondary(
                    "Review payroll",
                    () -> ui.navigate(() -> calculate(plan.employee(p.n("staff")), p.s("period"))));
        }
    }

    void calculate(Row e, String period) {
        ui.show("Payroll reconciliation");
        Row p = db.first("SELECT * FROM payroll WHERE staff=? AND period=?", e.id(), period);
        if (p.is("state", "Published")) {
            slip(p);
            return;
        }
        double allowance =
                db.value(
                        "coalesce(sum(d.pay),0) v FROM duties d JOIN requests r ON r.id=d.request"
                                + " WHERE d.staff=? AND d.state IN('Active','Closed') AND ? BETWEEN"
                                + " substr(r.start,1,7) AND substr(r.finish,1,7)",
                        e.id(),
                        period);
        double hours =
                db.value(
                        "coalesce(sum(x.hours),0) v FROM extra x JOIN duties d ON d.id=x.duty WHERE"
                                + " d.staff=? AND x.state='Approved' AND substr(x.day,1,7)=?",
                        e.id(),
                        period);
        ui.card(e.s("name") + " · " + period);
        ui.label("Allowance PKR " + fmt(allowance) + " · " + fmt(hours) + " approved hours");
        EditText basic = ui.number("Basic salary", p.isEmpty() ? e.n("salary") : p.n("basic")),
                rate = ui.number("Hourly rate", p.isEmpty() ? RATE : p.n("rate")),
                tax = ui.number("Verified tax", p.n("tax")),
                deductions = ui.number("Authorized deductions", p.n("deductions")),
                actual = ui.number("Actual payment", p.number("actual"));
        TextView preview = ui.label("");
        Runnable update =
                () -> {
                    try {
                        double
                                net =
                                        num(basic)
                                                + allowance
                                                + hours * num(rate)
                                                - num(tax)
                                                - num(deductions),
                                diff = net - decimal(actual);
                        preview.setText(
                                "Expected net PKR "
                                        + fmt(net)
                                        + "\n"
                                        + (diff == 0
                                                ? "Matched"
                                                : (diff > 0 ? "Underpayment" : "Overpayment")
                                                        + " PKR "
                                                        + fmt(Math.abs(diff))));
                    } catch (IllegalArgumentException ex) {
                        preview.setText("Check the amounts.");
                    }
                };
        for (EditText input : new EditText[] {basic, rate, tax, deductions, actual})
            ui.changed(input, update);
        update.run();
        ui.secondary(
                "Use calculated net payment",
                () ->
                        actual.setText(
                                String.valueOf(
                                        num(basic)
                                                + allowance
                                                + hours * num(rate)
                                                - num(tax)
                                                - num(deductions))));
        EditText note = ui.field("Verification or correction note", p.s("note"));
        CheckBox publish =
                ui.tick("Payment confirmed outside WorkBalance. Publish payslip.", false);
        ui.save(
                "Save payroll",
                () -> {
                    double
                            net =
                                    num(basic)
                                            + allowance
                                            + hours * num(rate)
                                            - num(tax)
                                            - num(deductions),
                            paid = decimal(actual);
                    check(
                            net >= 0 && (hours == 0 || num(rate) > 0),
                            "Check net pay and hourly rate.");
                    if (publish.isChecked()) {
                        check(net == paid, "Resolve the payment difference first.");
                        check(
                                db.first(
                                                "SELECT x.id FROM extra x JOIN duties d ON"
                                                    + " d.id=x.duty WHERE d.staff=? AND"
                                                    + " substr(x.day,1,7)=? AND x.state='Pending'",
                                                e.id(),
                                                period)
                                        .isEmpty(),
                                "Review pending hours first.");
                    }
                    db.exec(
                            "INSERT OR REPLACE INTO"
                                + " payroll(id,staff,period,basic,allowance,hours,rate,tax,deductions,net,actual,state,note,paid)"
                                + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                            p.isEmpty() ? null : p.id(),
                            e.id(),
                            period,
                            num(basic),
                            allowance,
                            hours,
                            num(rate),
                            num(tax),
                            num(deductions),
                            net,
                            paid,
                            publish.isChecked() ? "Published" : net == paid ? "Draft" : "Review",
                            need(note),
                            publish.isChecked() ? today() : "");
                    db.exec("UPDATE staff SET salary=? WHERE id=?", num(basic), e.id());
                    if (publish.isChecked())
                        plan.alert("Employee:" + e.id(), "Payslip published · " + period);
                });
    }

    void slips() {
        ui.show("Published payslips");
        List<Row> rows =
                db.query(
                        "SELECT * FROM payroll WHERE state='Published' AND (?='Finance' OR staff=?)"
                                + " ORDER BY period DESC",
                        ui.role,
                        ui.self);
        if (rows.isEmpty()) ui.label("No published payslips yet.");
        else ui.search();
        for (Row p : rows) slip(p);
    }

    void showSlip(Row p) {
        ui.show("Payslip");
        slip(p);
    }

    void slip(Row p) {
        String title = ui.name(p.n("staff")) + " · " + p.s("period");
        String body =
                "WorkBalance · "
                        + title
                        + "\nPayment PAY-PR-"
                        + p.id()
                        + " · "
                        + p.s("paid")
                        + "\nBasic salary   "
                        + fmt(p.number("basic"))
                        + "\nDuty allowance   "
                        + fmt(p.number("allowance"))
                        + "\nOvertime   "
                        + fmt(p.number("hours"))
                        + " h × "
                        + fmt(p.number("rate"))
                        + "\nGross   "
                        + fmt(
                                p.number("basic")
                                        + p.number("allowance")
                                        + p.number("hours") * p.number("rate"))
                        + "\nTax   "
                        + fmt(p.number("tax"))
                        + "\nDeductions   "
                        + fmt(p.number("deductions"))
                        + "\nNet paid   PKR "
                        + fmt(p.number("net"));
        ui.card(title);
        ui.label(body);
        ui.secondary("Save payslip", () -> ui.download(p, body));
    }

    void concerns() {
        ui.show("Employee concerns");
        if (ui.is("Employee")) {
            ui.card("Contact your team");
            ui.button(
                    "Raise concern",
                    () ->
                            ui.navigate(
                                    () -> {
                                        ui.show("Raise concern");
                                        ui.card("Details");
                                        Spinner category =
                                                ui.pick("Category", "Workload", "Salary", "Other");
                                        EditText subject = ui.field("Subject", ""),
                                                details = ui.field("Details", "");
                                        ui.save(
                                                "Submit concern",
                                                () -> {
                                                    db.exec(
                                                            "INSERT INTO"
                                                                + " concerns(staff,category,title,details,day)"
                                                                + " VALUES(?,?,?,?,?)",
                                                            ui.self,
                                                            sel(category),
                                                            need(subject),
                                                            need(details),
                                                            today());
                                                    plan.alert(
                                                            "HR",
                                                            "New " + sel(category) + " concern");
                                                    if (!sel(category).equals("Other"))
                                                        plan.alert(
                                                                sel(category).equals("Salary")
                                                                        ? "Finance"
                                                                        : "Manager:" + ui.dept,
                                                                "New concern · " + need(subject));
                                                });
                                    }));
        }
        ui.search("Open", "In review", "Resolved");
        for (Row c :
                db.query(
                        "SELECT c.* FROM concerns c JOIN staff e ON e.id=c.staff WHERE ?='HR' OR"
                            + " (?='Manager' AND e.dept=? AND category='Workload') OR (?='Finance'"
                            + " AND category='Salary') OR c.staff=? ORDER BY c.id DESC",
                        ui.role,
                        ui.role,
                        ui.dept,
                        ui.role,
                        ui.self)) {
            ui.card(c.s("title") + " · " + c.s("state")).setTag(c.s("state"));
            ui.label(
                    ui.name(c.n("staff"))
                            + " · "
                            + c.s("category")
                            + " · "
                            + c.s("day")
                            + "\n"
                            + c.s("details"));
            for (Row reply : db.query("SELECT * FROM replies WHERE concern=? ORDER BY id", c.id()))
                ui.label(reply.s("author") + " · " + reply.s("day") + "\n" + reply.s("note"));
            if (!ui.is("Employee") && !c.is("state", "Resolved"))
                ui.secondary(
                        "Review concern",
                        () ->
                                ui.navigate(
                                        () -> {
                                            ui.show("Review concern");
                                            ui.card(c.s("title"));
                                            ui.label(c.s("details"));
                                            Spinner state =
                                                    ui.pick(
                                                            "Status",
                                                            "In review",
                                                            "Resolved",
                                                            "Open");
                                            EditText note =
                                                    ui.field("Review or resolution note", "");
                                            ui.save(
                                                    "Save response",
                                                    () -> {
                                                        db.exec(
                                                                "UPDATE concerns SET state=? WHERE"
                                                                        + " id=?",
                                                                sel(state),
                                                                c.id());
                                                        db.exec(
                                                                "INSERT INTO"
                                                                    + " replies(concern,day,author,note)"
                                                                    + " VALUES(?,?,?,?)",
                                                                c.id(),
                                                                today(),
                                                                ui.role,
                                                                need(note));
                                                        plan.alert(
                                                                "Employee:" + c.n("staff"),
                                                                "Concern "
                                                                        + sel(state)
                                                                        + " · "
                                                                        + c.s("title"));
                                                    });
                                        }));
        }
    }
}
