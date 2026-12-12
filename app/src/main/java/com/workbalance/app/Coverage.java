package com.workbalance.app;

import static com.workbalance.app.Accounts.*;
import static com.workbalance.app.Dates.*;
import static com.workbalance.app.Planner.*;
import static com.workbalance.app.Screen.*;

import android.view.View;
import android.widget.*;

import java.util.*;

final class Coverage {
    final MainActivity ui;
    final Planner plan;
    final Store db;

    Coverage(MainActivity ui) {
        this.ui = ui;
        plan = ui.plan;
        db = ui.db;
    }

    void directory() {
        ui.show("Employee directory");
        List<Row> people =
                db.query(
                        "SELECT s.*,a.email FROM staff s LEFT JOIN accounts a ON s.id=a.staff ORDER"
                                + " BY s.id");
        for (Row e : people) {
            StringBuilder detail =
                    new StringBuilder(e.s("dept"))
                            .append("\n")
                            .append(e.s("skills"))
                            .append("\n")
                            .append(ui.workload(e))
                            .append("\n")
                            .append(plan.away(e, today(), today()) ? "Unavailable" : "Available");
            for (Row log :
                    db.query(
                            "SELECT * FROM status_log WHERE staff=? ORDER BY id DESC LIMIT 3",
                            e.id())) {
                detail.append("\n")
                        .append(log.s("day"))
                        .append(" · ")
                        .append(log.s("label"))
                        .append(" · ")
                        .append(log.s("note"))
                        .append(" · ")
                        .append(log.s("author"));
            }
            e.put("detail", detail.toString());
        }
        ui.findViewById(R.id.scroll).setVisibility(View.GONE);
        androidx.recyclerview.widget.RecyclerView list = ui.findViewById(R.id.directory);
        list.setVisibility(View.VISIBLE);
        list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(ui));
        EmployeeAdapter adapter = new EmployeeAdapter(this, people);
        list.setAdapter(adapter);
        View header = ui.findViewById(R.id.directory_header);
        header.setVisibility(View.VISIBLE);
        header.findViewById(R.id.add_employee)
                .setOnClickListener(v -> ui.navigate(() -> profile(new Row())));
        EditText search = header.findViewById(R.id.search_employee);
        search.setText("");
    }

    void status(Row e) {
        ui.show("Change employee status");
        ui.card(e.s("name"));
        boolean away = plan.away(e, today(), today());
        ui.label("Current status: " + (away ? "Unavailable" : "Available"));
        for (Row r : plan.openCover(e.id()))
            ui.label("Open coverage: CR-" + r.id() + " · " + r.s("status"));
        Spinner to =
                ui.pick("New status", "Available (returned)", "Unavailable (leave or absence)");
        to.setSelection(away ? 0 : 1);
        EditText back = ui.date("Return date (if returned)", today()),
                from = ui.date("Unavailable from", today()),
                until = ui.date("Unavailable through", add(today(), 7)),
                note = ui.field("Reason or note", "");
        ui.save(
                "Save status",
                () -> {
                    if (to.getSelectedItemPosition() == 0)
                        plan.returned(e.id(), need(back), str(note));
                    else plan.unavailable(e.id(), need(from), need(until), str(note));
                });
    }

    void profile(Row e) {
        boolean fresh = e.isEmpty();
        ui.show(fresh ? "Add employee" : "Edit employee");
        ui.card("Directory details");
        EditText name = ui.field("Full name", e.s("name")),
                title = ui.field("Job title", e.s("title"));
        Spinner department = ui.pick("Department", DEPTS);
        department.setSelection(Math.max(0, Arrays.asList(DEPTS).indexOf(e.s("dept"))));
        EditText skills = ui.field("Skills, comma-separated", e.s("skills")),
                cap = ui.number("Weekly capacity", fresh ? 40 : e.n("capacity")),
                hours = ui.number("Regular hours", e.n("regular")),
                prior = ui.number("Previous extra hours", e.number("prior"));
        CheckBox away = ui.tick("Unavailable during these dates", !e.s("away").isEmpty());
        EditText from = ui.date("From", e.s("away")), to = ui.date("Through", e.s("untilDay"));
        ui.card("Employee sign-in");
        EditText email = ui.field("Email for invitations", e.s("email"));
        email.setSingleLine();
        EditText pass =
                ui.password(
                        fresh ? "Password (7+ characters)" : "New password (blank keeps existing)");
        ui.save(
                "Save employee",
                () -> {
                    int capacity = num(cap), base = num(hours);
                    check(
                            capacity >= 1 && capacity <= 80 && base <= limit(capacity),
                            "Check capacity and regular hours.");
                    String start = away.isChecked() ? need(from) : "",
                            end = away.isChecked() ? need(to) : "";
                    check(start.compareTo(end) <= 0, "Invalid absence dates.");
                    String address = str(email).toLowerCase(Locale.ROOT);
                    check(
                            address.isEmpty()
                                    || android.util.Patterns.EMAIL_ADDRESS
                                            .matcher(address)
                                            .matches(),
                            "Check the email address.");
                    if (!fresh) {
                        if (!sel(department).equals(e.s("dept")) || address.isEmpty())
                            check(
                                    db.first(
                                                    "SELECT r.id FROM requests r LEFT JOIN duties d"
                                                        + " ON r.id=d.request WHERE"
                                                        + " r.status!='Closed' AND (r.absent=? OR"
                                                        + " d.staff=? OR r.backup=?)",
                                                    e.id(),
                                                    e.id(),
                                                    e.id())
                                            .isEmpty(),
                                    "Keep department and login while coverage is open.");
                        for (Row d :
                                db.query(
                                        "SELECT r.* FROM duties d JOIN requests r ON r.id=d.request"
                                                + " WHERE staff=? AND state='Active'",
                                        e.id()))
                            check(
                                    (start.isEmpty()
                                                    || start.compareTo(d.s("finish")) > 0
                                                    || end.compareTo(d.s("start")) < 0)
                                            && plan.load(e, d.s("start"), d.s("finish"), 0)
                                                            - e.n("regular")
                                                            + base
                                                    <= limit(capacity),
                                    "Active duty conflicts with this change.");
                    }
                    check(!skills(need(skills)).isEmpty(), "Enter skills.");
                    db.exec(
                            fresh
                                    ? "INSERT INTO"
                                          + " staff(name,title,dept,skills,regular,capacity,prior,away,untilDay,salary)"
                                          + " VALUES(?,?,?,?,?,?,?,?,?,?)"
                                    : "UPDATE staff SET"
                                          + " name=?,title=?,dept=?,skills=?,regular=?,capacity=?,prior=?,away=?,untilDay=?"
                                          + " WHERE id=?",
                            need(name),
                            need(title),
                            sel(department),
                            need(skills),
                            base,
                            capacity,
                            decimal(prior),
                            start,
                            end,
                            fresh ? 0 : e.id());
                    int id = fresh ? db.inserted() : e.id();
                    if (address.isEmpty()) db.exec("DELETE FROM accounts WHERE staff=?", id);
                    else if (str(pass).isEmpty() && !e.s("email").isEmpty())
                        db.exec(
                                "UPDATE accounts SET email=?,dept=? WHERE staff=?",
                                address,
                                sel(department),
                                id);
                    else {
                        check(str(pass).length() >= 7, "Password must be at least 7 characters.");
                        String salt = salt();
                        db.exec("DELETE FROM accounts WHERE staff=?", id);
                        db.exec(
                                "INSERT INTO accounts(email,role,dept,staff,salt,digest)"
                                        + " VALUES(?,'Employee',?,?,?,?)",
                                address,
                                sel(department),
                                id,
                                salt,
                                hash(str(pass), salt));
                    }
                });
    }

    void analytics() {
        ui.show("Workforce analytics");
        for (String dept : DEPTS) {
            List<Row> people = db.query("SELECT * FROM staff WHERE dept=?", dept);
            int cap = 0, away = 0, over = 0;
            double load = 0;
            for (Row e : people) {
                double h = plan.week(e);
                load += h;
                cap += e.n("capacity");
                if (h > e.n("capacity")) over++;
                if (plan.away(e, today(), today())) away++;
            }
            ui.card(dept);
            ui.label(
                    people.size()
                            + " employees · "
                            + away
                            + " absent · "
                            + over
                            + " over capacity\n"
                            + fmt(load)
                            + " of "
                            + cap
                            + " planned hours");
            ProgressBar bar = new ProgressBar(ui, null, android.R.attr.progressBarStyleHorizontal);
            bar.setProgress(cap == 0 ? 0 : (int) (100 * load / cap));
            ui.box.addView(bar);
            for (Row e : people)
                ui.label(
                        e.s("name")
                                + " · "
                                + ui.workload(e)
                                + " · "
                                + fmt(e.number("prior"))
                                + " previous extra hours");
        }
    }

    void requests() {
        ui.show(ui.is("HR") ? "Coverage requests" : "Recommendations");
        if (ui.is("HR")) {
            ui.card("Leave coverage");
            ui.button("New request", () -> ui.navigate(this::create));
        }
        ui.search(
                "Pending",
                "Manual review",
                "Awaiting consent",
                "Ready for approval",
                "Assigned",
                "Closed");
        for (Row r :
                db.query(
                        "SELECT * FROM requests WHERE ?='HR' OR dept=? ORDER BY id DESC",
                        ui.role,
                        ui.dept)) {
            ui.card("CR-" + r.id() + " · " + r.s("title")).setTag(r.s("status"));
            ui.label(
                    ui.name(r.n("absent"))
                            + " · "
                            + r.s("status")
                            + "\n"
                            + r.s("start")
                            + " to "
                            + r.s("finish")
                            + " · "
                            + r.s("hours")
                            + " h/week\n"
                            + r.s("details")
                            + (ui.is("HR") ? "\n" + r.s("reason") : "")
                            + "\nMandatory: "
                            + (r.s("mandatory").isEmpty() ? "None" : r.s("mandatory")));
            for (Row t : plan.tasks(r.id()))
                ui.label(t.s("title") + " · " + t.s("hours") + " h · " + t.s("skills"));
            if (!r.s("notes").isEmpty()) ui.label(r.s("notes"));
            if (!r.s("returned").isEmpty())
                ui.label("Absent employee returned on " + r.s("returned"));
            for (Row d :
                    db.query("SELECT * FROM duties WHERE request=? AND state!='Withdrawn'", r.id()))
                ui.label(
                        ui.name(d.n("staff"))
                                + " · "
                                + d.s("hours")
                                + " h · "
                                + d.s("state")
                                + (d.is("state", "Declined") ? " · " + d.s("notes") : ""));
            if (!ui.is("Manager")) continue;
            if (r.is("status", "Pending") || r.is("status", "Manual review"))
                ui.button("Compare candidates", () -> ui.navigate(() -> compare(r)));
            if (r.is("status", "Ready for approval"))
                ui.save("Approve assignment", () -> plan.activate(r));
            if (r.is("status", "Ready for approval") || r.is("status", "Awaiting consent"))
                ui.secondary(
                        "Withdraw proposal",
                        () -> ui.commit(() -> plan.withdraw(r.id()), "Withdrawn"));
        }
    }

    void create() {
        ui.show("New coverage request");
        ui.card("Absence details");
        List<Row> people = db.query("SELECT * FROM staff ORDER BY id");
        View form = ui.add(R.layout.coverage);
        Spinner absent = form.findViewById(R.id.absent);
        EditText title = form.findViewById(R.id.job),
                skills = form.findViewById(R.id.requiredSkills),
                mandatory = form.findViewById(R.id.mandatory);
        ui.options(absent, Arrays.asList(ui.names(people)));
        title.setText(people.get(0).s("title"));
        skills.setText(people.get(0).s("skills"));
        ui.watch(
                absent,
                i -> {
                    Row e = people.get(i);
                    if (absent.getTag() != null && absent.getTag().equals(i)) return;
                    absent.setTag(i);
                    title.setText(e.s("title"));
                    skills.setText(e.s("skills"));
                    mandatory.setText("");
                });
        Spinner reason =
                ui.pick(
                        "Category",
                        "Extended leave",
                        "Emergency absence",
                        "Study leave",
                        "Vacancy",
                        "Transfer");
        EditText hours = ui.number("Additional hours per week", 16),
                start = ui.date("Start date", today()),
                end = ui.date("End date", add(today(), 7)),
                details = ui.field("Responsibilities and handover", "");
        ui.card("Individual tasks");
        ui.label(
                "Optional. Task skills apply to each share. The mandatory qualification applies to"
                        + " everyone.");
        List<EditText[]> tasks = new ArrayList<>();
        LinearLayout container = ui.box;
        ui.secondary(
                "Add task",
                () -> {
                    LinearLayout old = ui.box;
                    ui.box = container;
                    LinearLayout group = new LinearLayout(ui);
                    group.setOrientation(LinearLayout.VERTICAL);
                    container.addView(group);
                    ui.box = group;
                    EditText[] task = {
                        ui.field("Task", ""),
                        ui.number("Weekly hours", ""),
                        ui.field("Task skills", "")
                    };
                    tasks.add(task);
                    ui.secondary(
                            "Remove task",
                            () -> {
                                container.removeView(group);
                                tasks.remove(task);
                            });
                    ui.box = old;
                });
        ui.save(
                "Create request",
                () -> {
                    Row person = people.get(absent.getSelectedItemPosition());
                    String a = need(start), b = need(end);
                    check(
                            a.compareTo(b) <= 0 && b.compareTo(add(a, 3652)) <= 0,
                            "Check the date range (up to ten years).");
                    check(
                            num(hours) > 0 && num(hours) <= 80 && !skills(need(skills)).isEmpty(),
                            "Enter 1–80 hours and required skills.");
                    check(
                            db.first(
                                            "SELECT id FROM requests WHERE absent=? AND"
                                                    + " lower(title)=lower(?) AND start<=? AND"
                                                    + " finish>=? AND status!='Closed'",
                                            person.id(),
                                            need(title),
                                            b,
                                            a)
                                    .isEmpty(),
                            "This duty already has overlapping coverage.");
                    check(
                            db.first(
                                            "SELECT d.id FROM duties d JOIN requests r ON"
                                                    + " r.id=d.request WHERE d.staff=? AND"
                                                    + " d.state='Active' AND r.start<=? AND"
                                                    + " r.finish>=?",
                                            person.id(),
                                            b,
                                            a)
                                    .isEmpty(),
                            "Close this employee’s active duties first.");
                    db.exec(
                            "INSERT INTO"
                                + " requests(absent,dept,title,reason,start,finish,hours,skills,mandatory,details)"
                                + " VALUES(?,?,?,?,?,?,?,?,?,?)",
                            person.id(),
                            person.s("dept"),
                            need(title),
                            sel(reason),
                            a,
                            b,
                            num(hours),
                            need(skills),
                            str(mandatory),
                            need(details));
                    int id = db.inserted();
                    int sum = 0;
                    List<EditText[]> entries = new ArrayList<>(tasks);
                    if (entries.isEmpty()) entries.add(new EditText[] {title, hours, skills});
                    for (EditText[] task : entries) {
                        check(
                                num(task[1]) > 0 && !skills(need(task[2])).isEmpty(),
                                "Check task hours and skills.");
                        sum += num(task[1]);
                        db.exec(
                                "INSERT INTO tasks(request,title,hours,skills) VALUES(?,?,?,?)",
                                id,
                                need(task[0]),
                                num(task[1]),
                                need(task[2]));
                    }
                    check(sum == num(hours), "Task hours must match the weekly total.");
                    plan.alert(
                            "Manager:" + person.s("dept"),
                            "New request CR-" + id + " · " + need(title));
                });
    }

    void compare(Row r) {
        ui.show("Replacement comparison");
        List<Row> tasks = plan.tasks(r.id());
        List<Candidate> eligible = new ArrayList<>();
        ui.card(r.s("title"));
        ui.label(
                r.s("hours")
                        + " h/week"
                        + (r.s("mandatory").isEmpty() ? "" : " · Mandatory: " + r.s("mandatory")));
        Set<String> requiredSkills = new LinkedHashSet<>();
        for (Row task : tasks) {
            requiredSkills.addAll(skills(task.s("skills")));
            ui.label(task.s("title") + " · " + task.s("skills"));
        }
        ui.label("Minimum skill match per task: 75%");
        List<Candidate> ranked = plan.candidates(r, tasks, r.n("hours"));
        if (tasks.size() == 1) {
            ui.button(
                    "Choose your own coverage team",
                    () -> ui.navigate(() -> customTeam(r, tasks.get(0), ranked)));
        }
        for (Candidate c : ranked) {
            ui.card(c.e.s("name") + " · " + fmt(c.score) + "%");
            Set<String> missing = new LinkedHashSet<>(requiredSkills);
            missing.removeAll(skills(c.e.s("skills")));
            ui.label(c.e.s("skills"));
            if (!missing.isEmpty()) {
                ui.label("Missing skills: " + android.text.TextUtils.join(", ", missing));
            }
            ui.label(
                    "Full duty: "
                            + fmt(c.current)
                            + " + "
                            + c.requested
                            + " = "
                            + fmt(c.current + c.requested)
                            + " h\nWeekly limit: "
                            + limit(c.e.n("capacity"))
                            + " h · Available: "
                            + c.free
                            + " h\n"
                            + fmt(c.e.number("prior"))
                            + " previous extra hours\n"
                            + (c.eligible()
                                    ? ((eligible.isEmpty() ? "Best match" : "Eligible")
                                            + (c.current + r.n("hours") > 40
                                                    ? " · Extra hours"
                                                    : ""))
                                    : c.partial() ? "Eligible for team coverage" : c.reason));
            if (c.eligible()) {
                eligible.add(c);
                Share share = new Share(c.e.id());
                for (Row t : tasks) share.add(t.id(), t.n("hours"));
                ui.button(
                        "Propose " + c.e.s("name"),
                        () -> ui.navigate(() -> offer(r, Collections.singletonList(share))));
            }
        }
        {
            List<Share> team = plan.split(r, tasks);
            int total = 0;
            ui.card("Automatic duty splitting");
            for (Share s : team) {
                total += s.hours;
                ui.label(ui.name(s.staff) + " · " + s.hours + " h");
            }
            ui.label(total + " / " + r.s("hours") + " hours covered");
            if (total == r.n("hours"))
                ui.button("Review split", () -> ui.navigate(() -> offer(r, team)));
            else
                ui.label(
                        "Insufficient qualified capacity. Adjust availability or record an"
                                + " alternative.");
        }
        ui.card("Manual review");
        EditText notes = ui.field("Alternative arrangement", r.s("notes"));
        ui.save(
                "Mark for manual review",
                () -> {
                    db.exec(
                            "UPDATE requests SET status='Manual review',notes=? WHERE id=?",
                            need(notes),
                            r.id());
                    plan.alert("HR", "Manual review · " + r.s("title"));
                });
    }

    private void customTeam(Row r, Row task, List<Candidate> ranked) {
        ui.show("Choose your own coverage team");
        ui.card(r.s("title"));
        ui.label("Allocate " + r.n("hours") + " hours. Leave unused employees at zero.");
        Map<Candidate, EditText> allocations = new LinkedHashMap<>();
        for (Candidate c : ranked) {
            if (!c.eligible() && !c.partial()) continue;
            allocations.put(c, ui.number(c.e.s("name") + " · available " + c.free + " h", 0));
        }
        ui.button(
                "Review custom team",
                () -> {
                    List<Share> team = new ArrayList<>();
                    int total = 0;
                    for (Map.Entry<Candidate, EditText> entry : allocations.entrySet()) {
                        Candidate c = entry.getKey();
                        int h = num(entry.getValue());
                        check(h <= c.free, "Check available hours for " + c.e.s("name"));
                        if (h == 0) continue;
                        Share share = new Share(c.e.id());
                        share.add(task.id(), h);
                        team.add(share);
                        total += h;
                    }
                    check(total == r.n("hours"), "Team hours must equal " + r.n("hours"));
                    ui.navigate(() -> offer(r, team));
                });
    }

    void offer(Row r, List<Share> team) {
        ui.show("Request consent");
        List<EditText> pay = new ArrayList<>();
        String[] names = new String[team.size()];
        int i = 0;
        for (Share s : team) {
            names[i++] = ui.name(s.staff);
            ui.card(ui.name(s.staff) + " · " + s.hours + " h/week");
            for (Map.Entry<Integer, Integer> part : s.parts.entrySet())
                ui.label(
                        db.first("SELECT title FROM tasks WHERE id=?", part.getKey()).s("title")
                                + " · "
                                + part.getValue()
                                + " h");
            ui.label("Estimated PKR " + RATE + "/h · PKR " + fmt(RATE * s.hours) + "/week");
            pay.add(ui.number("Monthly allowance (PKR)", 0));
        }
        ui.card("Team instructions");
        Spinner primary = ui.pick("Primary replacement", names);
        EditText brief = ui.field("Approval and handover notes", "");
        List<Candidate> ranking = plan.candidates(r, plan.tasks(r.id()), r.n("hours"));
        boolean alternative =
                team.size() == 1
                        && !ranking.isEmpty()
                        && ranking.get(0).eligible()
                        && ranking.get(0).e.id() != team.get(0).staff;
        EditText override =
                alternative ? ui.field("Reason for selecting another candidate", "") : null;
        ui.save(
                team.size() > 1 ? "Request team consent" : "Request employee consent",
                () -> {
                    List<Integer> amounts = new ArrayList<>();
                    for (EditText x : pay) amounts.add(num(x));
                    if (override != null) {
                        String audit =
                                "Selection reason · "
                                        + ranking.get(0).e.s("name")
                                        + " to "
                                        + names[0]
                                        + " · "
                                        + need(override);
                        db.exec(
                                "UPDATE requests SET notes=? WHERE id=?",
                                r.s("notes") + "\n" + audit,
                                r.id());
                    }
                    plan.offer(
                            r,
                            team,
                            amounts,
                            team.get(primary.getSelectedItemPosition()).staff,
                            need(brief));
                });
    }
}
