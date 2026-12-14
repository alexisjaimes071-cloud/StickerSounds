package com.alexis.stickersound.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

public class MediaProcessor {

    public static File getPackDir(Context context, String packId) {
        File dir = new File(context.getFilesDir(), "packs/" + packId);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static String saveStickerWebP(Context context, String packId, Uri sourceUri) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(), sourceUri);
        Bitmap rawBitmap = ImageDecoder.decodeBitmap(source, (decoder, info, src) ->
                decoder.setMutableRequired(true)
        );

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

        Bitmap.CompressFormat webpFormat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? Bitmap.CompressFormat.WEBP_LOSSY
                : Bitmap.CompressFormat.WEBP;

        int quality = 95;
        byte[] webpBytes;
        do {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            canvasBitmap.compress(webpFormat, quality, baos);
            webpBytes = baos.toByteArray();
            quality -= 5;
        } while (webpBytes.length > 100 * 1024 && quality > 10);

        String fileName = "stk_" + System.currentTimeMillis() + ".webp";
        File outFile = new File(getPackDir(context, packId), fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(webpBytes);
        }

        File trayFile = new File(getPackDir(context, packId), "tray.png");
        if (!trayFile.exists()) {
            Bitmap trayBitmap = Bitmap.createScaledBitmap(canvasBitmap, 96, 96, true);
            try (FileOutputStream tfos = new FileOutputStream(trayFile)) {
                trayBitmap.compress(Bitmap.CompressFormat.PNG, 90, tfos);
            }
        }

        return fileName;
    }

    public static void createDefaultTrayIcon(Context context, String packId) throws IOException {
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF25D366);
        File trayFile = new File(getPackDir(context, packId), "tray.png");
        try (FileOutputStream fos = new FileOutputStream(trayFile)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
        }
    }

    @SuppressWarnings("deprecation")
    public static MediaRecorder startOpusRecording(Context context, File outputFile, MediaRecorder.OnInfoListener maxDurationListener) throws IOException {
        MediaRecorder recorder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new MediaRecorder(context)
                : new MediaRecorder();

        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS);
        recorder.setAudioChannels(1);
        recorder.setAudioSamplingRate(48000);
        recorder.setAudioEncodingBitRate(32000);
        recorder.setMaxDuration(10000);
        if (maxDurationListener != null) {
            recorder.setOnInfoListener(maxDurationListener);
        }
        recorder.setOutputFile(outputFile.getAbsolutePath());
        recorder.prepare();
        recorder.start();
        return recorder;
    }

    /**
     * Convierte cualquier audio seleccionado del dispositivo (.mp3, .wav, .m4a, .ogg, .aac)
     * a un archivo .m4a (AAC-LC) válido de máximo 10 segundos y menor a 1 MB.
     */
    public static String importAndConvertAudio(Context context, String packId, Uri audioUri) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        boolean[] muxerStarted = {false};

        String outName = "snd_" + System.currentTimeMillis() + ".m4a";
        File outFile = new File(getPackDir(context, packId), outName);

        try {
            extractor.setDataSource(context, audioUri, null);
            int audioTrack = -1;
            MediaFormat inputFormat = null;
            String inputMime = null;

            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    inputFormat = fmt;
                    inputMime = mime;
                    break;
                }
            }

            if (audioTrack == -1 || inputFormat == null) {
                throw new IOException("El archivo seleccionado no contiene una pista de audio válida");
            }

            long durationUs = inputFormat.containsKey(MediaFormat.KEY_DURATION)
                    ? inputFormat.getLong(MediaFormat.KEY_DURATION) : 0;

            // Si ya es Opus nativo de <= 10 segundos, copiar directamente como .opus
            if (MediaFormat.MIMETYPE_AUDIO_OPUS.equals(inputMime) && durationUs > 0 && durationUs <= 10_000_000L) {
                String opusName = "snd_" + System.currentTimeMillis() + ".opus";
                File opusFile = new File(getPackDir(context, packId), opusName);
                try (InputStream in = context.getContentResolver().openInputStream(audioUri);
                     FileOutputStream out = new FileOutputStream(opusFile)) {
                    if (in != null) {
                        byte[] buf = new byte[4096];
                        int n;
                        long total = 0;
                        while ((n = in.read(buf)) != -1) {
                            total += n;
                            if (total > 1024 * 1024) {
                                opusFile.delete();
                                throw new IOException("El audio supera 1 MB");
                            }
                            out.write(buf, 0, n);
                        }
                        if (opusFile.length() > 512) {
                            return opusName;
                        }
                    }
                }
            }

            extractor.selectTrack(audioTrack);
            decoder = MediaCodec.createDecoderByType(inputMime);
            decoder.configure(inputFormat, null, null, 0);
            decoder.start();

            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            MediaCodec.BufferInfo encInfo = new MediaCodec.BufferInfo();
            boolean extractorDone = false;
            boolean decoderDone = false;
            boolean[] encoderDone = {false};
            int[] muxerTrackIndex = {-1};
            long firstSampleTimeUs = -1;
            final long maxDurationUs = 10_000_000L; // Máximo 10 segundos exigido por WhatsApp

            while (!encoderDone[0]) {
                // 1. Alimentar el decodificador con muestras normalizadas desde 0 hasta 10s
                if (!extractorDone) {
                    int inIdx = decoder.dequeueInputBuffer(5_000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = decoder.getInputBuffer(inIdx);
                        long sampleTime = extractor.getSampleTime();
                        int sampleSize = inBuf != null ? extractor.readSampleData(inBuf, 0) : -1;

                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            extractorDone = true;
                        } else {
                            if (firstSampleTimeUs < 0) {
                                firstSampleTimeUs = sampleTime;
                            }
                            long normalizedTime = Math.max(0, sampleTime - firstSampleTimeUs);
                            if (normalizedTime > maxDurationUs) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                extractorDone = true;
                            } else {
                                int flags = extractor.getSampleFlags();
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, normalizedTime, flags);
                                extractor.advance();
                            }
                        }
                    }
                }

                // 2. Extraer PCM decodificado y enviarlo al codificador AAC
                if (!decoderDone) {
                    int outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (encoder == null) {
                            MediaFormat pcmFmt = decoder.getOutputFormat();
                            int sr = pcmFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? pcmFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
                            int ch = pcmFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? pcmFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
                            if (ch > 2) ch = 2;

                            MediaFormat aacFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch);
                            aacFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                            aacFmt.setInteger(MediaFormat.KEY_BIT_RATE, 64000);
                            aacFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);

                            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                            encoder.configure(aacFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                            encoder.start();
                            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                        }
                    } else if (outIdx >= 0) {
                        if (encoder == null) {
                            int sr = inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
                            int ch = inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
                            if (ch > 2) ch = 2;

                            MediaFormat aacFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch);
                            aacFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                            aacFmt.setInteger(MediaFormat.KEY_BIT_RATE, 64000);
                            aacFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);

                            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                            encoder.configure(aacFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                            encoder.start();
                            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                        }

                        ByteBuffer pcmBuf = decoder.getOutputBuffer(outIdx);
                        if (pcmBuf != null && decInfo.size > 0) {
                            pcmBuf.position(decInfo.offset);
                            pcmBuf.limit(decInfo.offset + decInfo.size);
                            while (pcmBuf.hasRemaining()) {
                                int encInIdx = encoder.dequeueInputBuffer(5_000);
                                if (encInIdx >= 0) {
                                    ByteBuffer encInBuf = encoder.getInputBuffer(encInIdx);
                                    if (encInBuf != null) {
                                        int toCopy = Math.min(pcmBuf.remaining(), encInBuf.remaining());
                                        int oldLimit = pcmBuf.limit();
                                        pcmBuf.limit(pcmBuf.position() + toCopy);
                                        encInBuf.put(pcmBuf);
                                        pcmBuf.limit(oldLimit);
                                        encoder.queueInputBuffer(encInIdx, 0, toCopy, decInfo.presentationTimeUs, 0);
                                    }
                                } else {
                                    drainEncoder(encoder, muxer, encInfo, muxerTrackIndex, muxerStarted, encoderDone);
                                }
                            }
                        }

                        decoder.releaseOutputBuffer(outIdx, false);

                        if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decoderDone = true;
                            while (true) {
                                int encInIdx = encoder.dequeueInputBuffer(5_000);
                                if (encInIdx >= 0) {
                                    encoder.queueInputBuffer(encInIdx, 0, 0, decInfo.presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                    break;
                                }
                                drainEncoder(encoder, muxer, encInfo, muxerTrackIndex, muxerStarted, encoderDone);
                            }
                        }
                    }
                }

                // 3. Escribir tramas AAC en el contenedor .m4a
                if (encoder != null) {
                    drainEncoder(encoder, muxer, encInfo, muxerTrackIndex, muxerStarted, encoderDone);
                }
            }

            if (!outFile.exists() || outFile.length() < 512) {
                outFile.delete();
                throw new IOException("No se pudo convertir el audio seleccionado");
            }
            if (outFile.length() > 1024 * 1024) {
                outFile.delete();
                throw new IOException("El audio convertido supera 1 MB");
            }

            return outName;
        } catch (Exception e) {
            if (outFile.exists()) outFile.delete();
            throw new IOException("Error convirtiendo audio: " + e.getMessage(), e);
        } finally {
            try { extractor.release(); } catch (Exception ignored) {}
            try { if (decoder != null) { decoder.stop(); decoder.release(); } } catch (Exception ignored) {}
            try { if (encoder != null) { encoder.stop(); encoder.release(); } } catch (Exception ignored) {}
            try {
                if (muxer != null) {
                    if (muxerStarted[0]) muxer.stop();
                    muxer.release();
                }
            } catch (Exception ignored) {}
        }
    }

    private static void drainEncoder(MediaCodec encoder, MediaMuxer muxer, MediaCodec.BufferInfo encInfo,
                                     int[] muxerTrackIndex, boolean[] muxerStarted, boolean[] encoderDone) {
        while (true) {
            int encOutIdx = encoder.dequeueOutputBuffer(encInfo, 0);
            if (encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                break;
            } else if (encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (muxer != null && !muxerStarted[0]) {
                    muxerTrackIndex[0] = muxer.addTrack(encoder.getOutputFormat());
                    muxer.start();
                    muxerStarted[0] = true;
                }
            } else if (encOutIdx >= 0) {
                ByteBuffer encOutBuf = encoder.getOutputBuffer(encOutIdx);
                if ((encInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    encInfo.size = 0;
                }
                if (encOutBuf != null && encInfo.size > 0 && muxer != null && muxerStarted[0]) {
                    encOutBuf.position(encInfo.offset);
                    encOutBuf.limit(encInfo.offset + encInfo.size);
                    muxer.writeSampleData(muxerTrackIndex[0], encOutBuf, encInfo);
                }
                encoder.releaseOutputBuffer(encOutIdx, false);
                if ((encInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    encoderDone[0] = true;
                    break;
                }
            }
        }
    }
}