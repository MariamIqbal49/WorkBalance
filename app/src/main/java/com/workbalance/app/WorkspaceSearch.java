package com.workbalance.app;

import android.widget.EditText;

import java.util.Locale;

// Select only fields and records visible to the signed-in role.
final class WorkspaceSearch {
    private final MainActivity ui;
    private final Store db;
    private String key;
    private int matches;

    WorkspaceSearch(MainActivity ui) {
        this.ui = ui;
        db = ui.db;
    }

    void show() {
        ui.show("Search workspace");
        ui.card("Search records");
        EditText input = ui.field("Name, request ID, status or details", "");
        ui.button(
                "Search",
                () -> {
                    String term = Screen.need(input);
                    ui.navigate(() -> results(term));
                });
    }

    private void result(String title, String description, Runnable open) {
        if (!(title + " " + description).toLowerCase(Locale.ROOT).contains(key)) return;
        matches++;
        ui.card(title);
        ui.label(description);
        ui.secondary("Open", () -> ui.navigate(open));
    }

    private void results(String term) {
        ui.show("Results for “" + term + "”");
        key = term.toLowerCase(Locale.ROOT);
        matches = 0;
        if (ui.is("HR")) {
            for (Row e :
                    db.query(
                            "SELECT s.*,a.email FROM staff s LEFT JOIN accounts a ON a.staff=s.id"
                                    + " ORDER BY s.name"))
                result(
                        e.s("name"),
                        e.s("title") + " · " + e.s("skills"),
                        () -> ui.coverage.profile(e));
        }
        if (ui.is("HR") || ui.is("Manager")) {
            for (Row r :
                    db.query("SELECT * FROM requests WHERE ?='HR' OR dept=?", ui.role, ui.dept)) {
                result(
                        "CR-" + r.id() + " · " + r.s("title"),
                        ui.name(r.n("absent")) + " · " + r.s("status") + " · " + r.s("details"),
                        () -> filtered(ui.coverage::requests, "CR-" + r.id()));
            }
        }
        if (!ui.is("Finance")) {
            for (Row d :
                    db.query(
                            "SELECT d.*,r.title FROM duties d JOIN requests r ON r.id=d.request"
                                    + " WHERE d.state!='Withdrawn' AND (?='HR' OR (?='Manager' AND"
                                    + " r.dept=?) OR d.staff=?)",
                            ui.role,
                            ui.role,
                            ui.dept,
                            ui.self))
                result(
                        d.s("title"),
                        ui.name(d.n("staff")) + " · " + d.s("state") + " · " + d.s("hours") + " h",
                        () -> filtered(ui.duties::list, d.s("title")));
        }
        if (ui.is("Employee") || ui.is("Manager")) {
            for (Row x :
                    db.query(
                            "SELECT x.*,d.staff FROM extra x JOIN duties d ON d.id=x.duty JOIN"
                                + " requests r ON r.id=d.request WHERE (?='Manager' AND r.dept=?)"
                                + " OR d.staff=?",
                            ui.role,
                            ui.dept,
                            ui.self))
                result(
                        x.s("work"),
                        ui.name(x.n("staff")) + " · " + x.s("day") + " · " + x.s("state"),
                        () -> filtered(ui.duties::hours, x.s("work")));
        }
        if (ui.is("Employee") || ui.is("Finance")) {
            for (Row p :
                    db.query(
                            "SELECT * FROM payroll WHERE ?='Finance' OR (staff=? AND"
                                    + " state='Published')",
                            ui.role,
                            ui.self))
                result(
                        ui.name(p.n("staff")) + " · " + p.s("period"),
                        "PR-" + p.id() + " · " + p.s("state"),
                        () -> {
                            if (p.is("state", "Published")) ui.finance.showSlip(p);
                            else
                                ui.finance.calculate(ui.plan.employee(p.n("staff")), p.s("period"));
                        });
        }
        for (Row c :
                db.query(
                        "SELECT c.* FROM concerns c JOIN staff s ON s.id=c.staff WHERE ?='HR' OR"
                                + " (?='Manager' AND s.dept=? AND c.category='Workload') OR"
                                + " (?='Finance' AND c.category='Salary') OR c.staff=?",
                        ui.role,
                        ui.role,
                        ui.dept,
                        ui.role,
                        ui.self))
            result(
                    c.s("title"),
                    c.s("category") + " · " + c.s("state") + " · " + c.s("details"),
                    () -> filtered(ui.finance::concerns, c.s("title")));
        if (matches == 0) ui.label("No matching records.");
    }

    private void filtered(Runnable page, String filter) {
        page.run();
        if (ui.searchInput != null) ui.searchInput.setText(filter);
    }
}
