package com.workbalance.app;

import static com.workbalance.app.Accounts.*;
import static com.workbalance.app.Dates.*;

final class Schema {
    static void create(Store db) {
        upgrade(db);
        seed(db);
    }

    // Restore missing schema objects without replacing existing records.
    static void ensureTables(Store db) {
        db.exec(
                "CREATE TABLE IF NOT EXISTS staff(id INTEGER PRIMARY KEY,name TEXT COLLATE NOCASE,title TEXT,dept"
                    + " TEXT,skills TEXT,regular INTEGER,capacity INTEGER,prior REAL,salary"
                    + " INTEGER,away TEXT DEFAULT '',untilDay TEXT DEFAULT '', UNIQUE(name,dept))");
        db.exec(
                "CREATE TABLE IF NOT EXISTS accounts(id INTEGER PRIMARY KEY,email TEXT COLLATE NOCASE UNIQUE,role"
                    + " TEXT,dept TEXT,staff INTEGER UNIQUE REFERENCES staff(id),salt TEXT,digest"
                    + " TEXT)");
        db.exec(
                "CREATE TABLE IF NOT EXISTS requests(id INTEGER PRIMARY KEY,absent INTEGER REFERENCES"
                    + " staff(id),dept TEXT,title TEXT,reason TEXT,start TEXT,finish TEXT,hours"
                    + " INTEGER,skills TEXT,mandatory TEXT,details TEXT,status TEXT DEFAULT"
                    + " 'Pending',notes TEXT DEFAULT '',lead INTEGER REFERENCES staff(id),backup"
                    + " INTEGER REFERENCES staff(id),standby TEXT DEFAULT '',intervalDays INTEGER"
                    + " DEFAULT 14,due TEXT DEFAULT '',returned TEXT DEFAULT '')");
        db.exec(
                "CREATE TABLE IF NOT EXISTS tasks(id INTEGER PRIMARY KEY,request INTEGER REFERENCES"
                        + " requests(id),title TEXT,hours INTEGER,skills TEXT)");
        db.exec(
                "CREATE TABLE IF NOT EXISTS duties(id INTEGER PRIMARY KEY,request INTEGER REFERENCES"
                    + " requests(id),staff INTEGER REFERENCES staff(id),hours INTEGER,pay"
                    + " INTEGER,state TEXT,brief TEXT,checks INTEGER DEFAULT 0,notes TEXT DEFAULT"
                    + " '',answered TEXT DEFAULT '')");
        db.exec(
                "CREATE TABLE IF NOT EXISTS shares(duty INTEGER REFERENCES duties(id),task INTEGER REFERENCES"
                        + " tasks(id),hours INTEGER,PRIMARY KEY(duty,task))");
        db.exec(
                "CREATE TABLE IF NOT EXISTS reviews(id INTEGER PRIMARY KEY,request INTEGER REFERENCES"
                        + " requests(id),day TEXT,workload TEXT,notes TEXT)");
        db.exec(
                "CREATE TABLE IF NOT EXISTS extra(id INTEGER PRIMARY KEY,duty INTEGER REFERENCES duties(id),day"
                    + " TEXT,hours REAL,work TEXT,state TEXT DEFAULT 'Pending',flag INTEGER DEFAULT"
                    + " 0,note TEXT DEFAULT '',action TEXT DEFAULT '')");
        db.exec(
                "CREATE TABLE IF NOT EXISTS payroll(id INTEGER PRIMARY KEY,staff INTEGER REFERENCES"
                    + " staff(id),period TEXT,basic INTEGER,allowance INTEGER,hours REAL,rate"
                    + " INTEGER,tax INTEGER,deductions INTEGER,net REAL,actual REAL,state TEXT,note"
                    + " TEXT,paid TEXT,UNIQUE(staff,period))");
        db.exec(
                "CREATE TABLE IF NOT EXISTS concerns(id INTEGER PRIMARY KEY,staff INTEGER REFERENCES"
                    + " staff(id),category TEXT,title TEXT,details TEXT,day TEXT,state TEXT DEFAULT"
                    + " 'Open')");
        db.exec(
                "CREATE TABLE IF NOT EXISTS replies(id INTEGER PRIMARY KEY,concern INTEGER REFERENCES"
                        + " concerns(id),day TEXT,author TEXT,note TEXT)");
        db.exec(
                "CREATE TABLE IF NOT EXISTS alerts(id INTEGER PRIMARY KEY,recipient TEXT,message TEXT,day"
                        + " TEXT,seen INTEGER DEFAULT 0)");
        db.exec("CREATE INDEX IF NOT EXISTS workload ON duties(staff,state)");
        db.exec("CREATE INDEX IF NOT EXISTS logs ON extra(duty,day)");
        db.exec("CREATE INDEX IF NOT EXISTS inbox ON alerts(recipient,seen)");
    }

    // Version 2: HR status changes and early return of an absent employee.
    static void upgrade(Store db) {
        ensureTables(db);
        if (db.query("PRAGMA table_info(requests)").stream()
                .noneMatch(row -> row.is("name", "returned"))) {
            db.exec("ALTER TABLE requests ADD COLUMN returned TEXT DEFAULT ''");
        }
        db.exec(
                "CREATE TABLE IF NOT EXISTS status_log(id INTEGER PRIMARY KEY,staff INTEGER"
                        + " REFERENCES staff(id),day TEXT,label TEXT,note TEXT,author TEXT)");
    }

    // Recover an interrupted installation without replacing existing credentials or work records.
    static void recoverAccounts(Store db) {
        boolean empty = db.first("SELECT id FROM accounts LIMIT 1").isEmpty();
        if (empty && db.first("SELECT id FROM staff LIMIT 1").isEmpty()) {
            insertProfiles(db, 0);
        } else if (empty) {
            for (Row person : db.query("SELECT * FROM staff ORDER BY id")) {
                String prefix = person.id() == 2 ? "employee" :
                        String.format(java.util.Locale.ROOT, "e%02d", person.id());
                account(db, prefix, "Employee", person.s("dept"), person.id());
            }
        }
        ensureRoleAccount(db, "hr", "HR", "");
        ensureRoleAccount(db, "finance", "Finance", "");
        for (int i = 0; i < DEPTS.length; i++) {
            ensureRoleAccount(db, MANAGERS[i], "Manager", DEPTS[i]);
        }
    }

    private static void ensureRoleAccount(Store db, String prefix, String role, String dept) {
        if (db.first("SELECT id FROM accounts WHERE role=? AND dept=?", role, dept).isEmpty()
                && db.first("SELECT id FROM accounts WHERE email=?", prefix + DOMAIN).isEmpty()) {
            account(db, prefix, role, dept, null);
        }
    }

    static void seed(Store db) {
        insertProfiles(db, 0);
        recoverAccounts(db);
        seedWorkflow(db);
        markDemoChecked(db);
    }

    static void markDemoChecked(Store db) {
        db.exec("CREATE TABLE IF NOT EXISTS workspace_flags(name TEXT PRIMARY KEY)");
        db.exec("INSERT OR IGNORE INTO workspace_flags VALUES('demo_v14')");
    }

    static void recoverDemo(Store db) {
        db.exec("CREATE TABLE IF NOT EXISTS workspace_flags(name TEXT PRIMARY KEY)");
        if (!db.first("SELECT name FROM workspace_flags WHERE name='demo_v14'").isEmpty()) return;
        boolean empty = true;
        for (String table : new String[]{"requests", "duties", "tasks", "payroll", "extra", "concerns", "alerts", "status_log"}) {
            if (!db.first("SELECT id FROM " + table + " LIMIT 1").isEmpty()) empty = false;
        }
        if (empty) {
            restoreRoster(db);
            seedWorkflow(db);
        }
        markDemoChecked(db);
    }

    private static void restoreRoster(Store db) {
        Object[][] data = profiles();
        for (int i = 0; i < data.length; i++) {
            Object[] a = data[i];
            db.exec("INSERT OR IGNORE INTO staff(name,title,dept,skills,regular,capacity,prior,salary) VALUES(?,?,?,?,?,40,?,?)",
                    a[0], a[1], DEPTS[0], a[2], a[3], a[4], a[5]);
            int id = demoStaff(db, i + 1);
            String prefix = i == 1 ? "employee" : String.format(java.util.Locale.ROOT, "e%02d", i + 1);
            if (db.first("SELECT id FROM accounts WHERE staff=? OR email=?", id, prefix + DOMAIN).isEmpty()) {
                account(db, prefix, "Employee", DEPTS[0], id);
            }
        }
    }

    private static int demoStaff(Store db, int number) {
        return db.first("SELECT id FROM staff WHERE name=? AND dept=?", profiles()[number - 1][0], DEPTS[0]).id();
    }

    private static void seedWorkflow(Store db) {
        String now = today(),
                previous = add(month(now) + "-01", -1),
                dept = DEPTS[0],
                skills = "SQL, Python, Excel, Power BI, Data Analysis";
        db.exec(
                "INSERT INTO"
                    + " requests(id,absent,dept,title,reason,start,finish,hours,skills,mandatory,details,status,lead,due)"
                    + " VALUES(99," + demoStaff(db, 9) + ",?,'Frontend training"
                    + " coverage','Training',?,?,3,'JavaScript','JavaScript','Review JavaScript"
                    + " integration','Assigned'," + demoStaff(db, 6) + ",?),(100," + demoStaff(db, 8) + ",?,'Weekly reporting coverage','Extended"
                    + " leave',?,?,4,'SQL, Excel','SQL','Prepare weekly"
                    + " reports','Assigned'," + demoStaff(db, 2) + ",?),(101," + demoStaff(db, 1) + ",?,'Data analyst leave coverage','Extended"
                    + " leave',?,?,8,?,'SQL','Prepare SQL reports and update"
                    + " dashboards','Pending',NULL,'')",
                dept,
                previous,
                previous,
                previous,
                dept,
                now,
                add(now, 14),
                add(now, 14),
                dept,
                now,
                add(now, 28),
                skills);
        db.exec("INSERT INTO tasks SELECT id,id,title,hours,skills FROM requests");
        db.exec(
                "INSERT INTO duties(id,request,staff,hours,pay,state,brief,checks)"
                        + " VALUES(99,99," + demoStaff(db, 6) + ",3,1000,'Active','Confirm"
                        + " handover',3),(100,100," + demoStaff(db, 2) + ",4,2000,'Active','Reporting handover',1)");
        db.exec("INSERT INTO shares VALUES(99,99,3),(100,100,4)");
        db.exec(
                "INSERT INTO extra(id,duty,day,hours,work,state) VALUES(99,99,?,2,'Reviewed"
                        + " integration','Pending'),(100,100,?,2,'Validated SQL and Excel"
                        + " reports','Approved')",
                previous,
                now);
        db.exec(
                "INSERT INTO payroll"
                    + " VALUES(101," + demoStaff(db, 2) + ",?,60000,0,0,500,1200,800,58000,58000,'Published','Verified',?),(102," + demoStaff(db, 4) + ",?,70000,0,0,500,2000,500,67500,67000,'Review','Check"
                    + " difference',''),(103," + demoStaff(db, 6) + ",?,85000,1000,0,500,2500,500,83000,83000,'Draft','Pending"
                    + " verification','')",
                month(previous),
                previous,
                month(previous),
                month(previous));
        db.exec(
                "INSERT INTO concerns VALUES(101," + demoStaff(db, 2) + ",'Workload','Reporting deadlines','Review my"
                    + " weekly workload',?,'Open'),(102," + demoStaff(db, 4) + ",'Salary','Payment difference','Check PKR"
                    + " 500 shortfall',?,'In review'),(103," + demoStaff(db, 7) + ",'Workload','QA handover','Clarify"
                    + " responsibilities',?,'Resolved')",
                now,
                now,
                now);
        db.exec(
                "INSERT INTO alerts(recipient,message,day) VALUES('HR','Review open coverage"
                        + " requests',?),('Manager:Software Engineering','CR-101 needs a"
                        + " replacement',?),('Employee:" + demoStaff(db, 2) + "','Weekly reporting duty is"
                        + " active',?),('Finance','Review the salary difference for Sara Khan',?)",
                now,
                now,
                now,
                now);
    }

    private static Object[][] profiles() {
        return new Object[][] {
            {
                "Ayesha Raza",
                "Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                32,
                3,
                80000
            },
            {
                "Mariam Iqbal",
                "Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                24,
                2,
                60000
            },
            {
                "Bilal Ahmed",
                "Senior Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                36,
                8,
                95000
            },
            {"Sara Khan", "Business Analyst", "Excel, Data Analysis, Documentation", 22, 1, 70000},
            {
                "Zainab Fatima",
                "BI Developer",
                "SQL, Python, Excel, Power BI, Reporting",
                28,
                5,
                75000
            },
            {"Hamza Malik", "Backend Developer", "JavaScript, Node.js, SQL, API", 30, 4, 85000},
            {"Hassan Noor", "QA Engineer", "Testing, Automation, Documentation", 29, 6, 65000},
            {"Farah Sheikh", "Reporting Analyst", "SQL, Excel, Reporting", 28, 2, 68000},
            {"Omar Farooq", "Frontend Developer", "HTML, CSS, JavaScript, React", 31, 3, 72000},
            {
                "Noor Ali",
                "Project Coordinator",
                "Scheduling, Documentation, Reporting, Excel",
                27,
                1,
                62000
            },
            {
                "Usman Tariq",
                "Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                39,
                4,
                82000
            },
            {
                "Hira Shah",
                "Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                43,
                6,
                79000
            },
            {
                "Ali Raza",
                "Data Analyst",
                "SQL, Python, Excel, Power BI, Data Analysis",
                45,
                9,
                81000
            },
            {"Areeba Khan", "Frontend Developer", "HTML, CSS, JavaScript, React", 30, 2, 75000},
            {"Saad Ahmed", "Frontend Developer", "HTML, CSS, JavaScript, React", 36, 3, 78000},
            {"Mahnoor Ali", "Frontend Developer", "HTML, CSS, JavaScript, React", 39, 4, 74000},
            {"Ahmed Hassan", "Backend Developer", "JavaScript, Node.js, SQL, API", 29, 2, 85000},
            {"Fatima Noor", "Backend Developer", "JavaScript, Node.js, SQL, API", 36, 3, 87000},
            {"Danish Iqbal", "Backend Developer", "JavaScript, Node.js, SQL, API", 43, 5, 82000},
            {"Sana Malik", "QA Engineer", "Testing, Automation, Documentation", 30, 2, 69000},
            {"Zeeshan Ali", "Software Tester", "Testing, Automation, Documentation", 36, 3, 68000},
            {"Amna Raza", "QA Engineer", "Testing, Automation, Documentation", 39, 4, 71000},
            {
                "Ahsan Khan",
                "Project Manager",
                "Scheduling, Documentation, Reporting, Excel, Project Management",
                30,
                2,
                105000
            },
            {
                "Rabia Ahmed",
                "Project Manager",
                "Scheduling, Documentation, Reporting, Excel, Project Management",
                36,
                3,
                98000
            },
            {
                "Waleed Shah",
                "Project Manager",
                "Scheduling, Documentation, Reporting, Excel, Project Management",
                39,
                4,
                99000
            },
        };
    }

    static void upgradeRoster(Store db) {
        insertProfiles(db, 10);
    }

    private static void insertProfiles(Store db, int first) {
        Object[][] data = profiles();
        for (int i = first; i < data.length; i++) {
            Object[] a = data[i];
            String user =
                    i == 1 ? "employee" : String.format(java.util.Locale.ROOT, "e%02d", i + 1);
            if (first > 0
                    && (!db.first("SELECT id FROM staff WHERE name=? AND dept=?", a[0], DEPTS[0])
                                    .isEmpty()
                            || !db.first("SELECT id FROM accounts WHERE email=?", user + DOMAIN)
                                    .isEmpty())) continue;
            db.exec(
                    "INSERT INTO staff(name,title,dept,skills,regular,capacity,prior,salary)"
                            + " VALUES(?,?,?,?,?,40,?,?)",
                    a[0],
                    a[1],
                    DEPTS[0],
                    a[2],
                    a[3],
                    a[4],
                    a[5]);
            int id = db.first("SELECT id FROM staff WHERE name=? AND dept=?", a[0], DEPTS[0]).id();
            account(db, user, "Employee", DEPTS[0], id);
        }
    }

    static void account(Store db, String prefix, String role, String department, Integer employee) {
        String salt = salt();
        db.exec(
                "INSERT INTO accounts(email,role,dept,staff,salt,digest) VALUES(?,?,?,?,?,?)",
                prefix + DOMAIN,
                role,
                department,
                employee,
                salt,
                hash("demo123", salt));
    }
}
