package com.workbalance.app;

import static com.workbalance.app.Dates.*;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import java.io.*;

// Provision the private SQLite file once. An existing workspace always takes precedence.
final class WorkspaceInstaller {
    static final String FILE = "workbalance.db";

    private WorkspaceInstaller() {}

    static synchronized void prepare(Context context) {
        File target = context.getDatabasePath(FILE);
        if (target.exists() && target.length() > 0) {
            // A rolled-back creation can leave a SQLite header and android_metadata only.
            try (SQLiteDatabase current =
                    SQLiteDatabase.openDatabase(
                            target.getPath(),
                            null,
                            SQLiteDatabase.OPEN_READONLY,
                            db ->
                                    android.util.Log.e(
                                            "WorkBalance", "Existing file requires recovery"))) {
                if (android.database.DatabaseUtils.longForQuery(
                                        current,
                                        "SELECT count(*) FROM sqlite_master WHERE type='table' AND"
                                            + " name NOT IN ('android_metadata','sqlite_sequence')",
                                        null)
                                > 0) return;
            }
        }
        File directory = target.getParentFile();
        if (directory == null || (!directory.isDirectory() && !directory.mkdirs())) {
            throw new IllegalStateException("Cannot create database directory");
        }
        try {
            File temp = File.createTempFile("workbalance", ".db", directory);
            try {
                try (InputStream in = context.getAssets().open("workbalance.db");
                        FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    out.getFD().sync();
                }
                try (SQLiteDatabase db =
                        SQLiteDatabase.openDatabase(
                                temp.getPath(), null, SQLiteDatabase.OPEN_READWRITE)) {
                    if (!db.isDatabaseIntegrityOk())
                        throw new IOException("Invalid workspace database");
                    setDates(db);
                }
                File old = new File(directory, "empty-" + System.currentTimeMillis() + ".db");
                if (target.exists()) {
                    if (!target.renameTo(old)) throw new IOException("Cannot preserve empty file");
                    for (String suffix : new String[] {"-wal", "-shm", "-journal"}) {
                        File sidecar = new File(target.getPath() + suffix);
                        if (sidecar.exists()
                                && !sidecar.renameTo(new File(old.getPath() + suffix))) {
                            throw new IOException("Cannot move empty database journal");
                        }
                    }
                }
                if (!temp.renameTo(target)) throw new IOException("Could not install workspace");
            } finally {
                if (temp.exists()) temp.delete();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Workspace installation failed", e);
        }
    }

    private static void setDates(SQLiteDatabase db) {
        String now = today();
        String previous = add(month(now) + "-01", -1);
        String due = add(now, 14);
        db.execSQL(
                "UPDATE requests SET start=?,finish=?,due=? WHERE id=99",
                new Object[] {previous, previous, previous});
        db.execSQL(
                "UPDATE requests SET start=?,finish=?,due=? WHERE id=100",
                new Object[] {now, due, due});
        db.execSQL(
                "UPDATE requests SET start=?,finish=? WHERE id=101",
                new Object[] {now, add(now, 28)});
        db.execSQL(
                "UPDATE extra SET day=CASE WHEN id=99 THEN ? ELSE ? END",
                new Object[] {previous, now});
        db.execSQL(
                "UPDATE payroll SET period=?, paid=CASE WHEN id=101 THEN ? ELSE '' END",
                new Object[] {month(previous), previous});
        db.execSQL("UPDATE concerns SET day=?", new Object[] {now});
        db.execSQL("UPDATE alerts SET day=?", new Object[] {now});
    }
}
