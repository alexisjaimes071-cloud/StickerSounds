package com.alexis.stickersound.model;

public class StickerItem {
    public long id;
    public String packId;
    public String imageFileName;
    public String soundFileName; // Puede ser null si el sticker no tiene sonido
    public String emoji;

    public StickerItem(long id, String packId, String imageFileName, String soundFileName, String emoji) {
        this.id = id;
        this.packId = packId;
        this.imageFileName = imageFileName;
        this.soundFileName = soundFileName;
        this.emoji = emoji;
    }

    public boolean hasSound() {
        return soundFileName != null && !soundFileName.trim().isEmpty();
    }
}