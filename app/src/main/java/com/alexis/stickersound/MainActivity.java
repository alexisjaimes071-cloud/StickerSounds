package com.alexis.stickersound;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.alexis.stickersound.adapter.PackAdapter;
import com.alexis.stickersound.db.StickerDbHelper;
import com.alexis.stickersound.model.StickerPack;
import com.alexis.stickersound.util.MediaProcessor;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    private StickerDbHelper dbHelper;
    private RecyclerView rvPacks;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new StickerDbHelper(this);
        rvPacks = findViewById(R.id.rvPacks);
        tvEmpty = findViewById(R.id.tvEmptyPacks);
        rvPacks.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.fabNewPack).setOnClickListener(v -> showCreatePackDialog());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPacks();
    }

    private void loadPacks() {
        List<StickerPack> packs = dbHelper.getAllPacks();
        tvEmpty.setVisibility(packs.isEmpty() ? View.VISIBLE : View.GONE);

        PackAdapter adapter = new PackAdapter(this, packs, new PackAdapter.OnPackActionListener() {
            @Override
            public void onOpenPack(StickerPack pack) {
                Intent i = new Intent(MainActivity.this, PackDetailActivity.class);
                i.putExtra("pack_id", pack.id);
                startActivity(i);
            }

            @Override
            public void onExportPack(StickerPack pack) {
                exportToWhatsApp(pack);
            }
        });
        rvPacks.setAdapter(adapter);
    }

    private void showCreatePackDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 30, 50, 10);

        final EditText etName = new EditText(this);
        etName.setHint("Nombre del paquete (ej. Memes con Audio)");
        layout.addView(etName);

        final EditText etAuthor = new EditText(this);
        etAuthor.setHint("Autor (ej. Alexis)");
        layout.addView(etAuthor);

        new AlertDialog.Builder(this)
                .setTitle("Nuevo paquete de stickers")
                .setView(layout)
                .setPositiveButton("Crear", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String author = etAuthor.getText().toString().trim();
                    if (name.isEmpty()) name = "Mi Paquete";
                    if (author.isEmpty()) author = "Creador";

                    String packId = "pack_" + System.currentTimeMillis();
                    try {
                        MediaProcessor.createDefaultTrayIcon(this, packId);
                        dbHelper.createPack(new StickerPack(packId, name, author, "tray.png", 1));
                        loadPacks();
                    } catch (Exception e) {
                        Toast.makeText(this, "Error creando paquete: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void exportToWhatsApp(StickerPack pack) {
        if (pack.stickers.size() < 3) {
            Toast.makeText(this, "WhatsApp exige al menos 3 stickers por paquete", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
        intent.putExtra("sticker_pack_id", pack.id);
        intent.putExtra("sticker_pack_authority", getPackageName() + ".stickercontentprovider");
        intent.putExtra("sticker_pack_name", pack.name);

        try {
            startActivityForResult(intent, 200);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "WhatsApp no está instalado en este celular", Toast.LENGTH_SHORT).show();
        }
    }
}