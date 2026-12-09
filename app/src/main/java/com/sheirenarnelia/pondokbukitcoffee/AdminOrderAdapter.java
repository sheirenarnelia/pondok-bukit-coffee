package com.sheirenarnelia.pondokbukitcoffee;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AdminOrderAdapter extends RecyclerView.Adapter<AdminOrderAdapter.OrderViewHolder> {

    public interface OnStatusClickListener {
        void onUpdateStatus(Order order);
    }

    public interface OnOrderActionListener {
        void onSelectionChanged(int selectedCount);
        void onViewProof(Order order);
    }

    private final List<Order> orderList;
    private final OnStatusClickListener listener;
    private OnOrderActionListener actionListener;
    private final Set<String> selectedIds = new HashSet<>();

    public AdminOrderAdapter(List<Order> orderList, OnStatusClickListener listener) {
        this.orderList = orderList;
        this.listener = listener;
    }

    public void setOnOrderActionListener(OnOrderActionListener actionListener) {
        this.actionListener = actionListener;
    }

    public Set<String> getSelectedIds() {
        return selectedIds;
    }

    public void selectAll(boolean select) {
        selectedIds.clear();
        if (select) {
            for (Order o : orderList) {
                if (o.getId() != null && !Order.STATUS_SELESAI.equals(o.getStatus())) {
                    selectedIds.add(o.getId());
                }
            }
        }
        notifyDataSetChanged();
        if (actionListener != null) {
            actionListener.onSelectionChanged(selectedIds.size());
        }
    }

    public void clearSelection() {
        selectedIds.clear();
        notifyDataSetChanged();
        if (actionListener != null) {
            actionListener.onSelectionChanged(0);
        }
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_order, parent, false);
        return new OrderViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder h, int position) {
        Order o = orderList.get(position);

        h.tvOrderId.setText("Order #" + o.getShortId());
        h.tvDate.setText(o.getFormattedDate());
        h.tvCustomer.setText("Customer: " + (o.getUserName() == null ? "-" : o.getUserName()));
        h.tvType.setText(o.getOrderInfo());
        h.tvItems.setText(o.getItemsSummary());
        h.tvTotal.setText(Order.formatRupiah(o.getTotal()));

        if (o.getNote() != null && !o.getNote().isEmpty()) {
            h.tvNote.setVisibility(View.VISIBLE);
            h.tvNote.setText("Note: " + o.getNote());
        } else {
            h.tvNote.setVisibility(View.GONE);
        }

        h.tvStatus.setText(o.getStatusLabel());
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(40f);
        bg.setColor(Order.statusColor(o.getStatus()));
        h.tvStatus.setBackground(bg);

        // Checkbox selection for bulk actions (only for non-completed orders)
        boolean isCompleted = Order.STATUS_SELESAI.equals(o.getStatus());
        h.cbSelectOrder.setOnCheckedChangeListener(null);
        if (isCompleted) {
            h.cbSelectOrder.setVisibility(View.GONE);
            h.cbSelectOrder.setChecked(false);
        } else {
            h.cbSelectOrder.setVisibility(View.VISIBLE);
            h.cbSelectOrder.setChecked(o.getId() != null && selectedIds.contains(o.getId()));
            h.cbSelectOrder.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (o.getId() == null) return;
                if (isChecked) {
                    selectedIds.add(o.getId());
                } else {
                    selectedIds.remove(o.getId());
                }
                if (actionListener != null) {
                    actionListener.onSelectionChanged(selectedIds.size());
                }
            });
        }

        // Payment info & View Proof button
        String payMethod = o.getPaymentMethod() != null ? o.getPaymentMethod() : "Cash";
        boolean hasProof = o.getPaymentProofBase64() != null && !o.getPaymentProofBase64().isEmpty();
        h.tvPaymentInfo.setText("Payment: " + payMethod + (hasProof ? " (Proof Attached)" : ""));
        if (hasProof) {
            h.btnViewProof.setVisibility(View.VISIBLE);
            h.btnViewProof.setOnClickListener(v -> {
                if (actionListener != null) actionListener.onViewProof(o);
            });
        } else {
            h.btnViewProof.setVisibility(View.GONE);
        }

        String action = o.getNextActionLabel();
        if (action != null) {
            h.btnUpdateStatus.setVisibility(View.VISIBLE);
            h.btnUpdateStatus.setText(action);
            h.btnUpdateStatus.setEnabled(true);
            h.btnUpdateStatus.setOnClickListener(v -> {
                h.btnUpdateStatus.setEnabled(false);
                if (listener != null) listener.onUpdateStatus(o);
                v.postDelayed(() -> h.btnUpdateStatus.setEnabled(true), 1500);
            });
        } else {
            h.btnUpdateStatus.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return orderList.size();
    }

    static class OrderViewHolder extends RecyclerView.ViewHolder {
        TextView tvOrderId, tvStatus, tvDate, tvCustomer, tvType, tvItems, tvNote, tvTotal, tvPaymentInfo;
        Button btnUpdateStatus;
        MaterialButton btnViewProof;
        CheckBox cbSelectOrder;

        public OrderViewHolder(@NonNull View itemView) {
            super(itemView);
            cbSelectOrder = itemView.findViewById(R.id.cbSelectOrder);
            tvOrderId = itemView.findViewById(R.id.tvOrderId);
            tvStatus = itemView.findViewById(R.id.tvStatus);
            tvDate = itemView.findViewById(R.id.tvDate);
            tvCustomer = itemView.findViewById(R.id.tvCustomer);
            tvType = itemView.findViewById(R.id.tvType);
            tvItems = itemView.findViewById(R.id.tvItems);
            tvNote = itemView.findViewById(R.id.tvNote);
            tvTotal = itemView.findViewById(R.id.tvTotal);
            tvPaymentInfo = itemView.findViewById(R.id.tvPaymentInfo);
            btnViewProof = itemView.findViewById(R.id.btnViewProof);
            btnUpdateStatus = itemView.findViewById(R.id.btnUpdateStatus);
        }
    }
}