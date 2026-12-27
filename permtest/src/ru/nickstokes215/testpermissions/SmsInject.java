package ru.nickstokes215.testpermissions;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * Запись входящего SMS в mmssms.db из app_process.
 * Провайдер content://sms часто пускает только приложение SMS по умолчанию.
 * Прямой sqlite3 на телефоне может отсутствовать и не создаёт цепочку threads,
 * поэтому список сообщений остаётся пустым.
 */
public final class SmsInject {

    private SmsInject() {
    }

    public static void main(String[] args) {
        if (args == null || args.length < 1) {
            System.out.println("SQL_FAIL no-db");
            return;
        }
        String body = "Тестовое сообщение. Ответить нельзя.";
        long when = System.currentTimeMillis();
        if (args.length > 1) {
            try {
                when = Long.parseLong(args[1]);
            } catch (Throwable ignored) {
            }
        }
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(args[0], null, SQLiteDatabase.OPEN_READWRITE);
            long addressId = findOrInsert(db, "canonical_addresses", "address", "0000");
            long threadId = findThread(db, addressId);
            if (threadId < 0) {
                ContentValues thread = new ContentValues();
                thread.put("date", when);
                thread.put("message_count", 1);
                thread.put("recipient_ids", addressId > 0 ? Long.toString(addressId) : "0");
                thread.put("snippet", body);
                thread.put("snippet_cs", 0);
                thread.put("read", 0);
                thread.put("type", 0);
                thread.put("error", 0);
                thread.put("has_attachment", 0);
                threadId = db.insert("threads", null, thread);
            }
            ContentValues sms = new ContentValues();
            sms.put("address", "0000");
            sms.put("body", body);
            sms.put("date", when);
            sms.put("date_sent", when);
            sms.put("read", 0);
            sms.put("seen", 0);
            sms.put("type", 1);
            sms.put("protocol", 0);
            sms.put("status", -1);
            if (threadId > 0) {
                sms.put("thread_id", threadId);
            }
            long id = db.insert("sms", null, sms);
            if (id < 0) {
                System.out.println("SQL_FAIL insert");
                return;
            }
            if (threadId > 0) {
                ContentValues touch = new ContentValues();
                touch.put("date", when);
                touch.put("snippet", body);
                touch.put("read", 0);
                db.update("threads", touch, "_id=?", new String[] {Long.toString(threadId)});
            }
            System.out.println("SQL_OK " + id);
        } catch (Throwable t) {
            System.out.println("SQL_FAIL " + t.getClass().getSimpleName());
        } finally {
            if (db != null) {
                db.close();
            }
        }
    }

    private static long findOrInsert(SQLiteDatabase db, String table, String column, String value) {
        Cursor cursor = null;
        try {
            cursor = db.query(table, new String[] {"_id"}, column + "=?", new String[] {value}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        ContentValues values = new ContentValues();
        values.put(column, value);
        return db.insert(table, null, values);
    }

    private static long findThread(SQLiteDatabase db, long addressId) {
        if (addressId <= 0) {
            return -1;
        }
        Cursor cursor = null;
        try {
            cursor = db.query("threads", new String[] {"_id"}, "recipient_ids=?",
                    new String[] {Long.toString(addressId)}, null, null, "_id DESC");
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return -1;
    }
}
