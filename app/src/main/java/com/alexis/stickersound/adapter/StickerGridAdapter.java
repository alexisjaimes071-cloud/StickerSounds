package com.alexis.stickersound.adapter;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.alexis.stickersound.R;
import com.alexis.stickersound.model.StickerItem;
import com.alexis.stickersound.util.MediaProcessor;

import java.io.File;
import java.util.List;

public class StickerGridAdapter extends RecyclerView.Adapter<StickerGridAdapter.StickerViewHolder> {

    public interface OnStickerClickListener {
        void onAddNewSticker();
        void onStickerClick(StickerItem item);
    }

    private final Context context;
    private final String packId;
    private final List<StickerItem> stickers;
    private final OnStickerClickListener listener;

    public StickerGridAdapter(Context context, String packId, List<StickerItem> stickers, OnStickerClickListener listener) {
        this.context = context;
        this.packId = packId;
        this.stickers = stickers;
        this.listener = listener;
    }

    @NonNull
    @Override
    public StickerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(context).inflate(R.layout.item_sticker, parent, false);
        return new StickerViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull StickerViewHolder h, int position) {
        // Si hay menos de 30 stickers, la última celda es el botón "+"
        if (position == stickers.size()) {
            h.ivThumb.setVisibility(View.GONE);
            h.tvSound.setVisibility(View.GONE);
            h.tvAdd.setVisibility(View.VISIBLE);
            h.itemView.setOnClickListener(v -> listener.onAddNewSticker());
            return;
        }

        StickerItem item = stickers.get(position);
        h.tvAdd.setVisibility(View.GONE);
        h.ivThumb.setVisibility(View.VISIBLE);

        File imgFile = new File(MediaProcessor.getPackDir(context, packId), item.imageFileName);
        h.ivThumb.setImageBitmap(BitmapFactory.decodeFile(imgFile.getAbsolutePath()));
        h.tvSound.setVisibility(item.hasSound() ? View.VISIBLE : View.GONE);

        h.itemView.setOnClickListener(v -> listener.onStickerClick(item));
    }

    @Override
    public int getItemCount() {
        return stickers.size() < 30 ? stickers.size() + 1 : 30;
    }

    static class StickerViewHolder extends RecyclerView.ViewHolder {
        ImageView ivThumb;
        TextView tvSound, tvAdd;

        StickerViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumb = itemView.findViewById(R.id.ivStickerThumb);
            tvSound = itemView.findViewById(R.id.tvSoundBadge);
            tvAdd = itemView.findViewById(R.id.tvAddSlot);
        }
    }
}