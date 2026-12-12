package com.workbalance.app;

import static com.workbalance.app.Dates.*;

import static org.junit.Assert.*;

import android.os.*;
import android.view.*;
import android.widget.*;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

import java.nio.file.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class NativeTest {
    MainActivity a;
    Database db;

    @Before
    public void open() throws Exception {
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        for (int i = 0; i < 300 && a.page == null; i++) {
            Thread.sleep(40);
            idle();
        }
        assertNotNull(a.text(a.content), a.page);
        db = a.db;
    }

    @After
    public void release() {
        if (db != null) db.close();
    }

    @Test
    public void recoveredEmptyWorkflowIsSeededOnce() {
        db.transaction(() -> {
            for (String table : new String[]{"shares", "extra", "duties", "tasks", "reviews", "requests", "payroll", "replies", "concerns", "alerts", "status_log"}) {
                db.exec("DELETE FROM " + table);
            }
            db.exec("DELETE FROM workspace_flags");
            Schema.recoverDemo(db);
            Schema.recoverDemo(db);
        });
        assertEquals(3, db.query("SELECT id FROM requests").size());
        assertEquals(3, db.query("SELECT id FROM payroll").size());
        assertEquals(4, db.query("SELECT id FROM alerts").size());
        assertEquals(25, db.query("SELECT id FROM staff").size());
    }

    @Test
    public void websiteParityTeam() {
        Row r = db.first("SELECT * FROM requests WHERE id=101");
        List<Planner.Candidate> cs = a.plan.candidates(r, a.plan.tasks(101), 8);
        int[][] expected = {
            {2, 28, 17}, {3, 36, 9}, {5, 28, 17}, {11, 39, 6}, {12, 43, 2}, {13, 45, 0}
        };
        for (int[] x : expected) {
            Planner.Candidate c = cs.stream().filter(v -> v.e.id() == x[0]).findFirst().get();
            assertEquals(x[1], c.current, 0);
            assertEquals(x[2], c.free);
            assertEquals(x[2] >= 8, c.eligible());
            assertEquals(x[2] > 0 && x[2] < 8, c.partial());
        }
        Planner.Share u = new Planner.Share(11), h = new Planner.Share(12);
        u.add(101, 6);
        h.add(101, 2);
        db.transaction(() -> a.plan.offer(r, Arrays.asList(u, h), Arrays.asList(0, 0), 11, "Demo"));
        for (Row d : db.query("SELECT * FROM duties WHERE request=101"))
            db.transaction(() -> a.plan.respond(d, d.n("staff"), true, ""));
        Row ready = db.first("SELECT * FROM requests WHERE id=101");
        assertEquals("Ready for approval", ready.s("status"));
        db.transaction(() -> a.plan.activate(ready));
        assertEquals(45, a.plan.week(a.plan.employee(11)), 0);
        assertEquals(45, a.plan.week(a.plan.employee(12)), 0);
    }

    @Test
    public void eligibleDemo() {
        login("HR", "hr");
        tap("Coverage requests");
        tap("New request");
        ((Spinner) a.findViewById(R.id.absent)).setSelection(3, true);
        idle();
        ((EditText) a.findViewById(R.id.requiredSkills))
                .setText("Excel, SQL, Python, Data Analysis");
        ((EditText) a.findViewById(R.id.mandatory)).setText("Excel");
        fill("Additional hours per week", "8");
        fill("Responsibilities and handover", "Weekly analysis");
        tap("Create request");
        login("Manager", "manager");
        assertTrue(a.text(a.content).contains("CR-102"));
        Row r = db.first("SELECT * FROM requests WHERE id=102");
        List<Planner.Candidate> candidates = a.plan.candidates(r, a.plan.tasks(102), 8);
        assertEquals(2, candidates.get(0).e.id());
        assertTrue(candidates.stream().anyMatch(c -> c.e.id() == 3 && c.eligible()));
        assertTrue(
                candidates.stream().anyMatch(c -> c.e.id() == 5 && c.eligible() && c.score == 75));
        assertFalse(
                a.plan.candidates(r, a.plan.tasks(102), 10).stream()
                        .filter(c -> c.e.id() == 3)
                        .findFirst()
                        .get()
                        .eligible());
        tap("Recommendations");
        tap("Compare candidates");
        tap("Propose Bilal Ahmed");
        fill("Reason for selecting another candidate", "Client handover experience");
        fill("Approval and handover notes", "Share analysis");
        tap("Request employee consent");
        login("Employee", "e03");
        tap("My duties");
        tap("Accept");
        login("Manager", "manager");
        tap("Recommendations");
        tap("Approve assignment");
        login("Finance", "finance");
        tap("Payroll review");
        assertTrue(a.text(a.content).contains("4,000/week"));
    }

    @Test
    public void declineAndReopen() {
        login("Manager", "manager");
        tap("Recommendations");
        tap("Compare candidates");
        tap("Propose Mariam Iqbal");
        fill("Approval and handover notes", "Verify weekly reports");
        tap("Request employee consent");
        login("Employee", "employee");
        tap("My duties");
        tap("Accept");
        login("Employee", "employee");
        tap("My duties");
        tap("Cancel consent");
        fill("Reason", "Exam deadline");
        tap("Confirm cancellation");
        assertEquals(
                "Exam deadline", db.first("SELECT notes FROM duties WHERE request=101").s("notes"));
        assertEquals("Pending", db.first("SELECT status FROM requests WHERE id=101").s("status"));
        assertEquals(0, a.duties.team(101).size());
        login("Manager", "manager");
        tap("Coverage calendar");
        tap("Next month");
        tap("Previous month");
        db.close();
        db.getWritableDatabase();
        assertEquals(
                1, db.query("SELECT id FROM duties WHERE request=101 AND state='Declined'").size());
        assertEquals("ok", db.first("PRAGMA integrity_check").s("integrity_check"));
        assertTrue(db.query("PRAGMA foreign_key_check").isEmpty());
    }

    void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    List<View> views(View v) {
        List<View> children = new ArrayList<>();
        children.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) children.addAll(views(g.getChildAt(i)));
        }
        return children;
    }

    <T extends View> List<T> find(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (View v : views(a.content)) if (type.isInstance(v)) out.add(type.cast(v));
        return out;
    }

    void tap(String name) {
        for (Button b : find(Button.class))
            if (b.getText().toString().replaceFirst(" \\(\\d+\\)$", "").equals(name)) {
                b.performClick();
                idle();
                return;
            }
        fail(name + " not found in " + a.text(a.content));
    }

    void fill(String name, String val) {
        for (TextView t : find(TextView.class))
            if (name.contentEquals(t.getText()) && t.getLabelFor() > 0) {
                ((EditText) a.findViewById(t.getLabelFor())).setText(val);
                return;
            }
        fail("Missing " + name);
    }

    void login(String role, String email) {
        a.login();
        a.signIn(role);
        idle();
        fill("Email address", email + "@workbalance.local");
        fill("Password", "demo123");
        tap("Sign in");
        assertEquals(role, a.role);
    }

    @Test
    public void profiles() throws Exception {
        assertEquals(25, db.query("SELECT * FROM staff").size());
        assertEquals("ok", db.first("PRAGMA integrity_check").s("integrity_check"));
        assertTrue(db.query("PRAGMA foreign_key_check").isEmpty());
        String output = System.getProperty("wb.fixture");
        if (output != null) {
            db.query("PRAGMA wal_checkpoint(FULL)");
            Files.copy(
                    a.getDatabasePath("workbalance.db").toPath(),
                    Paths.get(output),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        login("HR", "hr");
        tap("Employees");
        androidx.recyclerview.widget.RecyclerView directory = a.findViewById(R.id.directory);
        assertEquals(25, directory.getAdapter().getItemCount());
        ((EditText) a.findViewById(R.id.search_employee)).setText("Usman Tariq");
        assertEquals(1, directory.getAdapter().getItemCount());
        a.findViewById(R.id.add_employee).performClick();
        idle();
        fill("Full name", "Sameer");
        fill("Job title", "Mobile developer");
        fill("Skills, comma-separated", "Kotlin, Java");
        fill("Email for invitations", "sameer@workbalance.local");
        fill("Password (7+ characters)", "demo123");
        tap("Save employee");
        assertEquals(26, db.query("SELECT * FROM staff").size());
        tap("Coverage requests");
        tap("New request");
        idle();
        Spinner spinner = a.findViewById(R.id.absent);
        for (int i = 0; i < 26; i++) {
            spinner.setSelection(i, true);
            idle();
            Row e = a.plan.employee(i + 1);
            assertEquals(e.s("title"), ((EditText) a.findViewById(R.id.job)).getText().toString());
            assertEquals(
                    e.s("skills"),
                    ((EditText) a.findViewById(R.id.requiredSkills)).getText().toString());
            EditText mandatory = a.findViewById(R.id.mandatory);
            assertEquals("", mandatory.getText().toString());
            mandatory.setText("Java");
        }
        fill("Responsibilities and handover", "Maintain mobile app");
        tap("Create request");
        assertEquals("Java", db.first("SELECT * FROM requests WHERE id=102").s("mandatory"));
        login("Manager", "operations.manager");
        tap("Recommendations");
        assertFalse(a.text(a.content).contains("Mobile developer"));
        login("Manager", "manager");
        tap("Recommendations");
        assertTrue(a.text(a.content).contains("Mobile developer"));
        login("Employee", "sameer");
        tap("My concerns");
        tap("Raise concern");
        fill("Subject", "Check hours");
        fill("Details", "Review schedule");
        tap("Submit concern");
        login("Manager", "manager");
        tap("Workload concerns");
        tap("Review concern");
        fill("Review or resolution note", "Reviewed");
        tap("Save response");
        assertEquals(1, db.query("SELECT * FROM replies").size());
        a.inbox();
        tap("Mark all as read");
        assertTrue(
                db.query("SELECT * FROM alerts WHERE recipient=? AND seen=0", a.recipient)
                        .isEmpty());
    }

    @Test
    public void split() {
        login("HR", "hr");
        tap("Coverage requests");
        tap("New request");
        ((EditText) a.findViewById(R.id.job)).setText("Quarterly coverage");
        fill("Additional hours per week", "24");
        fill("End date", add(today(), 120));
        fill("Responsibilities and handover", "Weekly reports");
        String[][] tasks = {
            {"Data extracts", "10", "SQL"},
            {"Dashboards", "8", "Power BI, Reporting"},
            {"Quality checks", "6", "Testing"}
        };
        for (String[] task : tasks) {
            tap("Add task");
            List<EditText> list = find(EditText.class);
            for (int j = 0; j < 3; j++) list.get(list.size() - 3 + j).setText(task[j]);
        }
        tap("Create request");
        assertEquals(3, a.plan.tasks(102).size());
        login("Manager", "manager");
        tap("Recommendations");
        tap("Compare candidates");
        tap("Review split");
        fill("Approval and handover notes", "Monday brief");
        tap("Request team consent");
        for (int[] pair : new int[][] {{2, 10}, {5, 8}, {20, 6}})
            assertEquals(
                    pair[1],
                    db.first("SELECT hours FROM duties WHERE request=102 AND staff=?", pair[0])
                            .n("hours"));
        for (String user : new String[] {"employee", "e05", "e20"}) {
            login("Employee", user);
            tap("My duties");
            tap("Accept");
        }
        assertEquals(
                0, db.query("SELECT * FROM duties WHERE request=102 AND state='Active'").size());
        login("Manager", "manager");
        tap("Recommendations");
        tap("Approve assignment");
        assertEquals(3, a.duties.team(102).size());
        tap("Assignments & handover");
        tap("Continuity plan");
        Spinner standby = find(Spinner.class).get(1);
        for (int i = 0; i < standby.getCount(); i++)
            if (standby.getItemAtPosition(i).toString().contains("Hamza")) standby.setSelection(i);
        tap("Save continuity plan");
        login("Employee", "e06");
        tap("My duties");
        tap("Accept standby");
        login("Manager", "manager");
        tap("Assignments & handover");
        tap("Review workload");
        fill("Findings and follow-up action", "No issues");
        tap("Save review");
        assertEquals(1, db.query("SELECT * FROM reviews").size());
        assertEquals(
                "Accepted", db.first("SELECT standby FROM requests WHERE id=102").s("standby"));
        for (int i = 0; i < 3; i++) {
            tap("Assignments & handover");
            tap("Manage handover");
            for (CheckBox c : find(CheckBox.class)) c.setChecked(true);
            tap("Save handover");
            assertEquals(
                    i == 2 ? "Closed" : "Assigned",
                    db.first("SELECT status FROM requests WHERE id=102").s("status"));
        }
    }

    @Test
    public void pay() {
        login("Manager", "manager");
        tap("Recommendations");
        tap("Compare candidates");
        tap("Propose Mariam Iqbal");
        fill("Approval and handover notes", "SQL");
        fill("Monthly allowance (PKR)", "3000");
        tap("Request employee consent");
        login("Employee", "employee");
        tap("My duties");
        tap("Accept");
        login("Manager", "manager");
        tap("Recommendations");
        tap("Approve assignment");
        login("Employee", "employee");
        tap("My duties");
        tap("Record hours");
        fill("Hours (half-hour steps)", "10");
        fill("Work performed", "Reporting");
        tap("Submit hours");
        assertEquals(1, db.first("SELECT flag FROM extra ORDER BY id DESC LIMIT 1").n("flag"));
        login("Manager", "manager");
        tap("Overtime approvals");
        tap("Review hours");
        fill("Reason", "Checked");
        fill("Workload action required to approve", "Reduce next week");
        tap("Save decision");
        login("Finance", "finance");
        tap("Payroll review");
        a.finance.calculate(a.plan.employee(2), month(today()));
        fill("Verified tax", "1500");
        fill("Authorized deductions", "1000");
        fill("Actual payment", "65000");
        fill("Verification or correction note", "Confirmed");
        find(CheckBox.class).get(0).setChecked(true);
        tap("Save payroll");
        assertTrue(
                db.query("SELECT * FROM payroll WHERE period=? AND staff=2", month(today()))
                        .isEmpty());
        tap("Use calculated net payment");
        tap("Save payroll");
        assertEquals(
                68500,
                db.first("SELECT net FROM payroll WHERE period=? AND staff=2", month(today()))
                        .n("net"));
        login("Employee", "employee");
        tap("My payslips");
        assertTrue(a.text(a.content).contains("68,500"));
    }

    @Test
    public void customTeamFromRoleScreen() {
        a.findViewById(R.id.role_manager).performClick();
        idle();
        fill("Password", "demo123");
        tap("Sign in");
        a.findViewById(R.id.tab_first).performClick();
        idle();
        tap("Compare candidates");
        tap("Choose your own coverage team");
        fill("Usman Tariq · available 6 h", "6");
        fill("Hira Shah · available 2 h", "2");
        tap("Review custom team");
        fill("Approval and handover notes", "Prepare weekly reporting");
        tap("Request team consent");
        for (String email : new String[] {"e11", "e12"}) {
            login("Employee", email);
            tap("My duties");
            tap("Accept");
        }
        login("Manager", "manager");
        tap("Recommendations");
        tap("Approve assignment");
        assertEquals(2, a.duties.team(101).size());
        assertEquals(45, a.plan.week(a.plan.employee(11)), 0);
        assertEquals(45, a.plan.week(a.plan.employee(12)), 0);
    }

    @Test
    public void persistentStorageAndExport() throws Exception {
        db.exec("UPDATE staff SET prior=17 WHERE id=2");
        db.close();
        WorkspaceInstaller.prepare(a);
        db.getWritableDatabase();
        assertEquals(17, a.plan.employee(2).n("prior"));
        java.io.File file = new java.io.File(a.getCacheDir(), "snapshot.db");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
            db.snapshot(a.getDatabasePath(WorkspaceInstaller.FILE), out);
        }
        try (android.database.sqlite.SQLiteDatabase copy =
                android.database.sqlite.SQLiteDatabase.openDatabase(
                        file.getPath(),
                        null,
                        android.database.sqlite.SQLiteDatabase.OPEN_READONLY)) {
            assertTrue(copy.isDatabaseIntegrityOk());
            assertEquals(
                    17,
                    android.database.DatabaseUtils.longForQuery(
                            copy, "SELECT prior FROM staff WHERE id=2", null));
        }
    }

    @Test
    public void failedInstallWithEmptyHeader() {
        db.close();
        a.deleteDatabase(WorkspaceInstaller.FILE);
        try (android.database.sqlite.SQLiteDatabase blank =
                a.openOrCreateDatabase(WorkspaceInstaller.FILE, 0, null)) {
            assertEquals(0, blank.getVersion());
        }
        WorkspaceInstaller.prepare(a);
        db.getWritableDatabase();
        assertEquals(25, db.query("SELECT id FROM staff").size());
        assertEquals("Pending", db.first("SELECT status FROM requests WHERE id=101").s("status"));
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = 34, qualifiers = "w360dp-h760dp-xhdpi")
    public void dashboardsOnPhone() throws Exception {
        capture("roles");
        for (String[] pair :
                new String[][] {
                    {"Manager", "manager"},
                    {"HR", "hr"},
                    {"Finance", "finance"},
                    {"Employee", "employee"}
                }) {
            login(pair[0], pair[1]);
            capture(pair[0]);
            for (int tab : new int[] {R.id.tab_first, R.id.tab_second, R.id.tab_home}) {
                a.findViewById(tab).performClick();
                idle();
                assertEquals(pair[0], a.role);
            }
            assertNotNull(a.findViewById(R.id.primary_action));
            a.findViewById(R.id.tab_more).performClick();
            android.widget.PopupMenu menu = org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();
            assertNotNull(menu);
            for (int i = 0; i < menu.getMenu().size(); i++) {
                android.view.MenuItem item = menu.getMenu().getItem(i);
                if ("Sign out".contentEquals(item.getTitle())) {
                    menu.getMenu().performIdentifierAction(item.getItemId(), 0);
                    break;
                }
            }
            idle();
            assertEquals(View.GONE, a.findViewById(R.id.tabs).getVisibility());
        }
    }

    private void capture(String file) throws Exception {
        View view = a.findViewById(android.R.id.content);
        int width = 720, height = 1520;
        view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, height);
        android.graphics.Bitmap bitmap =
                android.graphics.Bitmap.createBitmap(
                        width, height, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        canvas.drawColor(a.getColor(R.color.wb_surface));
        view.draw(canvas);
        String dir = System.getProperty("wb.images");
        if (dir != null) {
            try (java.io.FileOutputStream out =
                    new java.io.FileOutputStream(dir + "/" + file + ".png")) {
                assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
            }
        }
        bitmap.recycle();
    }

    @Test
    public void scopedSearchAndFilter() {
        login("Manager", "manager");
        new WorkspaceSearch(a).show();
        fill("Name, request ID, status or details", "CR-101");
        tap("Search");
        tap("Open");
        assertEquals("CR-101", a.searchInput.getText().toString());
        login("Employee", "e11");
        new WorkspaceSearch(a).show();
        fill("Name, request ID, status or details", "PR-101");
        tap("Search");
        assertTrue(a.text(a.content).contains("No matching records"));
    }
}
