package com.workbalance.app;

import static com.workbalance.app.Accounts.*;
import static com.workbalance.app.Dates.*;
import static com.workbalance.app.Planner.*;

import android.content.Intent;
import android.os.*;
import android.widget.*;

import java.io.*;
import java.util.*;

public final class MainActivity extends Screen {
    Coverage coverage;
    Duties duties;
    Finance finance;
    String export;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        content = findViewById(R.id.content);
        EditText search = findViewById(R.id.search_employee);
        changed(
                search,
                () -> {
                    androidx.recyclerview.widget.RecyclerView list = findViewById(R.id.directory);
                    if (list.getAdapter() instanceof EmployeeAdapter adapter)
                        adapter.filter(str(search));
                });
        findViewById(R.id.back).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.alerts).setOnClickListener(v -> {
            if (!"Notifications".contentEquals(((TextView) findViewById(R.id.title)).getText())) {
                navigate(this::inbox);
            }
        });
        if (state != null) export = state.getString("export");
        openWorkspace();
    }

    private void openWorkspace() {
        show(getString(R.string.opening));
        label(getString(R.string.loading));
        new Thread(this::loadWorkspace, "workbalance-sqlite").start();
    }

    private void loadWorkspace() {
        Database workspace = new Database(this);
        try {
            WorkspaceInstaller.prepare(this);
            workspace.getWritableDatabase();
        } catch (RuntimeException failure) {
            android.util.Log.e("WorkBalance", "Could not open local SQLite database", failure);
            workspace.close();
            runOnUiThread(() -> showDatabaseError(failure));
            return;
        }
        runOnUiThread(
                () -> {
                    if (isDestroyed() || isFinishing()) {
                        workspace.close();
                        return;
                    }
                    db = workspace;
                    plan = new Planner(db);
                    coverage = new Coverage(this);
                    duties = new Duties(this);
                    finance = new Finance(this);

                    login();
                });
    }

    private void showDatabaseError(RuntimeException failure) {
        if (isDestroyed() || isFinishing()) return;
        show(getString(R.string.database_error));
        label(getString(R.string.recovery, failure.getClass().getSimpleName()));
        label(String.valueOf(failure.getMessage()));
        button(getString(R.string.retry), this::openWorkspace);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("export", export);
    }

    protected void onDestroy() {
        super.onDestroy();
        if (db != null && page != null) db.close();
    }

    void login() {
        account = null;
        dept = "";
        recipient = "";
        history.clear();
        page = this::login;
        self = 0;
        role = "";
        show("Choose your role");
        new RoleSelection(this).show();
    }

    void signIn(String key) {
        show(key + " sign in");
        card("Account");
        List<Row> rows =
                db.query(
                        "SELECT a.*,s.name,s.title FROM accounts a LEFT JOIN staff s ON"
                            + " s.id=a.staff WHERE role=? ORDER BY CASE WHEN a.staff=2 THEN 0 ELSE"
                            + " 1 END,a.id",
                        key);
        if (rows.isEmpty()) {
            label("No active account exists for this role. Sign in as HR to create an employee account.");
            return;
        }
        Spinner choice = null;
        if (rows.size() > 1) {
            String[] display = names(rows);
            if (key.equals("Manager"))
                for (int i = 0; i < rows.size(); i++) display[i] = rows.get(i).s("dept");
            choice = pick(key.equals("Manager") ? "Department" : "Employee", display);
        }
        EditText email = field("Email address", rows.get(0).s("email"));
        email.setSingleLine();
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        String remembered = getSharedPreferences("signin", MODE_PRIVATE)
                .getString(key, rows.get(0).s("email"));
        int selected = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).s("email").equalsIgnoreCase(remembered)) selected = i;
        }
        email.setText(rows.get(selected).s("email"));
        if (choice != null) choice.setSelection(selected);
        if (choice != null) watch(choice, i -> email.setText(rows.get(i).s("email")));
        EditText pass = password("Password");
        button(
                "Sign in",
                () -> {
                    Row a =
                            db.first(
                                    "SELECT * FROM accounts WHERE email=? AND role=?",
                                    need(email).toLowerCase(Locale.ROOT),
                                    key);
                    check(verify(a, pass.getText().toString()), "Incorrect email or password.");
                    getSharedPreferences("signin", MODE_PRIVATE).edit()
                            .putString(key, a.s("email")).apply();
                    account = a;
                    role = key;
                    dept = a.s("dept");
                    self = a.n("staff");
                    recipient = key + (self > 0 ? ":" + self : is("Manager") ? ":" + dept : "");
                    history.clear();
                    page = this::home;
                    home();
                });
    }

    void home() {
        show("Overview");
        new RoleNavigation(this).home();
        if (is("HR") || is("Manager")) {
            for (Row r :
                    db.query(
                            "SELECT * FROM requests WHERE status='Assigned' AND due<=? AND"
                                    + " due<=finish AND (?='HR' OR dept=?)",
                            today(),
                            role,
                            dept)) {
                card("Workload review due");
                label(r.s("title") + " · " + r.s("due"));
                secondary("View plan", () -> navigate(duties::list));
            }
            for (Row r :
                    db.query(
                            "SELECT * FROM requests WHERE status='Assigned' AND (?='HR' OR dept=?)"
                                    + " ORDER BY finish LIMIT 5",
                            role,
                            dept)) {
                card("Handover · " + r.s("finish"));
                label(r.s("title"));
            }
        }
    }

    void calendarPage(String monthKey) {
        show("Coverage calendar");
        card(monthKey);
        String first = monthKey + "-01", next = month(Dates.add(first, 32)) + "-01";
        secondary("Previous month", () -> calendarPage(month(Dates.add(first, -1))));
        secondary("Next month", () -> calendarPage(month(next)));
        List<Row> events =
                db.query(
                        "SELECT DISTINCT r.* FROM requests r LEFT JOIN duties d ON d.request=r.id"
                            + " WHERE r.start<? AND r.finish>=? AND (?='HR' OR (?='Manager' AND"
                            + " r.dept=?) OR (d.staff=? AND d.state IN ('Active','Closed'))) ORDER"
                            + " BY r.finish",
                        next,
                        first,
                        role,
                        role,
                        dept,
                        self);
        if (events.isEmpty()) label("No coverage for this month.");
        for (Row r : events) {
            card(r.s("title") + " · " + r.s("status"));
            label(r.s("start") + " to " + r.s("finish") + "\n" + r.s("dept"));
            if (!is("Employee")
                    && r.is("status", "Assigned")
                    && r.s("due").startsWith(monthKey)
                    && r.s("due").compareTo(r.s("finish")) <= 0) label("Review due " + r.s("due"));
        }
    }

    void inbox() {
        show("Notifications");
        List<Row> messages = db.query(
                "SELECT * FROM alerts WHERE recipient=? ORDER BY seen,id DESC", recipient);
        int unread = 0;
        for (Row message : messages) if (message.n("seen") == 0) unread++;
        card(unread == 0 ? "You're all caught up" : unread + " unread notifications");
        label("Coverage, assignments and payroll updates appear here.");
        if (unread > 0) secondary("Mark all as read", () -> {
            db.exec("UPDATE alerts SET seen=1 WHERE recipient=?", recipient);
            inbox();
        });
        if (messages.isEmpty()) {
            card("No notifications yet");
            label("New activity for your account will appear here.");
        }
        for (Row message : messages) {
            boolean fresh = message.n("seen") == 0;
            card(fresh ? "●  New update" : "Update");
            label(message.s("message"));
            TextView date = label(message.s("day"));
            date.setTextSize(12);
            if (fresh) secondary("Mark as read", () -> {
                db.exec("UPDATE alerts SET seen=1 WHERE id=? AND recipient=?", message.id(), recipient);
                inbox();
            });
        }
    }

    void saveDatabase() {
        if (!is("HR")) return;
        new android.app.AlertDialog.Builder(this)
                .setTitle("Export local database?")
                .setMessage(
                        "The SQLite file contains payroll and account data. Choose a private"
                                + " location.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                        "Choose location",
                        (dialog, which) ->
                                startActivityForResult(
                                        new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType("application/octet-stream")
                                                .putExtra(
                                                        Intent.EXTRA_TITLE,
                                                        "WorkBalance-" + today() + ".db"),
                                        23))
                .show();
    }

    void download(Row p, String text) {
        export = text;
        startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TITLE, "Payslip-" + p.id() + ".txt"),
                22);
    }

    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 23
                && result == RESULT_OK
                && data != null
                && data.getData() != null
                && is("HR")) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                if (out == null) throw new IOException("No output stream");
                db.snapshot(getDatabasePath(WorkspaceInstaller.FILE), out);
                toast("Database exported");
            } catch (Exception error) {
                toast("Export failed. Choose another location.");
            }
            return;
        }
        if (code == 22
                && result == RESULT_OK
                && data != null
                && data.getData() != null
                && export != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out == null) throw new IOException();
                out.write(export.getBytes("UTF-8"));
                toast("Payslip saved");
            } catch (Exception ex) {
                toast("Could not save payslip");
            }
        }
        export = null;
    }
}
