package com.alexis.stickersound.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.media.MediaCodec;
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
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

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
        } while (webpBytes.length > 100 * 1024 && quality >= 5);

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
     * Convierte cualquier archivo de audio del celular (.mp3, .wav, .m4a, .ogg, .aac)
     * al formato oficial recomendado por WhatsApp: Opus en contenedor Ogg (.opus),
     * 48 kHz mono, máximo 10 segundos y menor a 1 MB.
     */
    public static String importAndConvertAudio(Context context, String packId, Uri audioUri) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        boolean[] muxerStarted = {false};

        String outName = "snd_" + System.currentTimeMillis() + ".opus";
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
                throw new IOException("El archivo no contiene una pista de audio válida");
            }

            long durationUs = inputFormat.containsKey(MediaFormat.KEY_DURATION)
                    ? inputFormat.getLong(MediaFormat.KEY_DURATION) : 0;

            // Si ya es Opus nativo de <= 10 segundos, copiar directamente
            if (MediaFormat.MIMETYPE_AUDIO_OPUS.equals(inputMime) && durationUs > 0 && durationUs <= 10_000_000L) {
                try (InputStream in = context.getContentResolver().openInputStream(audioUri);
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    if (in != null) {
                        byte[] buf = new byte[4096];
                        int n;
                        long total = 0;
                        while ((n = in.read(buf)) != -1) {
                            total += n;
                            if (total > 1024 * 1024) {
                                outFile.delete();
                                throw new IOException("El audio supera 1 MB");
                            }
                            out.write(buf, 0, n);
                        }
                        if (outFile.length() > 512) {
                            return outName;
                        }
                    }
                }
            }

            // Paso 1: Decodificar hasta 10 segundos de audio a PCM mono de 48 kHz
            extractor.selectTrack(audioTrack);
            decoder = MediaCodec.createDecoderByType(inputMime);
            decoder.configure(inputFormat, null, null, 0);
            decoder.start();

            int pcmSampleRate = inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int pcmChannels = inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;

            ByteArrayOutputStream mono48kPcm = new ByteArrayOutputStream();
            final int maxTargetSamples = 48000 * 10; // Exactamente 10.0 segundos a 48 kHz
            int collectedTargetSamples = 0;

            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            boolean extractorDone = false;
            boolean decoderDone = false;
            long firstSampleTimeUs = -1;

            while (!decoderDone) {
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
                            if (firstSampleTimeUs < 0) firstSampleTimeUs = sampleTime;
                            long relTime = Math.max(0, sampleTime - firstSampleTimeUs);
                            if (relTime > 10_200_000L || collectedTargetSamples >= maxTargetSamples) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                extractorDone = true;
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, relTime, extractor.getSampleFlags());
                                extractor.advance();
                            }
                        }
                    }
                }

                int outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = decoder.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        pcmSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        pcmChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                } else if (outIdx >= 0) {
                    ByteBuffer outBuf = decoder.getOutputBuffer(outIdx);
                    if (outBuf != null && decInfo.size > 0 && collectedTargetSamples < maxTargetSamples) {
                        outBuf.position(decInfo.offset);
                        outBuf.limit(decInfo.offset + decInfo.size);
                        ShortBuffer sb = outBuf.order(ByteOrder.nativeOrder()).asShortBuffer();
                        short[] interleaved = new short[sb.remaining()];
                        sb.get(interleaved);

                        int frames = interleaved.length / Math.max(1, pcmChannels);
                        short[] mono = new short[frames];
                        for (int f = 0; f < frames; f++) {
                            int sum = 0;
                            for (int c = 0; c < pcmChannels; c++) {
                                sum += interleaved[f * pcmChannels + c];
                            }
                            mono[f] = (short) (sum / Math.max(1, pcmChannels));
                        }

                        short[] resampled = resampleTo48k(mono, pcmSampleRate);
                        int allowed = Math.min(resampled.length, maxTargetSamples - collectedTargetSamples);
                        byte[] chunkBytes = new byte[allowed * 2];
                        ByteBuffer.wrap(chunkBytes).order(ByteOrder.nativeOrder()).asShortBuffer().put(resampled, 0, allowed);
                        mono48kPcm.write(chunkBytes);
                        collectedTargetSamples += allowed;
                    }
                    decoder.releaseOutputBuffer(outIdx, false);
                    if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        decoderDone = true;
                    }
                }
            }

            decoder.stop();
            decoder.release();
            decoder = null;

            byte[] pcmBytes = mono48kPcm.toByteArray();
            if (pcmBytes.length < 1920) {
                throw new IOException("El archivo de audio está vacío o es demasiado corto");
            }

            // Paso 2: Codificar PCM 48 kHz mono a Opus dentro de contenedor Ogg (.opus)
            MediaFormat opusFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, 48000, 1);
            opusFormat.setInteger(MediaFormat.KEY_BIT_RATE, 32000);
            opusFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            encoder.configure(opusFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();

            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);

            MediaCodec.BufferInfo encInfo = new MediaCodec.BufferInfo();
            int[] muxerTrackIndex = {-1};
            boolean[] encoderDone = {false};
            int offset = 0;
            long totalSamplesFed = 0;
            final int frameBytes = 1920; // 960 muestras = 20 ms exactos de trama Opus a 48 kHz

            while (!encoderDone[0]) {
                int inIdx = encoder.dequeueInputBuffer(5_000);
                if (inIdx >= 0) {
                    ByteBuffer inBuf = encoder.getInputBuffer(inIdx);
                    if (inBuf != null) {
                        inBuf.clear();
                        if (offset < pcmBytes.length) {
                            int maxChunk = Math.min(inBuf.capacity(), 8 * frameBytes);
                            int len = Math.min(pcmBytes.length - offset, maxChunk);
                            inBuf.put(pcmBytes, offset, len);
                            long ptsUs = (totalSamplesFed * 1_000_000L) / 48000L;
                            encoder.queueInputBuffer(inIdx, 0, len, ptsUs, 0);
                            offset += len;
                            totalSamplesFed += (len / 2);
                        } else {
                            long ptsUs = (totalSamplesFed * 1_000_000L) / 48000L;
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        }
                    }
                }
                drainEncoder(encoder, muxer, encInfo, muxerTrackIndex, muxerStarted, encoderDone);
            }

            if (!outFile.exists() || outFile.length() < 256) {
                outFile.delete();
                throw new IOException("No se pudo generar el archivo .opus");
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

    private static short[] resampleTo48k(short[] input, int srcRate) {
        if (input.length == 0 || srcRate == 48000 || srcRate <= 0) {
            return input;
        }
        double ratio = (double) srcRate / 48000.0;
        int outLen = Math.max(1, (int) Math.ceil(input.length / ratio));
        short[] out = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            double srcPos = i * ratio;
            int idx0 = (int) srcPos;
            if (idx0 >= input.length - 1) {
                out[i] = input[input.length - 1];
            } else {
                double frac = srcPos - idx0;
                out[i] = (short) Math.round(input[idx0] * (1.0 - frac) + input[idx0 + 1] * frac);
            }
        }
        return out;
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