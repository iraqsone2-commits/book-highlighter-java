package com.bookhighlighter.offline.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bookhighlighter.offline.R;
import com.bookhighlighter.offline.data.DocumentEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RecentBooksAdapter extends RecyclerView.Adapter<RecentBooksAdapter.ViewHolder> {

    public interface Listener {
        void onBookClicked(DocumentEntity book);
        void onDeleteClicked(DocumentEntity book);
    }

    private final List<DocumentEntity> items = new ArrayList<>();
    private final Listener listener;

    public RecentBooksAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<DocumentEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recent_book, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentEntity doc = items.get(position);
        holder.tvBookFormat.setText(doc.type.toUpperCase(Locale.ROOT));
        holder.tvBookName.setText(doc.name);

        int pct = doc.pageCount > 0 ? Math.min(100, Math.round((doc.lastPage * 100f) / doc.pageCount)) : 0;
        String pagePart = doc.pageCount > 0
                ? String.format(Locale.ROOT, "ص %d / %d (%d%%)", doc.lastPage, doc.pageCount, pct)
                : String.format(Locale.ROOT, "ص %d", doc.lastPage);
        String timePart = formatDuration(doc.readingSeconds);
        holder.tvBookMeta.setText(pagePart + " · " + timePart);

        holder.itemView.setOnClickListener(v -> listener.onBookClicked(doc));
        holder.btnDeleteBook.setOnClickListener(v -> listener.onDeleteClicked(doc));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static String formatDuration(long seconds) {
        long sec = Math.max(0L, seconds);
        if (sec < 60L) {
            return sec + "ث";
        }
        long mins = sec / 60L;
        if (mins < 60L) {
            return mins + "د";
        }
        long hrs = mins / 60L;
        long remMins = mins % 60L;
        return remMins > 0 ? hrs + "س " + remMins + "د" : hrs + "س";
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvBookFormat;
        final TextView tvBookName;
        final TextView tvBookMeta;
        final ImageButton btnDeleteBook;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBookFormat = itemView.findViewById(R.id.tvBookFormat);
            tvBookName = itemView.findViewById(R.id.tvBookName);
            tvBookMeta = itemView.findViewById(R.id.tvBookMeta);
            btnDeleteBook = itemView.findViewById(R.id.btnDeleteBook);
        }
    }
}
