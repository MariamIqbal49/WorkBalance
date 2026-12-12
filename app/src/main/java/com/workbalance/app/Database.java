package com.workbalance.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;

import java.util.*;

final class Database extends SQLiteOpenHelper implements Store {
    private SQLiteDatabase connection;

    Database(Context context) {
        this(context, WorkspaceInstaller.FILE);
    }

    Database(Context context, String file) {
        super(
                context,
                file,
                null,
                8,
                corrupt ->
                        android.util.Log.e(
                                "WorkBalance",
                                "SQLite reported corruption. Original files preserved."));
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        connection = db;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        connection = db;
        Schema.create(this);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        connection = db;
        Schema.upgrade(this);
        Schema.recoverAccounts(this);
        if (from < 3) Schema.upgradeRoster(this);
        Schema.recoverDemo(this);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        connection = db;
        if (!db.isReadOnly()) transaction(() -> Schema.recoverAccounts(this));
        // Check the workspace before offering sign-in, including older installations.
        first(
                "SELECT a.email,s.name,r.returned FROM accounts a LEFT JOIN staff s ON s.id=a.staff"
                        + " LEFT JOIN requests r ON r.absent=s.id LIMIT 1");
    }

    public List<Row> query(String sql, Object... params) {
        List<Row> results = new ArrayList<>();
        String[] args = new String[params.length];
        for (int i = 0; i < params.length; i++) args[i] = String.valueOf(params[i]);
        try (Cursor c = connection.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                Row row = new Row();
                for (int i = 0; i < c.getColumnCount(); i++)
                    row.put(c.getColumnName(i), c.getString(i));
                results.add(row);
            }
        }
        return results;
    }

    public void exec(String sql, Object... params) {
        connection.execSQL(sql, params);
    }

    // Called from the single UI writer. Flush WAL before taking an exclusive snapshot.
    void snapshot(java.io.File file, java.io.OutputStream output) throws java.io.IOException {
        if (connection.isWriteAheadLoggingEnabled()) connection.disableWriteAheadLogging();
        connection.beginTransaction();
        try (java.io.InputStream in = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[16384];
            int length;
            while ((length = in.read(buffer)) != -1) output.write(buffer, 0, length);
            output.flush();
            connection.setTransactionSuccessful();
        } finally {
            connection.endTransaction();
        }
    }

    public void transaction(Runnable action) {
        connection.beginTransaction();
        try {
            action.run();
            connection.setTransactionSuccessful();
        } finally {
            connection.endTransaction();
        }
    }
}
