package com.alexis.stickersound.model;

import java.util.ArrayList;
import java.util.List;

public class StickerPack {
    public String id;
    public String name;
    public String publisher;
    public String trayImageFile;
    public int imageDataVersion;
    public List<StickerItem> stickers = new ArrayList<>();

    public StickerPack(String id, String name, String publisher, String trayImageFile, int imageDataVersion) {
        this.id = id;
        this.name = name;
        this.publisher = publisher;
        this.trayImageFile = trayImageFile;
        this.imageDataVersion = imageDataVersion;
    }
}