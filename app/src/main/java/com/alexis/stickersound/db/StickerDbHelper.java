package com.alexis.stickersound.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.alexis.stickersound.model.StickerItem;
import com.alexis.stickersound.model.StickerPack;

import java.util.ArrayList;
import java.util.List;

public class StickerDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "stickersound.db";
    private static final int DB_VERSION = 1;

    public StickerDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE packs (" +
                "id TEXT PRIMARY KEY, " +
                "name TEXT NOT NULL, " +
                "publisher TEXT NOT NULL, " +
                "tray_file TEXT NOT NULL, " +
                "image_data_version INTEGER DEFAULT 1)");

        db.execSQL("CREATE TABLE stickers (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "pack_id TEXT NOT NULL, " +
                "image_file TEXT NOT NULL, " +
                "sound_file TEXT, " +
                "emoji TEXT DEFAULT '😀', " +
                "FOREIGN KEY(pack_id) REFERENCES packs(id) ON DELETE CASCADE)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS stickers");
        db.execSQL("DROP TABLE IF EXISTS packs");
        onCreate(db);
    }

    public void createPack(StickerPack pack) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("id", pack.id);
        values.put("name", pack.name);
        values.put("publisher", pack.publisher);
        values.put("tray_file", pack.trayImageFile);
        values.put("image_data_version", pack.imageDataVersion);
        db.insert("packs", null, values);
    }

    public List<StickerPack> getAllPacks() {
        List<StickerPack> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id, name, publisher, tray_file, image_data_version FROM packs ORDER BY rowid DESC", null);
        while (c.moveToNext()) {
            StickerPack p = new StickerPack(
                    c.getString(0),
                    c.getString(1),
                    c.getString(2),
                    c.getString(3),
                    c.getInt(4)
            );
            p.stickers = getStickersForPack(p.id);
            list.add(p);
        }
        c.close();
        return list;
    }

    public StickerPack getPackById(String packId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id, name, publisher, tray_file, image_data_version FROM packs WHERE id = ?", new String[]{packId});
        StickerPack pack = null;
        if (c.moveToFirst()) {
            pack = new StickerPack(
                    c.getString(0),
                    c.getString(1),
                    c.getString(2),
                    c.getString(3),
                    c.getInt(4)
            );
            pack.stickers = getStickersForPack(pack.id);
        }
        c.close();
        return pack;
    }

    public List<StickerItem> getStickersForPack(String packId) {
        List<StickerItem> items = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id, pack_id, image_file, sound_file, emoji FROM stickers WHERE pack_id = ? ORDER BY id ASC", new String[]{packId});
        while (c.moveToNext()) {
            items.add(new StickerItem(
                    c.getLong(0),
                    c.getString(1),
                    c.getString(2),
                    c.getString(3),
                    c.getString(4)
            ));
        }
        c.close();
        return items;
    }

    public void addSticker(String packId, String imageFile, String soundFile, String emoji) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("pack_id", packId);
        values.put("image_file", imageFile);
        values.put("sound_file", soundFile);
        values.put("emoji", (emoji == null || emoji.isEmpty()) ? "😀" : emoji);
        db.insert("stickers", null, values);
        incrementPackVersion(packId);
    }

    public void updateStickerSound(long stickerId, String packId, String newSoundFile) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("sound_file", newSoundFile);
        db.update("stickers", values, "id = ?", new String[]{String.valueOf(stickerId)});
        incrementPackVersion(packId);
    }

    public void deleteSticker(long stickerId, String packId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("stickers", "id = ?", new String[]{String.valueOf(stickerId)});
        incrementPackVersion(packId);
    }

    public void incrementPackVersion(String packId) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE packs SET image_data_version = image_data_version + 1 WHERE id = ?", new Object[]{packId});
    }
}