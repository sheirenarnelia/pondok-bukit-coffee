package com.sheirenarnelia.pondokbukitcoffee;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.List;

public class AdminOrderListActivity extends AppCompatActivity {

    private static final String TAG = "AdminOrders";

    private RecyclerView rvAdminOrders;
    private TextView tvEmptyAdmin;
    private ImageButton btnBackAdmin;
    private AdminOrderAdapter adapter;

    private FirebaseFirestore db;
    private ListenerRegistration orderListener;
    private boolean adminVerified = false;

    private final List<Order> orders = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_order_list);

        db = FirebaseFirestore.getInstance("default");

        rvAdminOrders = findViewById(R.id.rvAdminOrders);
        tvEmptyAdmin = findViewById(R.id.tvEmptyAdmin);
        btnBackAdmin = findViewById(R.id.btnBackAdmin);

        btnBackAdmin.setOnClickListener(v -> finish());

        rvAdminOrders.setLayoutManager(new LinearLayoutManager(this));

        adapter = new AdminOrderAdapter(
                orders, this::confirmStatusUpdate);

        rvAdminOrders.setAdapter(adapter);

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

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            // Allow fallback if navigated from AdminDashboardActivity after local admin login
            if (getIntent().getBooleanExtra("IS_ADMIN_SESSION", false)) {
                adminVerified = true;
                loadOrders();
            } else {
                Log.e(TAG, "No user signed in");
                showMessage("Please sign in with a Firebase admin account.");
            }
            return;
        }

        // Fast-path for the official admin email
        if ("admin@pondokbukit.com".equalsIgnoreCase(user.getEmail())) {
            adminVerified = true;
            loadOrders();
            return;
        }

        db.collection("users")
                .document(user.getUid())
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    if (isFinishing() ||
                            !getLifecycle().getCurrentState()
                                    .isAtLeast(Lifecycle.State.STARTED)) {
                        return;
                    }

                    FirebaseUser currentUser =
                            FirebaseAuth.getInstance().getCurrentUser();

                    if (currentUser == null ||
                            !currentUser.getUid().equals(user.getUid())) {

                        showMessage("Please sign in as admin.");
                        return;
                    }

                    String role = document.getString("role");

                    Log.d(TAG, "Admin profile exists: "
                            + document.exists());

                    if (document.exists() && "admin".equals(role)) {

                        adminVerified = true;

                        Log.d(TAG, "Admin verification successful");

                        loadOrders();

                    } else {

                        showMessage("Admin access required.");
                    }
                })
                .addOnFailureListener(e -> {

                    Log.e(TAG, "Admin check failed");

                    showMessage("Unable to verify admin access.");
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

                    orders.clear();

                    for (DocumentSnapshot document : snapshot) {

                        try {

                            Order order = document.toObject(Order.class);

                            if (order != null) {
                                order.setId(document.getId());
                                orders.add(order);
                            }

                        } catch (Exception e) {

                            // Avoid logging private customer information
                            Log.e(TAG, "Could not convert order document.");
                        }
                    }

                    // Sort orders from newest to oldest
                    orders.sort((a, b) -> {

                        if (a.getCreatedAt() == null)
                            return b.getCreatedAt() == null ? 0 : 1;

                        if (b.getCreatedAt() == null)
                            return -1;

                        return b.getCreatedAt()
                                .compareTo(a.getCreatedAt());
                    });

                    adapter.notifyDataSetChanged();

                    if (orders.isEmpty()) {

                        showMessage(snapshot.isEmpty()
                                ? "No orders yet"
                                : "Orders found but could not be read. Check Logcat (AdminOrders).");

                    } else {

                        tvEmptyAdmin.setVisibility(View.GONE);
                        rvAdminOrders.setVisibility(View.VISIBLE);
                    }
                });
    }

    // Confirm order status update
    private void confirmStatusUpdate(Order order) {

        if (!adminVerified) return;

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) return;

        String next = order.getNextStatus();

        if (next == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Update order status")
                .setMessage("Order #" + order.getShortId()
                        + ": " + order.getStatusLabel()
                        + " \u2192 " + labelOf(next) + "?")

                .setNegativeButton("Cancel", null)

                .setPositiveButton("Yes", (dialog, which) -> {

                    // Check admin access again before updating
                    FirebaseUser currentUser =
                            FirebaseAuth.getInstance().getCurrentUser();

                    if (!adminVerified ||
                            currentUser == null ||
                            !currentUser.getUid().equals(user.getUid())) {

                        Toast.makeText(
                                this,
                                "Admin access required.",
                                Toast.LENGTH_SHORT
                        ).show();

                        return;
                    }

                    db.collection("orders")
                            .document(order.getId())
                            .update("status", next)
                            .addOnSuccessListener(unused ->

                                    Toast.makeText(
                                            this,
                                            "Status updated to " + labelOf(next),
                                            Toast.LENGTH_SHORT
                                    ).show())

                            .addOnFailureListener(e ->

                                    Toast.makeText(
                                            this,
                                            "Update failed: " + e.getMessage(),
                                            Toast.LENGTH_LONG
                                    ).show());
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
}