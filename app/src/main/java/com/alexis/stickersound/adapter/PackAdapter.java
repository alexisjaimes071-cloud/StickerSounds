package com.alexis.stickersound.adapter;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.alexis.stickersound.R;
import com.alexis.stickersound.model.StickerPack;
import com.alexis.stickersound.util.MediaProcessor;

import java.io.File;
import java.util.List;

public class PackAdapter extends RecyclerView.Adapter<PackAdapter.PackViewHolder> {

    public interface OnPackActionListener {
        void onOpenPack(StickerPack pack);
        void onExportPack(StickerPack pack);
    }

    private final Context context;
    private final List<StickerPack> packs;
    private final OnPackActionListener listener;

    public PackAdapter(Context context, List<StickerPack> packs, OnPackActionListener listener) {
        this.context = context;
        this.packs = packs;
        this.listener = listener;
    }

    @NonNull
    @Override
    public PackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(context).inflate(R.layout.item_pack, parent, false);
        return new PackViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PackViewHolder h, int position) {
        StickerPack pack = packs.get(position);
        h.tvName.setText(pack.name);
        h.tvMeta.setText(pack.publisher + " • " + pack.stickers.size() + " / 30 stickers");

        ImageView[] previews = {h.iv1, h.iv2, h.iv3, h.iv4};
        File packDir = MediaProcessor.getPackDir(context, pack.id);

        for (int i = 0; i < 4; i++) {
            if (i < pack.stickers.size()) {
                File imgFile = new File(packDir, pack.stickers.get(i).imageFileName);
                previews[i].setImageBitmap(BitmapFactory.decodeFile(imgFile.getAbsolutePath()));
            } else {
                previews[i].setImageDrawable(null);
            }
        }

        h.itemView.setOnClickListener(v -> listener.onOpenPack(pack));
        h.btnWhatsApp.setOnClickListener(v -> listener.onExportPack(pack));
    }

    @Override
    public int getItemCount() {
        return packs.size();
    }

    static class PackViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvMeta;
        Button btnWhatsApp;
        ImageView iv1, iv2, iv3, iv4;

        PackViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvPackName);
            tvMeta = itemView.findViewById(R.id.tvPackMeta);
            btnWhatsApp = itemView.findViewById(R.id.btnAddWhatsApp);
            iv1 = itemView.findViewById(R.id.ivPrev1);
            iv2 = itemView.findViewById(R.id.ivPrev2);
            iv3 = itemView.findViewById(R.id.ivPrev3);
            iv4 = itemView.findViewById(R.id.ivPrev4);
        }
    }
}