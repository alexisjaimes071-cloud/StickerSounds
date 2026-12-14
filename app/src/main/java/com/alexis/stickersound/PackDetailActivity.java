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
    private Button activeSaveButton;
    private MediaRecorder mediaRecorder;
    private boolean isRecording = false;

    private final ActivityResultLauncher<Intent> whatsappExportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    Toast.makeText(this, "Paquete enviado a WhatsApp", Toast.LENGTH_SHORT).show();
                }
            });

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
                    if (activeAudioStatusView != null) {
                        activeAudioStatusView.setText("Convirtiendo audio (máx. 10s)...");
                    }
                    if (activeSaveButton != null) {
                        activeSaveButton.setEnabled(false);
                    }
                    new Thread(() -> {
                        try {
                            String convertedFile = MediaProcessor.importAndConvertAudio(this, packId, uri);
                            runOnUiThread(() -> {
                                pendingSoundFile = convertedFile;
                                File f = new File(MediaProcessor.getPackDir(this, packId), convertedFile);
                                if (activeAudioStatusView != null) {
                                    activeAudioStatusView.setText("Audio listo (" + (f.length() / 1024) + " KB)");
                                }
                                if (activeSaveButton != null) {
                                    activeSaveButton.setEnabled(true);
                                }
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                if (activeAudioStatusView != null) {
                                    activeAudioStatusView.setText("Error: no se pudo convertir el audio");
                                }
                                if (activeSaveButton != null) {
                                    activeSaveButton.setEnabled(true);
                                }
                                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                        }
                    }).start();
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

        btnPickAudio.setOnClickListener(v ->
                pickAudioLauncher.launch(new String[]{"audio/*"})
        );

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Configurar Sticker")
                .setView(dialogView)
                .setCancelable(false)
                .setPositiveButton("Guardar Sticker", (d, w) -> {
                    if (isRecording) stopRecordingOpus(btnRecord);
                    String emoji = etEmoji.getText().toString().trim();
                    dbHelper.addSticker(packId, pendingWebpFile, pendingSoundFile, emoji);
                    activeAudioStatusView = null;
                    activeSaveButton = null;
                    refreshPack();
                })
                .setNegativeButton("Cancelar", (d, w) -> {
                    if (isRecording) stopRecordingOpus(btnRecord);
                    webpFile.delete();
                    if (pendingSoundFile != null) {
                        new File(MediaProcessor.getPackDir(this, packId), pendingSoundFile).delete();
                    }
                    activeAudioStatusView = null;
                    activeSaveButton = null;
                })
                .create();

        dialog.show();
        activeSaveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
    }

    private void startRecordingOpus(Button btnRecord) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 101);
            return;
        }
        try {
            String recName = "rec_" + System.currentTimeMillis() + ".opus";
            File outFile = new File(MediaProcessor.getPackDir(this, packId), recName);
            mediaRecorder = MediaProcessor.startOpusRecording(this, outFile, (mr, what, extra) -> {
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
        } catch (Exception e) {
            if (pendingSoundFile != null) {
                new File(MediaProcessor.getPackDir(this, packId), pendingSoundFile).delete();
                pendingSoundFile = null;
            }
        }
        isRecording = false;
        btnRecord.setText("🎙️ Grabar (.opus)");

        if (pendingSoundFile != null) {
            File recFile = new File(MediaProcessor.getPackDir(this, packId), pendingSoundFile);
            if (!recFile.exists() || recFile.length() < 512) {
                recFile.delete();
                pendingSoundFile = null;
                if (activeAudioStatusView != null) {
                    activeAudioStatusView.setText("Audio vacío: cuelga llamadas antes de grabar");
                }
                return;
            }
            if (activeAudioStatusView != null) {
                activeAudioStatusView.setText("Audio listo (" + (recFile.length() / 1024) + " KB)");
            }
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

        File packDir = MediaProcessor.getPackDir(this, currentPack.id);
        File tray = new File(packDir, currentPack.trayImageFile);
        if (!tray.exists() || tray.length() == 0 || tray.length() > 50 * 1024) {
            Toast.makeText(this, "Error en el ícono tray.png del paquete", Toast.LENGTH_LONG).show();
            return;
        }

        for (StickerItem item : currentPack.stickers) {
            File img = new File(packDir, item.imageFileName);
            if (!img.exists() || img.length() == 0 || img.length() > 100 * 1024) {
                Toast.makeText(this, "Sticker inválido o mayor a 100 KB: " + item.imageFileName, Toast.LENGTH_LONG).show();
                return;
            }
            if (item.hasSound()) {
                File snd = new File(packDir, item.soundFileName);
                if (!snd.exists() || snd.length() == 0 || snd.length() > 1024 * 1024) {
                    Toast.makeText(this, "Audio vacío o dañado en un sticker; bórralo y agrégalo de nuevo", Toast.LENGTH_LONG).show();
                    return;
                }
            }
        }

        Intent intent = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
        intent.putExtra("sticker_pack_id", currentPack.id);
        intent.putExtra("sticker_pack_authority", getPackageName() + ".stickercontentprovider");
        intent.putExtra("sticker_pack_name", currentPack.name);
        try {
            whatsappExportLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "WhatsApp no está instalado", Toast.LENGTH_SHORT).show();
        }
    }
}