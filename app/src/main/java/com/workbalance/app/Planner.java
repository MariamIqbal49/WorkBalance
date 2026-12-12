package com.workbalance.app;

import static com.workbalance.app.Dates.*;

import java.util.*;

final class Planner {
    final Store db;

    Planner(Store db) {
        this.db = db;
    }

    static void check(boolean ok, String error) {
        if (!ok) throw new IllegalArgumentException(error);
    }

    static String required(String text) {
        check(!text.trim().isEmpty(), "Complete all required fields.");
        return text.trim();
    }

    static Set<String> skills(String text) {
        Set<String> result = new LinkedHashSet<>();
        for (String x : text.split(","))
            if (!x.trim().isEmpty()) result.add(x.trim().toLowerCase(Locale.ROOT));
        return result;
    }

    static double match(Row e, Row t) {
        Set<String> needed = skills(t.s("skills"));
        int count = needed.size();
        needed.retainAll(skills(e.s("skills")));
        return count == 0 ? 0 : 100.0 * needed.size() / count;
    }

    Row employee(int id) {
        return db.first("SELECT * FROM staff WHERE id=?", id);
    }

    boolean away(Row e, String from, String to) {
        return (!e.s("away").isEmpty()
                        && e.s("away").compareTo(to) <= 0
                        && e.s("untilDay").compareTo(from) >= 0)
                || !db.first(
                                "SELECT id FROM requests WHERE absent=? AND status!='Closed' AND"
                                        + " returned='' AND start<=? AND finish>=?",
                                e.id(),
                                to,
                                from)
                        .isEmpty();
    }

    List<Row> openCover(int staff) {
        return db.query(
                "SELECT * FROM requests WHERE absent=? AND status!='Closed' AND returned=''",
                staff);
    }

    // Unassigned requests close. Active coverage ends on the return date and still needs handover.
    void returned(int staff, String day, String note) {
        check(day.compareTo(today()) <= 0, "The return date cannot be in the future.");
        check(!note.trim().isEmpty(), "Enter a reason or note.");
        List<Row> open = openCover(staff);
        check(!open.isEmpty() || away(employee(staff), today(), today()), "Already available.");
        for (Row r : open) {
            if (r.is("status", "Assigned")) {
                String end = day.compareTo(r.s("finish")) < 0 ? day : r.s("finish");
                if (end.compareTo(r.s("start")) < 0) end = r.s("start");
                String logged =
                        db.first(
                                        "SELECT max(x.day) day FROM extra x JOIN duties d ON"
                                                + " d.id=x.duty WHERE d.request=? AND"
                                                + " x.state!='Rejected'",
                                        r.id())
                                .s("day");
                if (logged.compareTo(end) > 0) end = logged;
                db.exec("UPDATE requests SET finish=?,returned=? WHERE id=?", end, day, r.id());
                manager(r, "Absent employee returned. Complete the handover.");
            } else {
                withdraw(r.id());
                db.exec(
                        "UPDATE requests SET status='Closed',returned=?,notes=? WHERE id=?",
                        day,
                        "Employee returned on " + day,
                        r.id());
            }
        }
        db.exec("UPDATE staff SET away='',untilDay='' WHERE id=?", staff);
        logStatus(staff, "Returned " + day, note);
    }

    void unavailable(int staff, String from, String to, String note) {
        check(!from.isEmpty() && !to.isEmpty() && from.compareTo(to) <= 0, "Enter valid dates.");
        check(!note.trim().isEmpty(), "Enter a reason or note.");
        check(
                openCover(staff).isEmpty(),
                "Coverage is open. Mark as returned or complete handover.");
        check(
                db.first(
                                "SELECT d.id FROM duties d JOIN requests r ON r.id=d.request WHERE"
                                    + " d.staff=? AND d.state IN('Pending','Accepted','Active') AND"
                                    + " r.start<=? AND r.finish>=?",
                                staff,
                                to,
                                from)
                        .isEmpty(),
                "This employee has an active duty or pending offer in these dates.");
        db.exec("UPDATE staff SET away=?,untilDay=? WHERE id=?", from, to, staff);
        logStatus(staff, "Unavailable until " + to, note);
    }

    private void logStatus(int staff, String label, String note) {
        db.exec(
                "INSERT INTO status_log(staff,day,label,note,author) VALUES(?,?,?,?,'HR')",
                staff,
                today(),
                label,
                note.trim());
    }

    boolean overlapPay(int id, String start, String end) {
        return !db.first(
                        "SELECT id FROM payroll WHERE staff=? AND period BETWEEN ? AND ? AND"
                                + " state='Published'",
                        id,
                        month(start),
                        month(end))
                .isEmpty();
    }

    // Only the larger of scheduled and logged hours counts for each duty in each week.
    double load(Row e, String start, String end, int exclude) {
        String first = monday(start), last = add(monday(end), 6);
        Map<String, Double> totals = new HashMap<>();
        double peak = 0;
        for (Row d :
                db.query(
                        "SELECT d.id,d.hours,d.state,r.start,r.finish FROM duties d JOIN requests r"
                            + " ON r.id=d.request WHERE d.staff=? AND d.state IN('Active','Closed')"
                            + " AND d.id!=? AND r.start<=? AND r.finish>=?",
                        e.id(),
                        exclude,
                        last,
                        first)) {
            Map<String, Double> logs = new HashMap<>();
            for (Row l :
                    db.query(
                            "SELECT day,hours FROM extra WHERE duty=? AND state!='Rejected' AND day"
                                    + " BETWEEN ? AND ?",
                            d.id(),
                            first,
                            last)) {
                String key = monday(l.s("day"));
                logs.put(key, logs.getOrDefault(key, 0d) + l.number("hours"));
            }
            String a = monday(d.s("start"));
            if (a.compareTo(first) < 0) a = first;
            for (String w = a;
                    w.compareTo(last) <= 0 && w.compareTo(d.s("finish")) <= 0;
                    w = add(w, 7)) {
                double h =
                        totals.getOrDefault(w, 0d)
                                + Math.max(
                                        d.is("state", "Active") ? d.number("hours") : 0,
                                        logs.getOrDefault(w, 0d));
                totals.put(w, h);
                peak = Math.max(peak, h);
            }
        }
        return e.number("regular") + peak;
    }

    static int limit(int base) {
        return base >= 40 ? 45 : base;
    }

    static final int RATE = 500;

    double week(Row e) {
        return load(e, today(), today(), 0);
    }

    List<Row> tasks(int request) {
        return db.query("SELECT * FROM tasks WHERE request=? ORDER BY id", request);
    }

    static class Candidate {
        Row e;
        int free;
        double current, score;
        String reason = "";

        int requested;

        boolean eligible() {
            return reason.isEmpty() && free >= requested;
        }

        boolean partial() {
            return reason.isEmpty() && free > 0 && free < requested;
        }
    }

    List<Candidate> candidates(Row r, List<Row> tasks, int hours) {
        List<Candidate> result = new ArrayList<>();
        for (Row e :
                db.query(
                        "SELECT s.*,a.email FROM staff s LEFT JOIN accounts a ON a.staff=s.id WHERE"
                                + " s.dept=? AND s.id!=?",
                        r.s("dept"),
                        r.n("absent"))) {
            Candidate c = new Candidate();
            c.e = e;
            c.requested = hours;
            String from = r.s("start"), to = r.s("finish");
            c.current = load(e, from, to, 0);
            c.free = (int) Math.max(0, limit(e.n("capacity")) - c.current);
            c.score = 100;
            for (Row t : tasks) c.score = Math.min(c.score, match(e, t));
            if (e.s("email").isEmpty()) c.reason = "Needs login";
            else if (!db.first(
                            "SELECT id FROM duties WHERE request=? AND staff=? AND"
                                    + " state='Declined'",
                            r.id(),
                            e.id())
                    .isEmpty()) c.reason = "Declined";
            else if (away(e, from, to)) c.reason = "Unavailable";
            else if (!skills(e.s("skills")).containsAll(skills(r.s("mandatory"))))
                c.reason = "Missing mandatory skill";
            else if (c.score < 75) c.reason = "Below 75%";
            else if (c.free == 0) c.reason = "Maximum weekly capacity reached";
            else if (overlapPay(e.id(), from, to)) c.reason = "Payroll closed";
            result.add(c);
        }
        result.sort(
                Comparator.comparing((Candidate c) -> !c.eligible())
                        .thenComparing(c -> !c.partial())
                        .thenComparingDouble(c -> -c.score)
                        .thenComparingDouble(c -> c.e.number("prior"))
                        .thenComparingDouble(c -> c.current));
        return result;
    }

    static class Share {
        int staff, hours;
        Map<Integer, Integer> parts = new LinkedHashMap<>();

        Share(int staff) {
            this.staff = staff;
        }

        void add(int task, int h) {
            parts.put(task, h);
            hours += h;
        }
    }

    // Residual paths let a specialist replace a generalist on a constrained task.
    List<Share> split(Row r, List<Row> tasks) {
        List<Candidate> people = candidates(r, Collections.emptyList(), 1);
        people.removeIf(c -> !c.eligible());
        int offset = 1 + tasks.size(), sink = offset + people.size();
        int[][] cap = new int[sink + 1][sink + 1];
        for (int i = 0; i < people.size(); i++) cap[offset + i][sink] = people.get(i).free;
        for (int j = 0; j < tasks.size(); j++) {
            Row task = tasks.get(j);
            cap[0][j + 1] = task.n("hours");
            for (int i = 0; i < people.size(); i++)
                if (match(people.get(i).e, task) >= 75) cap[j + 1][offset + i] = task.n("hours");
        }
        while (true) {
            int[] parent = new int[sink + 1];
            Arrays.fill(parent, -1);
            parent[0] = 0;
            Queue<Integer> q = new ArrayDeque<>();
            q.add(0);
            while (!q.isEmpty()) {
                int u = q.remove();
                for (int v = 1; v <= sink; v++)
                    if (parent[v] < 0 && cap[u][v] > 0) {
                        parent[v] = u;
                        q.add(v);
                    }
            }
            if (parent[sink] < 0) break;
            int amount = Integer.MAX_VALUE;
            for (int i = sink; i != 0; i = parent[i]) amount = Math.min(amount, cap[parent[i]][i]);
            for (int i = sink; i != 0; i = parent[i]) {
                cap[parent[i]][i] -= amount;
                cap[i][parent[i]] += amount;
            }
        }
        List<Share> out = new ArrayList<>();
        for (int i = 0; i < people.size(); i++) {
            Share share = new Share(people.get(i).e.id());
            for (int j = 0; j < tasks.size(); j++) {
                int h = cap[offset + i][j + 1];
                if (h > 0) share.add(tasks.get(j).id(), h);
            }
            if (share.hours > 0) out.add(share);
        }
        out.sort(Comparator.comparingInt((Share x) -> -x.hours));
        return out;
    }

    List<Row> parts(int duty) {
        return db.query(
                "SELECT t.*,s.hours AS portion FROM shares s JOIN tasks t ON t.id=s.task WHERE"
                        + " s.duty=?",
                duty);
    }

    void alert(String recipient, String message) {
        db.exec(
                "INSERT INTO alerts(recipient,message,day) VALUES(?,?,?)",
                recipient,
                message,
                today());
    }

    void manager(Row r, String message) {
        alert("Manager:" + r.s("dept"), "CR-" + r.id() + " · " + message);
    }

    void offer(Row r, List<Share> shares, List<Integer> pays, int lead, String brief) {
        check(
                r.is("status", "Pending") || r.is("status", "Manual review"),
                "Request already proposed.");
        check(
                shares.size() == pays.size() && shares.stream().anyMatch(x -> x.staff == lead),
                "Invalid team or primary replacement.");
        Set<Integer> unique = new HashSet<>();
        Map<Integer, Integer> totals = new HashMap<>();
        List<Row> tasks = tasks(r.id());
        for (Share share : shares) {
            check(unique.add(share.staff) && share.hours > 0, "Invalid or duplicate employee.");
            List<Row> selected = new ArrayList<>();
            int sum = 0;
            for (Row task : tasks)
                if (share.parts.containsKey(task.id())) {
                    int h = share.parts.get(task.id());
                    check(h > 0, "Invalid task hours.");
                    sum += h;
                    selected.add(task);
                    totals.put(task.id(), totals.getOrDefault(task.id(), 0) + h);
                }
            check(
                    sum == share.hours && selected.size() == share.parts.size(),
                    "Invalid task allocation.");
            check(
                    candidates(r, selected, share.hours).stream()
                            .anyMatch(c -> c.e.id() == share.staff && c.eligible()),
                    "Employee eligibility changed.");
        }
        for (Row task : tasks)
            check(
                    totals.getOrDefault(task.id(), 0) == task.n("hours"),
                    "Cover every task exactly.");
        int total = 0;
        for (int i = 0; i < shares.size(); i++) {
            Share s = shares.get(i);
            total += s.hours;
            db.exec(
                    "INSERT INTO duties(request,staff,hours,pay,state,brief)"
                            + " VALUES(?,?,?,?,'Pending',?)",
                    r.id(),
                    s.staff,
                    s.hours,
                    pays.get(i),
                    required(brief));
            int id = db.inserted();
            for (Map.Entry<Integer, Integer> part : s.parts.entrySet())
                db.exec("INSERT INTO shares VALUES(?,?,?)", id, part.getKey(), part.getValue());
            alert("Employee:" + s.staff, "Consent requested for " + r.s("title"));
        }
        check(total == r.n("hours"), "The plan does not cover all hours.");
        db.exec("UPDATE requests SET lead=?,status='Awaiting consent' WHERE id=?", lead, r.id());
    }

    void respond(Row d, int self, boolean yes, String reason) {
        check(
                d.n("staff") == self
                        && (d.is("state", "Pending") || (!yes && d.is("state", "Accepted"))),
                "Offer unavailable.");
        int id = d.n("request");
        Row r = db.first("SELECT * FROM requests WHERE id=?", id);
        db.exec(
                "UPDATE duties SET state=?,answered=? WHERE id=?",
                yes ? "Accepted" : "Declined",
                today(),
                d.id());
        if (!yes) {
            db.exec("UPDATE duties SET notes=? WHERE id=?", required(reason), d.id());
            withdraw(id);
        } else if (db.first("SELECT id FROM duties WHERE request=? AND state='Pending'", id)
                .isEmpty())
            db.exec("UPDATE requests SET status='Ready for approval' WHERE id=?", id);
        manager(r, employee(self).s("name") + (yes ? " accepted" : " declined"));
    }

    void withdraw(int id) {
        for (Row d :
                db.query(
                        "SELECT staff FROM duties WHERE request=? AND state"
                                + " IN('Pending','Accepted')",
                        id)) alert("Employee:" + d.n("staff"), "CR-" + id + " · Offer withdrawn");
        db.exec(
                "UPDATE duties SET state='Withdrawn' WHERE request=? AND state"
                        + " IN('Pending','Accepted')",
                id);
        db.exec("UPDATE requests SET status='Pending',lead=NULL WHERE id=?", id);
    }

    void activate(Row r) {
        check(r.is("status", "Ready for approval"), "Everyone must accept first.");
        int total = 0;
        for (Row d :
                db.query("SELECT * FROM duties WHERE request=? AND state='Accepted'", r.id())) {
            boolean ok = false;
            for (Candidate c : candidates(r, parts(d.id()), d.n("hours")))
                if (c.e.id() == d.n("staff") && c.eligible()) ok = true;
            check(ok, "Eligibility changed. Withdraw and recalculate the plan.");
            total += d.n("hours");
            alert("Employee:" + d.n("staff"), "Approved duty · " + r.s("title"));
            String summary =
                    "CR-"
                            + r.id()
                            + " · "
                            + employee(d.n("staff")).s("name")
                            + " · "
                            + d.n("hours")
                            + " h/week";
            alert("Finance", summary + " · Estimated PKR " + (RATE * d.n("hours")) + "/week");
            alert("HR", summary);
        }
        check(total == r.n("hours"), "Incomplete consent.");
        db.exec("UPDATE duties SET state='Active' WHERE request=? AND state='Accepted'", r.id());
        db.exec(
                "UPDATE requests SET status='Assigned',due=? WHERE id=?",
                add(r.s("start"), 14),
                r.id());
    }
}
