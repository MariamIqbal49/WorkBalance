package com.workbalance.app;

import static com.workbalance.app.Dates.*;
import static com.workbalance.app.Planner.*;
import static com.workbalance.app.Screen.*;

import android.widget.*;

import java.util.*;

final class Duties {
    final MainActivity ui;
    final Store db;
    final Planner plan;

    Duties(MainActivity ui) {
        this.ui = ui;
        db = ui.db;
        plan = ui.plan;
    }

    List<Row> team(int id) {
        return db.query("SELECT * FROM duties WHERE request=? AND state='Active' ORDER BY id", id);
    }

    void list() {
        ui.show(ui.is("Employee") ? "My duties" : "Assignments & handover");
        ui.search("Active", "Closed", "Pending", "Accepted", "Declined");
        int initial = ui.content.getChildCount();
        for (Row r :
                db.query(
                        "SELECT * FROM requests WHERE (?='HR' OR (?='Manager' AND dept=?) OR"
                                + " (?='Employee' AND (backup=? OR id IN(SELECT request FROM duties"
                                + " WHERE staff=?)))) ORDER BY id DESC",
                        ui.role,
                        ui.role,
                        ui.dept,
                        ui.role,
                        ui.self,
                        ui.self)) {
            if (r.is("status", "Assigned") && ui.is("Employee") && r.n("backup") == ui.self) {
                ui.card("Backup · " + r.s("title")).setTag(r.s("standby"));
                ui.label(r.s("start") + " to " + r.s("finish"));
                for (Row duty : team(r.id()))
                    if (duty.n("staff") == r.n("lead"))
                        for (Row task : plan.parts(duty.id()))
                            ui.label(task.s("title") + " · " + task.s("portion") + " h/week");
                ui.label(
                        ui.name(r.n("lead"))
                                + " · "
                                + r.s("standby")
                                + "\n"
                                + "Standby only. No hours or allowance until separately"
                                + " assigned.");
                if (r.is("standby", "Pending"))
                    for (String answer : new String[] {"Accepted", "Declined"})
                        ui.save(
                                answer.equals("Accepted") ? "Accept standby" : "Decline standby",
                                () -> {
                                    db.exec(
                                            "UPDATE requests SET standby=? WHERE id=?",
                                            answer,
                                            r.id());
                                    plan.manager(r, "Backup " + answer);
                                });
            }
            for (Row d :
                    db.query(
                            "SELECT * FROM duties WHERE request=? AND (?='0' OR staff=?) AND"
                                    + " state!='Withdrawn'",
                            r.id(),
                            ui.self,
                            ui.self)) {
                ui.card(r.s("title") + " · " + d.s("state")).setTag(d.s("state"));
                if (!r.s("returned").isEmpty() && d.is("state", "Active"))
                    ui.label(
                            "The absent employee returned on "
                                    + r.s("returned")
                                    + ". Complete the handover to close this duty.");
                ui.label(
                        ui.name(d.n("staff"))
                                + (r.n("lead") == d.n("staff") ? " · Primary" : "")
                                + "\n"
                                + r.s("start")
                                + " to "
                                + r.s("finish")
                                + "\n"
                                + d.s("hours")
                                + " h/week · PKR "
                                + fmt(d.number("pay"))
                                + "/month\n"
                                + r.s("details")
                                + "\n"
                                + d.s("brief"));
                for (Row task : plan.parts(d.id()))
                    ui.label(task.s("title") + " · " + task.s("portion") + " h");
                if (ui.is("Employee") && (d.is("state", "Pending") || d.is("state", "Accepted"))) {
                    ui.label(
                            "Estimated PKR "
                                    + RATE
                                    + "/h · PKR "
                                    + fmt(RATE * d.n("hours"))
                                    + "/week");
                    if (d.is("state", "Pending"))
                        ui.save("Accept", () -> plan.respond(d, ui.self, true, ""));
                    ui.secondary(
                            d.is("state", "Pending") ? "Decline" : "Cancel consent",
                            () ->
                                    ui.navigate(
                                            () -> {
                                                ui.show("Withdraw consent");
                                                ui.card(r.s("title"));
                                                EditText reason = ui.field("Reason", "");
                                                ui.save(
                                                        "Confirm cancellation",
                                                        () ->
                                                                plan.respond(
                                                                        d,
                                                                        ui.self,
                                                                        false,
                                                                        need(reason)));
                                            }));
                }
                if (d.is("state", "Declined")) ui.label(d.s("notes"));
                if (d.is("state", "Active") || d.is("state", "Closed"))
                    ui.label(
                            "Handover " + Integer.bitCount(d.n("checks")) + "/3 · " + d.s("notes"));
                if (d.is("state", "Active")) {
                    if (ui.is("Employee"))
                        ui.secondary("Record hours", () -> ui.navigate(() -> record(d, r)));
                    if (ui.is("Manager"))
                        ui.secondary("Manage handover", () -> ui.navigate(() -> handover(d, r)));
                }
            }
            if (ui.is("Employee") || !r.is("status", "Assigned")) continue;
            ui.card("Continuity · CR-" + r.id()).setTag("Active");
            ui.label(
                    "Primary · "
                            + ui.name(r.n("lead"))
                            + "\nBackup · "
                            + (r.n("backup") == 0
                                    ? "Not selected"
                                    : ui.name(r.n("backup")) + " · " + r.s("standby"))
                            + "\nReview every "
                            + r.s("intervalDays")
                            + " days · "
                            + (r.s("due").compareTo(r.s("finish")) > 0
                                    ? "No review before return"
                                    : r.s("due")));
            if (ui.is("Manager")) {
                ui.secondary("Continuity plan", () -> ui.navigate(() -> continuity(r)));
                ui.secondary("Review workload", () -> ui.navigate(() -> review(r)));
            }
            for (Row h : db.query("SELECT * FROM reviews WHERE request=? ORDER BY id DESC", r.id()))
                ui.label(h.s("day") + "\n" + h.s("workload") + h.s("notes"));
        }
        if (ui.content.getChildCount() == initial) ui.label("No duty records yet.");
    }

    void continuity(Row r) {
        ui.show("Continuity plan");
        ui.card(r.s("title"));
        List<Row> team = team(r.id());
        String[] names = new String[team.size()];
        int selected = 0;
        for (int i = 0; i < team.size(); i++) {
            names[i] = ui.name(team.get(i).n("staff"));
            if (team.get(i).n("staff") == r.n("lead")) selected = i;
        }
        Spinner lead = ui.pick("Primary replacement", names);
        lead.setSelection(selected);
        Spinner backup = ui.pick("Qualified backup", "None");
        List<Integer> ids = new ArrayList<>();
        ui.watch(
                lead,
                i -> {
                    Row d = team.get(i);
                    ids.clear();
                    ids.add(0);
                    List<String> labels = new ArrayList<>();
                    labels.add("None");
                    for (Candidate c : plan.candidates(r, plan.parts(d.id()), d.n("hours"))) {
                        boolean member = false;
                        for (Row x : team) if (x.n("staff") == c.e.id()) member = true;
                        if (!member
                                && c.eligible()
                                && !(r.n("backup") == c.e.id() && r.is("standby", "Declined"))) {
                            ids.add(c.e.id());
                            labels.add(c.e.s("name") + " · " + c.free + " h free");
                        }
                    }
                    ui.options(backup, labels);
                    backup.setSelection(Math.max(0, ids.indexOf(r.n("backup"))));
                });
        ui.label(
                "Standby requires consent and does not allocate hours. Arrange a new assignment if"
                        + " cover is required.");
        Spinner days = ui.pick("Review interval in days", "7", "14", "28");
        days.setSelection(r.n("intervalDays") == 7 ? 0 : r.n("intervalDays") == 14 ? 1 : 2);
        ui.save(
                "Save continuity plan",
                () -> {
                    check(!ids.isEmpty(), "Choose a primary replacement.");
                    int primary = team.get(lead.getSelectedItemPosition()).n("staff"),
                            spare = ids.get(backup.getSelectedItemPosition()),
                            interval = Integer.parseInt(sel(days));
                    String state = r.s("standby");
                    if (primary != r.n("lead") || spare != r.n("backup")) {
                        state = spare == 0 ? "" : "Pending";
                        if (spare != 0)
                            plan.alert("Employee:" + spare, "Standby request · " + r.s("title"));
                    }
                    String last =
                            db.first("SELECT max(day) day FROM reviews WHERE request=?", r.id())
                                    .s("day");
                    db.exec(
                            "UPDATE requests SET lead=?,backup=?,standby=?,intervalDays=?,due=?"
                                    + " WHERE id=?",
                            primary,
                            spare == 0 ? null : spare,
                            state,
                            interval,
                            add(last.compareTo(r.s("start")) > 0 ? last : r.s("start"), interval),
                            r.id());
                });
    }

    void review(Row r) {
        ui.show("Workload review");
        ui.card(r.s("title"));
        StringBuilder snapshot = new StringBuilder();
        for (Row d : team(r.id())) {
            Row e = plan.employee(d.n("staff"));
            snapshot.append(e.s("name") + " · " + ui.workload(e) + "\n");
        }
        ui.label(snapshot.toString());
        EditText note = ui.field("Findings and follow-up action", "");
        ui.save(
                "Save review",
                () -> {
                    db.exec(
                            "INSERT INTO reviews(request,day,workload,notes) VALUES(?,?,?,?)",
                            r.id(),
                            today(),
                            snapshot.toString(),
                            need(note));
                    db.exec(
                            "UPDATE requests SET due=? WHERE id=?",
                            add(
                                    today().compareTo(r.s("start")) < 0 ? r.s("start") : today(),
                                    r.n("intervalDays")),
                            r.id());
                });
    }

    void handover(Row d, Row r) {
        ui.show("Manage handover");
        ui.card(ui.name(d.n("staff")));
        String[] titles = {
            "Initial duties explained and accepted",
            "Knowledge handed back",
            "Original responsibilities restored"
        };
        CheckBox[] checks = new CheckBox[3];
        for (int i = 0; i < 3; i++) checks[i] = ui.tick(titles[i], (d.n("checks") & (1 << i)) != 0);
        EditText end = ui.date("End or extension date", r.s("finish")),
                notes = ui.field("Handover notes", d.s("notes"));
        CheckBox close = ui.tick("Close this assignment", false);
        ui.save(
                "Save handover",
                () -> {
                    int bits = 0;
                    for (int i = 0; i < 3; i++) if (checks[i].isChecked()) bits |= 1 << i;
                    boolean done = close.isChecked();
                    check(!done || bits == 7, "Complete all three checks first.");
                    if (!r.is("finish", need(end))) {
                        String a = r.s("start"), b = need(end);
                        Row e = plan.employee(d.n("staff"));
                        check(
                                db.value(
                                                "count(*) v FROM duties WHERE request=? AND state"
                                                        + " IN('Active','Closed')",
                                                r.id())
                                        == 1,
                                "Shared plans keep their agreed dates.");
                        check(
                                b.compareTo(a) >= 0
                                        && b.compareTo(add(a, 3652)) <= 0
                                        && !plan.away(e, a, b)
                                        && plan.load(e, a, b, d.id()) + d.n("hours")
                                                <= limit(e.n("capacity")),
                                "Invalid dates or capacity conflict.");
                        check(
                                db.first("SELECT id FROM extra WHERE duty=? AND day>?", d.id(), b)
                                        .isEmpty(),
                                "Existing hours fall outside this range.");
                        check(
                                !plan.overlapPay(e.id(), a, b),
                                "Published payroll locks this date range.");
                        db.exec("UPDATE requests SET finish=? WHERE id=?", b, r.id());
                    }
                    db.exec(
                            "UPDATE duties SET checks=?,notes=?,state=? WHERE id=?",
                            bits,
                            str(notes),
                            done ? "Closed" : "Active",
                            d.id());
                    if (done) {
                        db.exec(
                                "UPDATE staff SET prior=prior+(SELECT coalesce(sum(hours),0) FROM"
                                        + " extra WHERE duty=? AND state='Approved') WHERE id=?",
                                d.id(),
                                d.n("staff"));
                        List<Row> remaining = team(r.id());
                        if (remaining.isEmpty()) {
                            db.exec("UPDATE requests SET status='Closed' WHERE id=?", r.id());
                            plan.alert("HR", "Handover complete · " + r.s("title"));
                        } else if (d.n("staff") == r.n("lead"))
                            db.exec(
                                    "UPDATE requests SET lead=?,backup=NULL,standby='' WHERE id=?",
                                    remaining.get(0).n("staff"),
                                    r.id());
                        plan.alert(
                                "Employee:" + d.n("staff"), "Handover completed · " + r.s("title"));
                    }
                });
    }

    void hours() {
        ui.show(ui.is("Employee") ? "My additional hours" : "Overtime approvals");
        if (ui.is("Employee")) {
            ui.card(ui.workload(plan.employee(ui.self)));
            ui.button("Choose duty to record hours", () -> ui.navigate(this::list));
        }
        ui.search("Pending", "Approved", "Rejected");
        for (Row l :
                db.query(
                        "SELECT x.*,d.staff,d.state AS dutyState,r.title FROM extra x JOIN duties d"
                            + " ON d.id=x.duty JOIN requests r ON r.id=d.request WHERE (?='Manager'"
                            + " AND r.dept=?) OR d.staff=? ORDER BY x.id DESC",
                        ui.role,
                        ui.dept,
                        ui.self)) {
            ui.card(ui.name(l.n("staff")) + " · " + l.s("state")).setTag(l.s("state"));
            ui.label(
                    l.s("title")
                            + "\n"
                            + l.s("day")
                            + " · "
                            + fmt(l.number("hours"))
                            + " h\n"
                            + l.s("work")
                            + "\n"
                            + l.s("note")
                            + " "
                            + l.s("action"));
            if (l.n("flag") == 1)
                ui.label("Review required · Weekly capacity or assigned hours exceeded");
            if (ui.is("Manager") && l.is("state", "Pending"))
                ui.secondary("Review hours", () -> ui.navigate(() -> verify(l)));
        }
    }

    void record(Row d, Row r) {
        ui.show("Additional hours");
        ui.card(r.s("title"));
        ui.label(ui.workload(plan.employee(ui.self)) + " · Assigned " + d.s("hours") + " h/week");
        EditText date = ui.date("Work date", today()),
                hours = ui.number("Hours (half-hour steps)", 2),
                work = ui.field("Work performed", "");
        ui.save(
                "Submit hours",
                () -> {
                    String day = need(date);
                    double h = decimal(hours);
                    check(
                            day.compareTo(today()) <= 0
                                    && day.compareTo(r.s("start")) >= 0
                                    && day.compareTo(r.s("finish")) <= 0,
                            "Select a past or current date within the assignment.");
                    check(
                            !plan.overlapPay(ui.self, day, day),
                            "Payroll closed. Raise a salary concern.");
                    check(
                            h >= .5
                                    && h * 2 == (int) (h * 2)
                                    && h
                                                    + db.value(
                                                            "coalesce(sum(x.hours),0) v FROM extra"
                                                                + " x JOIN duties d ON x.duty=d.id"
                                                                + " WHERE d.staff=? AND x.day=? AND"
                                                                + " x.state!='Rejected'",
                                                            ui.self,
                                                            day)
                                            <= 24,
                            "Check hours and the 24-hour daily limit.");
                    check(
                            db.first(
                                            "SELECT id FROM extra WHERE duty=? AND day=? AND"
                                                    + " state!='Rejected'",
                                            d.id(),
                                            day)
                                    .isEmpty(),
                            "Hours already recorded for this day.");
                    db.exec(
                            "INSERT INTO extra(duty,day,hours,work) VALUES(?,?,?,?)",
                            d.id(),
                            day,
                            h,
                            need(work));
                    int id = db.inserted();
                    Row e = plan.employee(ui.self);
                    String first = monday(day);
                    if (plan.load(e, day, day, 0) > e.n("capacity")
                            || db.value(
                                            "sum(hours) v FROM extra WHERE duty=? AND day BETWEEN ?"
                                                    + " AND ? AND state!='Rejected'",
                                            d.id(),
                                            first,
                                            add(first, 6))
                                    > d.n("hours")) {
                        db.exec("UPDATE extra SET flag=1 WHERE id=?", id);
                        db.exec(
                                "INSERT INTO concerns(staff,category,title,details,day)"
                                        + " VALUES(?,'Workload','Weekly workload review',?,?)",
                                ui.self,
                                "Check the week of " + first + " for " + r.s("title"),
                                today());
                        plan.alert("HR", "Workload review · " + e.s("name"));
                    }
                    plan.manager(r, "Review additional hours");
                });
    }

    void verify(Row l) {
        ui.show("Review hours");
        ui.card(l.s("work"));
        ui.label(
                ui.name(l.n("staff")) + " · " + l.s("day") + " · " + fmt(l.number("hours")) + " h");
        Spinner decision = ui.pick("Decision", "Approved", "Rejected");
        EditText note = ui.field("Reason", ""),
                action =
                        l.n("flag") == 1
                                ? ui.field("Workload action required to approve", "")
                                : null;
        ui.save(
                "Save decision",
                () -> {
                    boolean ok = sel(decision).equals("Approved");
                    check(
                            !plan.overlapPay(l.n("staff"), l.s("day"), l.s("day")),
                            "Payroll closed.");
                    db.exec(
                            "UPDATE extra SET state=?,note=?,action=? WHERE id=?",
                            sel(decision),
                            need(note),
                            action == null ? "" : ok ? need(action) : str(action),
                            l.id());
                    if (ok && l.is("dutyState", "Closed"))
                        db.exec(
                                "UPDATE staff SET prior=prior+? WHERE id=?",
                                l.number("hours"),
                                l.n("staff"));
                    plan.alert("Employee:" + l.n("staff"), "Additional hours · " + sel(decision));
                    if (ok) plan.alert("Finance", "Approved hours for " + ui.name(l.n("staff")));
                });
    }
}
