package com.alexis.stickersound.provider;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alexis.stickersound.db.StickerDbHelper;
import com.alexis.stickersound.model.StickerItem;
import com.alexis.stickersound.model.StickerPack;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Collections;
import java.util.List;

public class StickerContentProvider extends ContentProvider {

    public static final String STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier";
    public static final String STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name";
    public static final String STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher";
    public static final String STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon";
    public static final String ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link";
    public static final String IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link";
    public static final String PUBLISHER_EMAIL = "sticker_pack_publisher_email";
    public static final String PUBLISHER_WEBSITE = "sticker_pack_publisher_website";
    public static final String PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website";
    public static final String LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website";
    public static final String IMAGE_DATA_VERSION = "image_data_version";
    public static final String AVOID_CACHE = "whatsapp_will_not_cache_stickers";
    public static final String ANIMATED_STICKER_PACK = "animated_sticker_pack";

    public static final String STICKER_FILE_NAME_IN_QUERY = "sticker_file_name";
    public static final String STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji";
    public static final String STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text";
    public static final String STICKER_SOUND_FILE_NAME_IN_QUERY = "sticker_sound_file_name";

    private static final int METADATA_CODE = 1;
    private static final int METADATA_SINGLE_CODE = 2;
    private static final int STICKERS_CODE = 3;
    private static final int STICKERS_ASSET_CODE = 4;

    private UriMatcher uriMatcher;
    private StickerDbHelper dbHelper;

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context == null) return false;
        dbHelper = new StickerDbHelper(context);

        String authority = context.getPackageName() + ".stickercontentprovider";
        uriMatcher = new UriMatcher(UriMatcher.NO_MATCH);
        uriMatcher.addURI(authority, "metadata", METADATA_CODE);
        uriMatcher.addURI(authority, "metadata/*", METADATA_SINGLE_CODE);
        uriMatcher.addURI(authority, "stickers/*", STICKERS_CODE);
        uriMatcher.addURI(authority, "stickers_asset/*/*", STICKERS_ASSET_CODE);
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection,
                        @Nullable String[] selectionArgs, @Nullable String sortOrder) {
        int code = uriMatcher.match(uri);
        if (code == METADATA_CODE) {
            return buildPacksCursor(dbHelper.getAllPacks());
        } else if (code == METADATA_SINGLE_CODE) {
            String packId = uri.getLastPathSegment();
            StickerPack pack = dbHelper.getPackById(packId);
            return buildPacksCursor(pack != null ? Collections.singletonList(pack) : Collections.emptyList());
        } else if (code == STICKERS_CODE) {
            String packId = uri.getLastPathSegment();
            return buildStickersCursor(dbHelper.getStickersForPack(packId));
        }
        return null;
    }

    private Cursor buildPacksCursor(List<StickerPack> packs) {
        String[] columns = {
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK
        };
        MatrixCursor cursor = new MatrixCursor(columns);
        for (StickerPack p : packs) {
            cursor.addRow(new Object[]{
                    p.id,
                    p.name,
                    p.publisher,
                    p.trayImageFile,
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    String.valueOf(p.imageDataVersion),
                    1,
                    0
            });
        }
        return cursor;
    }

    private Cursor buildStickersCursor(List<StickerItem> stickers) {
        String[] columns = {
                STICKER_FILE_NAME_IN_QUERY,
                STICKER_FILE_EMOJI_IN_QUERY,
                STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY,
                STICKER_SOUND_FILE_NAME_IN_QUERY
        };
        MatrixCursor cursor = new MatrixCursor(columns);
        for (StickerItem s : stickers) {
            String emoji = (s.emoji != null && !s.emoji.trim().isEmpty()) ? s.emoji.trim() : "😀";
            cursor.addRow(new Object[]{
                    s.imageFileName,
                    emoji,
                    "Sticker personalizado",
                    s.hasSound() ? s.soundFileName : null
            });
        }
        return cursor;
    }

    @Nullable
    @Override
    public AssetFileDescriptor openAssetFile(@NonNull Uri uri, @NonNull String mode) throws FileNotFoundException {
        if (uriMatcher.match(uri) != STICKERS_ASSET_CODE || getContext() == null) {
            throw new FileNotFoundException("URI inválida: " + uri);
        }
        List<String> segments = uri.getPathSegments();
        String packId = segments.get(segments.size() - 2);
        String fileName = segments.get(segments.size() - 1);

        if (packId.contains("..") || fileName.contains("..")) {
            throw new FileNotFoundException("Ruta no permitida");
        }

        File file = new File(getContext().getFilesDir(), "packs/" + packId + "/" + fileName);
        if (!file.exists() || file.length() == 0) {
            throw new FileNotFoundException("Archivo inválido o vacío: " + file.getAbsolutePath());
        }

        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        return new AssetFileDescriptor(pfd, 0, file.length());
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri) {
        String authority = getContext() != null ? getContext().getPackageName() + ".stickercontentprovider" : "";
        switch (uriMatcher.match(uri)) {
            case METADATA_CODE:
                return "vnd.android.cursor.dir/vnd." + authority + ".metadata";
            case METADATA_SINGLE_CODE:
                return "vnd.android.cursor.item/vnd." + authority + ".metadata";
            case STICKERS_CODE:
                return "vnd.android.cursor.dir/vnd." + authority + ".stickers";
            case STICKERS_ASSET_CODE:
                String path = uri.toString();
                if (path.endsWith(".opus")) return "audio/ogg";
                if (path.endsWith(".m4a")) return "audio/mp4";
                if (path.endsWith(".png")) return "image/png";
                return "image/webp";
            default:
                return null;
        }
    }

    @Nullable @Override public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) { return null; }
    @Override public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) { return 0; }
    @Override public int update(@NonNull Uri uri, @Nullable ContentValues values, @Nullable String selection, @Nullable String[] selectionArgs) { return 0; }
}