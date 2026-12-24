package com.bookhighlighter.offline.ui;

import android.graphics.Bitmap;
import android.graphics.ColorMatrixColorFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bookhighlighter.offline.R;
import com.bookhighlighter.offline.engine.PdfPageEngine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class PdfPageAdapter extends RecyclerView.Adapter<PdfPageAdapter.PageViewHolder> {

    public interface PageListener {
        void onPageNoteClicked(int pageNumber);
    }

    private final PdfPageEngine engine;
    private final PageListener listener;
    private final Map<Integer, Float> aspectCache = new HashMap<>();
    private final Set<Integer> pagesWithNotes = new HashSet<>();

    private int pageCount = 0;
    private int renderWidthPx = 1080;
    private ColorMatrixColorFilter colorFilter = null;
    private float defaultAspectRatio = 1.414f;

    public PdfPageAdapter(PdfPageEngine engine, PageListener listener) {
        this.engine = engine;
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setDocument(int pageCount, int viewportWidthPx, Set<Integer> notedPages) {
        this.pageCount = Math.max(0, pageCount);
        this.renderWidthPx = Math.max(480, Math.min(1800, viewportWidthPx));
        this.aspectCache.clear();
        this.pagesWithNotes.clear();
        if (notedPages != null) {
            this.pagesWithNotes.addAll(notedPages);
        }
        if (this.pageCount > 0) {
            this.defaultAspectRatio = engine.getPageAspectRatio(0);
            this.aspectCache.put(0, this.defaultAspectRatio);
        }
        notifyDataSetChanged();
    }

    public void setPageNotePresence(int pageNumber, boolean hasNote) {
        boolean changed = hasNote ? pagesWithNotes.add(pageNumber) : pagesWithNotes.remove(pageNumber);
        if (changed) {
            int pos = pageNumber - 1;
            if (pos >= 0 && pos < pageCount) {
                notifyItemChanged(pos);
            }
        }
    }

    public void setColorFilter(ColorMatrixColorFilter filter) {
        this.colorFilter = filter;
        notifyDataSetChanged();
    }

    public void clear() {
        this.pageCount = 0;
        this.aspectCache.clear();
        this.pagesWithNotes.clear();
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getItemCount() {
        return pageCount;
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pdf_page, parent, false);
        return new PageViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        int pageNum = position + 1;
        holder.boundPosition = position;
        holder.tvPageBadge.setText(pageCount + " / " + pageNum);
        holder.tvPageNoteLabel.setText(pagesWithNotes.contains(pageNum) ? "ملاحظة" : "+ ملاحظة");
        holder.btnPageNote.setOnClickListener(v -> listener.onPageNoteClicked(pageNum));

        float ratio = aspectCache.containsKey(position) ? aspectCache.get(position) : defaultAspectRatio;
        int targetHeight = Math.max(240, Math.round(renderWidthPx * ratio));
        ViewGroup.LayoutParams lp = holder.ivPageImage.getLayoutParams();
        if (lp.height != targetHeight) {
            lp.height = targetHeight;
            holder.ivPageImage.setLayoutParams(lp);
        }

        holder.ivPageImage.setColorFilter(colorFilter);
        holder.layoutPageError.setVisibility(View.GONE);
        holder.btnRetryPage.setOnClickListener(v -> bindAndRender(holder, position));

        bindAndRender(holder, position);
    }

    private void bindAndRender(@NonNull PageViewHolder holder, int position) {
        Bitmap cached = engine.getCachedPage(position);
        if (cached != null) {
            applyBitmap(holder, position, cached);
            return;
        }

        holder.ivPageImage.setImageDrawable(null);
        holder.pbPageLoading.setVisibility(View.VISIBLE);
        holder.layoutPageError.setVisibility(View.GONE);

        engine.renderPageAsync(position, renderWidthPx, new PdfPageEngine.RenderCallback() {
            @Override
            public void onRendered(int pageIndex, Bitmap bitmap) {
                if (holder.boundPosition != pageIndex) {
                    return;
                }
                applyBitmap(holder, pageIndex, bitmap);
            }

            @Override
            public void onError(int pageIndex, String message) {
                if (holder.boundPosition != pageIndex) {
                    return;
                }
                holder.pbPageLoading.setVisibility(View.GONE);
                holder.layoutPageError.setVisibility(View.VISIBLE);
                holder.tvPageError.setText(message);
            }
        });
    }

    private void applyBitmap(@NonNull PageViewHolder holder, int position, @NonNull Bitmap bitmap) {
        holder.pbPageLoading.setVisibility(View.GONE);
        holder.layoutPageError.setVisibility(View.GONE);

        float realRatio = Math.max(0.4f, Math.min(3.0f, (float) bitmap.getHeight() / Math.max(1f, bitmap.getWidth())));
        Float prevRatio = aspectCache.put(position, realRatio);
        if (prevRatio == null || Math.abs(prevRatio - realRatio) > 0.03f) {
            int exactH = Math.max(240, Math.round(renderWidthPx * realRatio));
            ViewGroup.LayoutParams lp = holder.ivPageImage.getLayoutParams();
            if (Math.abs(lp.height - exactH) > 8) {
                lp.height = exactH;
                holder.ivPageImage.setLayoutParams(lp);
            }
        }
        holder.ivPageImage.setColorFilter(colorFilter);
        holder.ivPageImage.setImageBitmap(bitmap);
    }

    static class PageViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivPageImage;
        final ProgressBar pbPageLoading;
        final LinearLayout layoutPageError;
        final TextView tvPageError;
        final TextView btnRetryPage;
        final TextView tvPageBadge;
        final LinearLayout btnPageNote;
        final TextView tvPageNoteLabel;
        int boundPosition = -1;

        PageViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPageImage = itemView.findViewById(R.id.ivPageImage);
            pbPageLoading = itemView.findViewById(R.id.pbPageLoading);
            layoutPageError = itemView.findViewById(R.id.layoutPageError);
            tvPageError = itemView.findViewById(R.id.tvPageError);
            btnRetryPage = itemView.findViewById(R.id.btnRetryPage);
            tvPageBadge = itemView.findViewById(R.id.tvPageBadge);
            btnPageNote = itemView.findViewById(R.id.btnPageNote);
            tvPageNoteLabel = itemView.findViewById(R.id.tvPageNoteLabel);
        }
    }
}
