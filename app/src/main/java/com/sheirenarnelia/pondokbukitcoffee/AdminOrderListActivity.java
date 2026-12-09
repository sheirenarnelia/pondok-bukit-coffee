package com.sheirenarnelia.pondokbukitcoffee;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class AdminOrderListActivity extends AppCompatActivity {

    private static final String TAG = "AdminOrders";

    private RecyclerView rvAdminOrders;
    private TextView tvEmptyAdmin;
    private ImageButton btnBackAdmin;
    private EditText etSearchOrder;
    private ChipGroup chipGroupOrderStatus;
    private CheckBox cbSelectAllOrders;
    private View llBulkActions;
    private MaterialButton btnBulkReady, btnBulkComplete;
    private AdminOrderAdapter adapter;

    private FirebaseFirestore db;
    private ListenerRegistration orderListener;
    private boolean adminVerified = false;

    private final List<Order> allOrders = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();
    private String currentStatusFilter = "All";
    private String currentSearchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_order_list);

        db = FirebaseFirestore.getInstance("default");

        rvAdminOrders = findViewById(R.id.rvAdminOrders);
        tvEmptyAdmin = findViewById(R.id.tvEmptyAdmin);
        btnBackAdmin = findViewById(R.id.btnBackAdmin);
        etSearchOrder = findViewById(R.id.etSearchOrder);
        chipGroupOrderStatus = findViewById(R.id.chipGroupOrderStatus);
        cbSelectAllOrders = findViewById(R.id.cbSelectAllOrders);
        llBulkActions = findViewById(R.id.llBulkActions);
        btnBulkReady = findViewById(R.id.btnBulkReady);
        btnBulkComplete = findViewById(R.id.btnBulkComplete);

        btnBackAdmin.setOnClickListener(v -> finish());

        rvAdminOrders.setLayoutManager(new LinearLayoutManager(this));

        adapter = new AdminOrderAdapter(orders, this::confirmStatusUpdate);
        adapter.setOnOrderActionListener(new AdminOrderAdapter.OnOrderActionListener() {
            @Override
            public void onSelectionChanged(int selectedCount) {
                if (selectedCount <= 0) {
                    btnBulkReady.setVisibility(View.GONE);
                    btnBulkComplete.setVisibility(View.GONE);
                    return;
                }
                int processingCount = 0;
                int completableCount = 0;
                Set<String> selected = adapter.getSelectedIds();
                for (Order o : orders) {
                    if (o.getId() != null && selected.contains(o.getId())) {
                        if (Order.STATUS_DIPROSES.equals(o.getStatus())) {
                            processingCount++;
                            completableCount++;
                        } else if (Order.STATUS_SIAP.equals(o.getStatus())) {
                            completableCount++;
                        }
                    }
                }
                btnBulkReady.setVisibility(processingCount > 0 ? View.VISIBLE : View.GONE);
                btnBulkReady.setText("Mark Ready (" + processingCount + ")");
                btnBulkComplete.setVisibility(completableCount > 0 ? View.VISIBLE : View.GONE);
                btnBulkComplete.setText("Complete (" + completableCount + ")");
            }

            @Override
            public void onViewProof(Order order) {
                showPaymentProofDialog(order);
            }
        });

        rvAdminOrders.setAdapter(adapter);

        setupSearchAndFilters();
        setupBulkActions();

        showMessage("Loading orders...");
    }

    @Override
    protected void onStart() {
        super.onStart();
        verifyAdmin();
    }

    // Check Firebase admin account
    private void verifyAdmin() {

        adminVerified = false;
        showMessage("Loading orders...");

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        boolean hasAdminSession = getIntent().getBooleanExtra("IS_ADMIN_SESSION", false);
        boolean isOfficialAdmin = user != null && "admin@pondokbukit.com".equalsIgnoreCase(user.getEmail());

        // Fast-path: Navigated from AdminDashboardActivity or logged in as official admin
        if (hasAdminSession || isOfficialAdmin) {
            adminVerified = true;
            loadOrders();
            return;
        }

        if (user == null) {
            Log.e(TAG, "No user signed in");
            showMessage("Please sign in with a Firebase admin account.");
            return;
        }

        db.collection("users")
                .document(user.getUid())
                .get()
                .addOnSuccessListener(document -> {

                    if (isFinishing() ||
                            !getLifecycle().getCurrentState()
                                    .isAtLeast(Lifecycle.State.STARTED)) {
                        return;
                    }

                    String role = document.getString("role");

                    Log.d(TAG, "Admin profile exists: " + document.exists());

                    if (document.exists() && "admin".equalsIgnoreCase(role)) {
                        adminVerified = true;
                        Log.d(TAG, "Admin verification successful");
                        loadOrders();
                    } else {
                        showMessage("Admin access required.");
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Admin check failed: " + e.getMessage());
                    if (hasAdminSession) {
                        adminVerified = true;
                        loadOrders();
                    } else {
                        showMessage("Unable to verify admin access. Check Firestore rules.");
                    }
                });
    }

    // Read order data from Firebase
    private void loadOrders() {

        if (!adminVerified) return;

        if (orderListener != null) {
            orderListener.remove();
        }

        // Show loading state
        tvEmptyAdmin.setVisibility(android.view.View.VISIBLE);
        tvEmptyAdmin.setText("Loading orders...");
        rvAdminOrders.setVisibility(android.view.View.GONE);

        orderListener = db.collection("orders")
                .addSnapshotListener((snapshot, error) -> {

                    if (!adminVerified ||
                            !getLifecycle().getCurrentState()
                                    .isAtLeast(Lifecycle.State.STARTED)) {
                        return;
                    }

                    if (error != null) {

                        Log.e(TAG, "Order listener failed");

                        orders.clear();
                        adapter.notifyDataSetChanged();
                        if (error.getMessage() != null && error.getMessage().contains("PERMISSION_DENIED")) {
                            showMessage("Permission denied. Ask admin to set Firestore rules to allow read.");
                        } else {
                            showMessage("Failed to load orders: " + error.getMessage());
                        }
                        return;
                    }

                    if (snapshot == null) return;

                    Log.d(TAG, "Documents received: " + snapshot.size());

                    allOrders.clear();

                    for (DocumentSnapshot document : snapshot) {
                        Order order = null;
                        try {
                            order = document.toObject(Order.class);
                        } catch (Exception e) {
                            Log.w(TAG, "toObject failed for doc " + document.getId() + ", trying manual parse: " + e.getMessage());
                        }

                        if (order == null) {
                            try {
                                order = parseOrderManually(document);
                            } catch (Exception e) {
                                Log.e(TAG, "Manual parse failed for doc " + document.getId() + ": " + e.getMessage());
                            }
                        }

                        if (order != null) {
                            order.setId(document.getId());
                            allOrders.add(order);
                        }
                    }

                    // Sort orders from newest to oldest
                    allOrders.sort((a, b) -> {
                        if (a.getCreatedAt() == null)
                            return b.getCreatedAt() == null ? 0 : 1;
                        if (b.getCreatedAt() == null)
                            return -1;
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    });

                    applyOrderFilters();
                });
    }

    // Confirm order status update
    private void confirmStatusUpdate(Order order) {

        if (!adminVerified) return;

        if (order == null || order.getId() == null || order.getId().isEmpty()) {
            Log.e(TAG, "Cannot update status: Invalid order reference or ID is missing.");
            Toast.makeText(this, "Invalid order reference.", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        boolean hasAdminSession = getIntent().getBooleanExtra("IS_ADMIN_SESSION", false);

        if (user == null && !hasAdminSession) {
            Log.e(TAG, "Auth failure: Current user is null and no admin session flag during status update.");
            Toast.makeText(this, "Please sign in as admin.", Toast.LENGTH_SHORT).show();
            return;
        }

        String next = order.getNextStatus();
        if (next == null) {
            Toast.makeText(this, "Order is already completed.", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Update order status")
                .setMessage("Order #" + order.getShortId()
                        + ": " + order.getStatusLabel()
                        + " \u2192 " + labelOf(next) + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Yes", (dialog, which) -> {

                    FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                    if (!adminVerified || (currentUser == null && !hasAdminSession)) {
                        Log.e(TAG, "Authorization failure during update execution: adminVerified=" + adminVerified + ", user=" + currentUser);
                        Toast.makeText(
                                this,
                                "Admin access required.",
                                Toast.LENGTH_SHORT
                        ).show();
                        return;
                    }

                    Log.d(TAG, "Updating order " + order.getId() + " status from " + order.getStatus() + " to " + next);

                    db.collection("orders")
                            .document(order.getId())
                            .update("status", next)
                            .addOnSuccessListener(unused -> {
                                Log.d(TAG, "Order " + order.getId() + " status successfully updated to " + next);
                                Toast.makeText(
                                        this,
                                        "Status updated to " + labelOf(next),
                                        Toast.LENGTH_SHORT
                                ).show();
                            })
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Failed to update order status for ID " + order.getId() + ": " + e.getMessage(), e);
                                String errorMsg = e.getMessage() != null ? e.getMessage() : "Unknown error";
                                if (errorMsg.contains("PERMISSION_DENIED")) {
                                    Toast.makeText(this, "Update failed: Permission denied. Check Firestore rules.", Toast.LENGTH_LONG).show();
                                } else {
                                    Toast.makeText(this, "Update failed: " + errorMsg, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .show();
    }

    // Convert database status to English label
    private String labelOf(String status) {

        if (Order.STATUS_SIAP.equals(status))
            return "Ready";

        if (Order.STATUS_SELESAI.equals(status))
            return "Completed";

        return "Processing";
    }

    // Shows a message in the middle of the screen and hides the list
    private void showMessage(String message) {

        tvEmptyAdmin.setText(message);
        tvEmptyAdmin.setVisibility(View.VISIBLE);
        rvAdminOrders.setVisibility(View.GONE);
    }

    @Override
    protected void onStop() {
        super.onStop();

        adminVerified = false;

        if (orderListener != null) {
            orderListener.remove();
            orderListener = null;
        }

        orders.clear();
        adapter.notifyDataSetChanged();
    }

    @SuppressWarnings("unchecked")
    private Order parseOrderManually(DocumentSnapshot doc) {
        Order o = new Order();
        o.setId(doc.getId());
        o.setOrderCode(doc.getString("orderCode"));
        o.setUserId(doc.getString("userId"));
        o.setUserName(doc.getString("userName"));
        o.setOrderType(doc.getString("orderType"));
        o.setTableNumber(doc.getString("tableNumber"));
        o.setPickupName(doc.getString("pickupName"));
        o.setPaymentMethod(doc.getString("paymentMethod"));
        o.setPaymentProofBase64(doc.getString("paymentProofBase64"));
        o.setNote(doc.getString("note"));
        o.setStatus(doc.getString("status") != null ? doc.getString("status") : Order.STATUS_DIPROSES);

        Number totalNum = (Number) doc.get("total");
        o.setTotal(totalNum != null ? totalNum.doubleValue() : 0.0);

        Number subtotalNum = (Number) doc.get("subtotal");
        o.setSubtotal(subtotalNum != null ? subtotalNum.doubleValue() : 0.0);

        Number taxNum = (Number) doc.get("tax");
        o.setTax(taxNum != null ? taxNum.doubleValue() : 0.0);

        o.setCreatedAt(doc.getDate("createdAt"));

        Object itemsObj = doc.get("items");
        if (itemsObj instanceof List) {
            o.setItems((List<java.util.Map<String, Object>>) itemsObj);
        }
        return o;
    }

    private void setupSearchAndFilters() {
        etSearchOrder.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s.toString().trim().toLowerCase();
                applyOrderFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        chipGroupOrderStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipOrderProcessing) {
                currentStatusFilter = Order.STATUS_DIPROSES;
            } else if (id == R.id.chipOrderReady) {
                currentStatusFilter = Order.STATUS_SIAP;
            } else if (id == R.id.chipOrderCompleted) {
                currentStatusFilter = Order.STATUS_SELESAI;
            } else {
                currentStatusFilter = "All";
            }
            cbSelectAllOrders.setChecked(false);
            adapter.clearSelection();
            if (llBulkActions != null) {
                llBulkActions.setVisibility(Order.STATUS_SELESAI.equals(currentStatusFilter) ? View.GONE : View.VISIBLE);
            }
            applyOrderFilters();
        });
    }

    private void applyOrderFilters() {
        orders.clear();
        for (Order o : allOrders) {
            boolean matchesStatus = "All".equals(currentStatusFilter)
                    || currentStatusFilter.equalsIgnoreCase(o.getStatus());

            String shortId = o.getShortId() != null ? o.getShortId().toLowerCase() : "";
            String userName = o.getUserName() != null ? o.getUserName().toLowerCase() : "";
            boolean matchesSearch = currentSearchQuery.isEmpty()
                    || shortId.contains(currentSearchQuery)
                    || userName.contains(currentSearchQuery);

            if (matchesStatus && matchesSearch) {
                orders.add(o);
            }
        }
        adapter.notifyDataSetChanged();
        if (orders.isEmpty()) {
            showMessage(allOrders.isEmpty() ? "No orders yet" : "No matching orders found");
        } else {
            tvEmptyAdmin.setVisibility(View.GONE);
            rvAdminOrders.setVisibility(View.VISIBLE);
        }
    }

    private void setupBulkActions() {
        cbSelectAllOrders.setOnCheckedChangeListener((buttonView, isChecked) -> adapter.selectAll(isChecked));

        btnBulkReady.setOnClickListener(v -> bulkUpdateStatus(Order.STATUS_SIAP, "Ready"));
        btnBulkComplete.setOnClickListener(v -> bulkUpdateStatus(Order.STATUS_SELESAI, "Completed"));
    }

    private void bulkUpdateStatus(String targetStatus, String label) {
        if (!adminVerified) return;
        Set<String> selected = adapter.getSelectedIds();
        if (selected.isEmpty()) return;

        List<String> eligibleIds = new ArrayList<>();
        for (Order o : orders) {
            if (o.getId() != null && selected.contains(o.getId())) {
                if (Order.STATUS_SIAP.equals(targetStatus) && Order.STATUS_DIPROSES.equals(o.getStatus())) {
                    eligibleIds.add(o.getId());
                } else if (Order.STATUS_SELESAI.equals(targetStatus) && !Order.STATUS_SELESAI.equals(o.getStatus())) {
                    eligibleIds.add(o.getId());
                }
            }
        }
        if (eligibleIds.isEmpty()) return;

        new AlertDialog.Builder(this)
                .setTitle("Bulk Update Orders")
                .setMessage("Mark " + eligibleIds.size() + " selected order(s) as " + label + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Yes", (dialog, which) -> {
                    WriteBatch batch = db.batch();
                    for (String docId : eligibleIds) {
                        batch.update(db.collection("orders").document(docId), "status", targetStatus);
                    }
                    batch.commit()
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, eligibleIds.size() + " order(s) updated to " + label, Toast.LENGTH_SHORT).show();
                                cbSelectAllOrders.setChecked(false);
                                adapter.clearSelection();
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Bulk update failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .show();
    }

    private void showPaymentProofDialog(Order order) {
        String base64 = order.getPaymentProofBase64();
        if (base64 == null || base64.isEmpty()) {
            Toast.makeText(this, "No payment proof available.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bitmap);
            iv.setAdjustViewBounds(true);
            iv.setPadding(24, 24, 24, 24);

            new AlertDialog.Builder(this)
                    .setTitle("Payment Proof — #" + order.getShortId())
                    .setView(iv)
                    .setPositiveButton("Close", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "Failed to display payment proof.", Toast.LENGTH_SHORT).show();
        }
    }
}