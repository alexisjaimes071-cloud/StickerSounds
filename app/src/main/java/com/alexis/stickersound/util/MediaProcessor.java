package com.alexis.stickersound.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.media.MediaRecorder;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class MediaProcessor {

    public static File getPackDir(Context context, String packId) {
        File dir = new File(context.getFilesDir(), "packs/" + packId);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    /**
     * Convierte una imagen de galería a WebP 512x512 px pesando < 100 KB.
     */
    public static String saveStickerWebP(Context context, String packId, Uri sourceUri) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(), sourceUri);
        Bitmap rawBitmap = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            decoder.setMutableRequired(true);
        });

        // Lienzo obligatorio de 512x512 con margen de 16px por lado (contenido 480x480)
        Bitmap canvasBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(canvasBitmap);

        int maxDim = 480;
        float ratio = Math.min((float) maxDim / rawBitmap.getWidth(), (float) maxDim / rawBitmap.getHeight());
        int targetW = Math.round(rawBitmap.getWidth() * ratio);
        int targetH = Math.round(rawBitmap.getHeight() * ratio);

        Bitmap scaled = Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true);
        int left = (512 - targetW) / 2;
        int top = (512 - targetH) / 2;
        canvas.drawBitmap(scaled, left, top, null);

        // Comprimir en bucle hasta garantizar < 100 KB (102,400 bytes)
        int quality = 95;
        byte[] webpBytes;
        do {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            canvasBitmap.compress(Bitmap.CompressFormat.WEBP, quality, baos);
            webpBytes = baos.toByteArray();
            quality -= 5;
        } while (webpBytes.length > 100 * 1024 && quality > 10);

        String fileName = "stk_" + System.currentTimeMillis() + ".webp";
        File outFile = new File(getPackDir(context, packId), fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(webpBytes);
        }

        // Actualizar tray.png (96x96 px, < 50 KB) usando este sticker si aún no existe
        File trayFile = new File(getPackDir(context, packId), "tray.png");
        if (!trayFile.exists()) {
            Bitmap trayBitmap = Bitmap.createScaledBitmap(canvasBitmap, 96, 96, true);
            try (FileOutputStream tfos = new FileOutputStream(trayFile)) {
                trayBitmap.compress(Bitmap.CompressFormat.PNG, 90, tfos);
            }
        }

        return fileName;
    }

    /**
     * Crea un ícono tray.png inicial vacío para el paquete.
     */
    public static void createDefaultTrayIcon(Context context, String packId) throws IOException {
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF6200EE);
        File trayFile = new File(getPackDir(context, packId), "tray.png");
        try (FileOutputStream fos = new FileOutputStream(trayFile)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
        }
    }

    /**
     * Inicia una grabación nativa en Ogg/Opus limitada a 10 segundos.
     */
    public static MediaRecorder startOpusRecording(File outputFile, MediaRecorder.OnInfoListener maxDurationListener) throws IOException {
        MediaRecorder recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS);
        recorder.setAudioChannels(1);
        recorder.setAudioSamplingRate(48000);
        recorder.setAudioEncodingBitRate(32000); // 32 kbps (~40 KB para 10s)
        recorder.setMaxDuration(10000); // Límite estricto de 10 segundos de WhatsApp
        if (maxDurationListener != null) {
            recorder.setOnInfoListener(maxDurationListener);
        }
        recorder.setOutputFile(outputFile.getAbsolutePath());
        recorder.prepare();
        recorder.start();
        return recorder;
    }

    /**
     * Copia un audio .opus o .m4a seleccionado por el usuario (máx 1 MB).
     */
    public static String importAudioFile(Context context, String packId, Uri audioUri, String extension) throws IOException {
        String cleanExt = extension.startsWith(".") ? extension : "." + extension;
        String fileName = "snd_" + System.currentTimeMillis() + cleanExt;
        File outFile = new File(getPackDir(context, packId), fileName);

        try (InputStream in = context.getContentResolver().openInputStream(audioUri);
             FileOutputStream out = new FileOutputStream(outFile)) {
            if (in == null) throw new IOException("No se pudo abrir el audio");
            byte[] buffer = new byte[4096];
            int len;
            long total = 0;
            while ((len = in.read(buffer)) != -1) {
                total += len;
                if (total > 1024 * 1024) { // Máximo 1 MB permitido por WhatsApp
                    outFile.delete();
                    throw new IOException("El audio supera el límite de 1 MB de WhatsApp");
                }
                out.write(buffer, 0, len);
            }
        }
        return fileName;
    }
}