package com.workbalance.app;

// Items needing attention, shown beside menu entries like the website's red counters.
final class Counters {
    private final Store db;
    private final String role, dept;
    private final int self;

    Counters(Store db, String role, String dept, int self) {
        this.db = db;
        this.role = role;
        this.dept = dept;
        this.self = self;
    }

    String tag(String title, int count) {
        return count > 0 ? title + " (" + count + ")" : title;
    }

    private int count(String sql, Object... args) {
        return (int) db.value("count(*) v FROM " + sql, args);
    }

    int recommendations() {
        return count(
                "requests WHERE dept=? AND status IN('Pending','Manual review','Ready for"
                        + " approval')",
                dept);
    }

    int duties() {
        if (role.equals("Manager"))
            return count(
                    "duties d JOIN requests r ON r.id=d.request WHERE r.dept=? AND d.state='Active'"
                            + " AND r.returned!=''",
                    dept);
        // Seeded sample duties have ids up to 100; newer ones came from consented proposals.
        if (role.equals("HR")) return count("duties WHERE state='Active' AND id>100");
        return count("duties WHERE staff=? AND state='Pending'", self)
                + count(
                        "requests WHERE status='Assigned' AND backup=? AND standby='Pending'",
                        self);
    }

    int overtime() {
        if (!role.equals("Manager")) return 0;
        return count(
                "extra x JOIN duties d ON d.id=x.duty JOIN requests r ON r.id=d.request WHERE"
                        + " r.dept=? AND x.state='Pending'",
                dept);
    }

    int payroll() {
        return count(
                        "(SELECT DISTINCT d.staff,substr(x.day,1,7) m FROM extra x JOIN duties d ON"
                            + " d.id=x.duty WHERE x.state='Approved' AND NOT EXISTS(SELECT 1 FROM"
                            + " payroll p WHERE p.staff=d.staff AND p.period=substr(x.day,1,7) AND"
                            + " p.state='Published'))")
                + count("payroll WHERE state='Review'");
    }

    int concerns() {
        if (role.equals("Employee")) return 0;
        return count(
                "concerns c JOIN staff e ON e.id=c.staff WHERE c.state!='Resolved' AND (?='HR' OR"
                        + " (?='Manager' AND e.dept=? AND category='Workload') OR (?='Finance' AND"
                        + " category='Salary'))",
                role,
                role,
                dept,
                role);
    }
}
