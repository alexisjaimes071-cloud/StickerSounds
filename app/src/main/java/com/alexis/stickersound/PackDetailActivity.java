package com.alexis.stickersound;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.alexis.stickersound.adapter.StickerGridAdapter;
import com.alexis.stickersound.db.StickerDbHelper;
import com.alexis.stickersound.model.StickerItem;
import com.alexis.stickersound.model.StickerPack;
import com.alexis.stickersound.util.MediaProcessor;

import java.io.File;

public class PackDetailActivity extends AppCompatActivity {

    private String packId;
    private StickerDbHelper dbHelper;
    private StickerPack currentPack;
    private RecyclerView rvGrid;
    private TextView tvTitle, tvSubtitle;

    private String pendingWebpFile;
    private String pendingSoundFile;
    private TextView activeAudioStatusView;
    private MediaRecorder mediaRecorder;
    private boolean isRecording = false;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        pendingWebpFile = MediaProcessor.saveStickerWebP(this, packId, uri);
                        pendingSoundFile = null;
                        showConfigureStickerDialog();
                    } catch (Exception e) {
                        Toast.makeText(this, "Error procesando imagen: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
            });

    private final ActivityResultLauncher<String[]> pickAudioLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    try {
                        String path = uri.toString().toLowerCase();
                        String ext = path.endsWith(".m4a") ? ".m4a" : ".opus";
                        pendingSoundFile = MediaProcessor.importAudioFile(this, packId, uri, ext);
                        if (activeAudioStatusView != null) {
                            activeAudioStatusView.setText("Audio listo: " + pendingSoundFile);
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pack_detail);

        packId = getIntent().getStringExtra("pack_id");
        dbHelper = new StickerDbHelper(this);

        tvTitle = findViewById(R.id.tvDetailTitle);
        tvSubtitle = findViewById(R.id.tvDetailSubtitle);
        rvGrid = findViewById(R.id.rvStickersGrid);
        rvGrid.setLayoutManager(new GridLayoutManager(this, 3));

        findViewById(R.id.btnExportDetail).setOnClickListener(v -> exportPack());
        refreshPack();
    }

    private void refreshPack() {
        currentPack = dbHelper.getPackById(packId);
        if (currentPack == null) {
            finish();
            return;
        }
        tvTitle.setText(currentPack.name);
        tvSubtitle.setText(currentPack.stickers.size() + " / 30 stickers (mín. 3 para WhatsApp)");

        StickerGridAdapter adapter = new StickerGridAdapter(this, packId, currentPack.stickers,
                new StickerGridAdapter.OnStickerClickListener() {
                    @Override
                    public void onAddNewSticker() {
                        pickImageLauncher.launch("image/*");
                    }

                    @Override
                    public void onStickerClick(StickerItem item) {
                        showStickerOptionsDialog(item);
                    }
                });
        rvGrid.setAdapter(adapter);
    }

    private void showConfigureStickerDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_sticker, null);
        ImageView ivPrev = dialogView.findViewById(R.id.ivPreviewNewSticker);
        EditText etEmoji = dialogView.findViewById(R.id.etStickerEmoji);
        activeAudioStatusView = dialogView.findViewById(R.id.tvAudioStatus);
        Button btnRecord = dialogView.findViewById(R.id.btnRecordAudio);
        Button btnPickAudio = dialogView.findViewById(R.id.btnPickAudioFile);

        File webpFile = new File(MediaProcessor.getPackDir(this, packId), pendingWebpFile);
        ivPrev.setImageBitmap(BitmapFactory.decodeFile(webpFile.getAbsolutePath()));

        btnRecord.setOnClickListener(v -> {
            if (!isRecording) {
                startRecordingOpus(btnRecord);
            } else {
                stopRecordingOpus(btnRecord);
            }
        });

        btnPickAudio.setOnClickListener(v -> pickAudioLauncher.launch(new String[]{"audio/ogg", "audio/opus", "audio/mp4", "audio/*"}));

        new AlertDialog.Builder(this)
                .setTitle("Configurar Sticker")
                .setView(dialogView)
                .setCancelable(false)
                .setPositiveButton("Guardar Sticker", (d, w) -> {
                    if (isRecording) stopRecordingOpus(btnRecord);
                    String emoji = etEmoji.getText().toString().trim();
                    dbHelper.addSticker(packId, pendingWebpFile, pendingSoundFile, emoji);
                    refreshPack();
                })
                .setNegativeButton("Cancelar", (d, w) -> {
                    if (isRecording) stopRecordingOpus(btnRecord);
                    webpFile.delete();
                })
                .show();
    }

    private void startRecordingOpus(Button btnRecord) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 101);
            return;
        }
        try {
            String recName = "rec_" + System.currentTimeMillis() + ".opus";
            File outFile = new File(MediaProcessor.getPackDir(this, packId), recName);
            mediaRecorder = MediaProcessor.startOpusRecording(outFile, (mr, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    stopRecordingOpus(btnRecord);
                    Toast.makeText(this, "Límite de 10 segundos alcanzado", Toast.LENGTH_SHORT).show();
                }
            });
            pendingSoundFile = recName;
            isRecording = true;
            btnRecord.setText("⏹️ Detener");
            if (activeAudioStatusView != null) {
                activeAudioStatusView.setText("Grabando en .opus (máx. 10s)...");
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error al grabar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecordingOpus(Button btnRecord) {
        try {
            if (mediaRecorder != null) {
                mediaRecorder.stop();
                mediaRecorder.release();
                mediaRecorder = null;
            }
        } catch (Exception ignored) {}
        isRecording = false;
        btnRecord.setText("🎙️ Grabar (.opus)");
        if (activeAudioStatusView != null && pendingSoundFile != null) {
            activeAudioStatusView.setText("Audio grabado: " + pendingSoundFile);
        }
    }

    private void showStickerOptionsDialog(StickerItem item) {
        String[] options = item.hasSound()
                ? new String[]{"🔊 Reproducir sonido", "🗑️ Eliminar sticker"}
                : new String[]{"🗑️ Eliminar sticker"};

        new AlertDialog.Builder(this)
                .setTitle("Opciones del sticker")
                .setItems(options, (dialog, which) -> {
                    if (item.hasSound() && which == 0) {
                        playStickerSound(item);
                    } else {
                        File img = new File(MediaProcessor.getPackDir(this, packId), item.imageFileName);
                        img.delete();
                        if (item.hasSound()) {
                            new File(MediaProcessor.getPackDir(this, packId), item.soundFileName).delete();
                        }
                        dbHelper.deleteSticker(item.id, packId);
                        refreshPack();
                    }
                })
                .show();
    }

    private void playStickerSound(StickerItem item) {
        try {
            File audioFile = new File(MediaProcessor.getPackDir(this, packId), item.soundFileName);
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(audioFile.getAbsolutePath());
            mp.prepare();
            mp.start();
            mp.setOnCompletionListener(MediaPlayer::release);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo reproducir el audio", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportPack() {
        if (currentPack.stickers.size() < 3) {
            Toast.makeText(this, "Agrega al menos 3 stickers para exportar a WhatsApp", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
        intent.putExtra("sticker_pack_id", currentPack.id);
        intent.putExtra("sticker_pack_authority", getPackageName() + ".stickercontentprovider");
        intent.putExtra("sticker_pack_name", currentPack.name);
        try {
            startActivityForResult(intent, 200);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "WhatsApp no está instalado", Toast.LENGTH_SHORT).show();
        }
    }
}