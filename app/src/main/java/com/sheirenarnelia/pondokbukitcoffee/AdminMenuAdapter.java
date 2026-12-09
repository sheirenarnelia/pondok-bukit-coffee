package com.sheirenarnelia.pondokbukitcoffee;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class AdminMenuAdapter extends
        RecyclerView.Adapter<AdminMenuAdapter.MenuViewHolder> {

    public interface MenuActionListener {
        void onEdit(MenuItem item);
        void onDelete(MenuItem item);
        void onToggleAvailability(MenuItem item, boolean isAvailable);
    }

    private final List<MenuItem> menuList;
    private final MenuActionListener listener;

    public AdminMenuAdapter(List<MenuItem> menuList,
                            MenuActionListener listener) {
        this.menuList = menuList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public MenuViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_menu,
                        parent, false);

        return new MenuViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull MenuViewHolder holder, int position) {

        MenuItem item = menuList.get(position);

        holder.tvName.setText(item.getName());
        holder.tvCategory.setText(item.getCategory());

        if (item.getDescription() != null && !item.getDescription().trim().isEmpty()) {
            holder.tvDescription.setVisibility(View.VISIBLE);
            holder.tvDescription.setText(item.getDescription());
        } else {
            holder.tvDescription.setVisibility(View.GONE);
        }

        String price = NumberFormat
                .getNumberInstance(new Locale("id", "ID"))
                .format(item.getPrice());

        holder.tvPrice.setText("Rp " + price);

        // 1. Remove listener first to avoid RecyclerView recycling toggle bug
        holder.switchAvailability.setOnCheckedChangeListener(null);

        // 2. Set checked state and visual appearance
        boolean available = item.isAvailable();
        holder.switchAvailability.setChecked(available);
        holder.switchAvailability.setText(available ? "Available" : "Sold out");
        holder.cardAdminMenu.setAlpha(available ? 1.0f : 0.5f);

        // 3. Re-attach listener after state is initialized
        holder.switchAvailability.setOnCheckedChangeListener((buttonView, isChecked) -> {
            holder.switchAvailability.setText(isChecked ? "Available" : "Sold out");
            holder.cardAdminMenu.setAlpha(isChecked ? 1.0f : 0.5f);
            item.setAvailable(isChecked);
            if (listener != null) {
                listener.onToggleAvailability(item, isChecked);
            }
        });

        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEdit(item);
        });

        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDelete(item);
        });
    }

    @Override
    public int getItemCount() {
        return menuList.size();
    }

    static class MenuViewHolder extends RecyclerView.ViewHolder {

        MaterialCardView cardAdminMenu;
        TextView tvName, tvCategory, tvPrice, tvDescription;
        SwitchMaterial switchAvailability;
        MaterialButton btnEdit, btnDelete;

        public MenuViewHolder(@NonNull View itemView) {
            super(itemView);

            cardAdminMenu = itemView.findViewById(R.id.cardAdminMenu);
            tvName = itemView.findViewById(R.id.tvAdminMenuName);
            tvCategory = itemView.findViewById(R.id.tvAdminMenuCategory);
            tvPrice = itemView.findViewById(R.id.tvAdminMenuPrice);
            tvDescription = itemView.findViewById(R.id.tvAdminMenuDescription);
            switchAvailability = itemView.findViewById(R.id.switchAvailability);
            btnEdit = itemView.findViewById(R.id.btnEditMenu);
            btnDelete = itemView.findViewById(R.id.btnDeleteMenu);
        }
    }
}
