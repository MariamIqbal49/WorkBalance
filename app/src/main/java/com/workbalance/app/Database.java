package com.workbalance.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public final class Database extends SQLiteOpenHelper {
    public Database(Context context) {
        super(context, "workbalance.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE staff (id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        insert(db, "Mariam Iqbal");
        insert(db, "Bilal Ahmed");
        insert(db, "Hira Khan");
    }

    private void insert(SQLiteDatabase db, String name) {
        ContentValues row = new ContentValues();
        row.put("name", name);
        db.insertOrThrow("staff", null, row);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1) onCreate(db);
    }

    public int employeeCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM staff", null)) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }
}
