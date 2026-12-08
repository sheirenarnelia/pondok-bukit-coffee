package com.sheirenarnelia.pondokbukitcoffee;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class CheckoutActivity extends AppCompatActivity {

    private RadioGroup rgOrderType;
    private RadioButton rbDineIn, rbPickup;
    private TextInputLayout tilCustomerName;
    private TextInputEditText etCustomerName, etOrderNotes;
    private LinearLayout llTakeawayPreferences, llCashView, llQrisView;
    private CheckBox cbCutlery;
    private Spinner spPaymentMethod;
    private TextView tvCheckoutSubtotal, tvCheckoutTax, tvCheckoutTotal;
    private MaterialButton btnConfirmOrder, btnUploadProof;
    private ImageButton btnBackCheckout;
    private TextView tvProofStatus;
    private ImageView ivProofPreview;
    private String paymentProofBase64 = "";

    private final ActivityResultLauncher<String> pickProofLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    processSelectedProof(uri);
                }
            });

    private final NumberFormat currencyFormatter = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));
    private FirebaseFirestore db; // Tambahan inisialisasi Firebase

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);

        // Inisialisasi Firebase
        db = FirebaseFirestore.getInstance("default");

   
        rgOrderType = findViewById(R.id.rgOrderType);
        rbDineIn = findViewById(R.id.rbDineIn);
        rbPickup = findViewById(R.id.rbPickup);

        tilCustomerName = findViewById(R.id.tilCustomerName);
        etCustomerName = findViewById(R.id.etCustomerName);
        etOrderNotes = findViewById(R.id.etOrderNotes);

        llTakeawayPreferences = findViewById(R.id.llTakeawayPreferences);
        llCashView = findViewById(R.id.llCashView);
        llQrisView = findViewById(R.id.llQrisView);
        cbCutlery = findViewById(R.id.cbCutlery);
        spPaymentMethod = findViewById(R.id.spPaymentMethod);

        tvCheckoutSubtotal = findViewById(R.id.tvCheckoutSubtotal);
        tvCheckoutTax = findViewById(R.id.tvCheckoutTax);
        tvCheckoutTotal = findViewById(R.id.tvCheckoutTotal);

        btnConfirmOrder = findViewById(R.id.btnConfirmOrder);
        btnBackCheckout = findViewById(R.id.btnBackCheckout);
        btnUploadProof = findViewById(R.id.btnUploadProof);
        tvProofStatus = findViewById(R.id.tvProofStatus);
        ivProofPreview = findViewById(R.id.ivProofPreview);

        btnUploadProof.setOnClickListener(v -> pickProofLauncher.launch("image/*"));

        // Setup 2 Payment Options (Cash vs QRIS)
        setupPaymentSpinner();

        // Setup Dynamic Order Type toggle (Dine-in vs Takeaway)
        setupOrderTypeListener();

        // Populate Price Summary
        populateSummary();

        // Back Button
        btnBackCheckout.setOnClickListener(v -> finish());

        // Confirm Order Action
        btnConfirmOrder.setOnClickListener(v -> handlePlaceOrder());
    }

    private void setupPaymentSpinner() {
        String[] paymentOptions = {
                "Pay at Cashier (Cash)",
                "QRIS / Instant E-Wallet"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, paymentOptions) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                TextView tv = view.findViewById(android.R.id.text1);
                tv.setTextColor(getResources().getColor(R.color.brand_espresso));
                tv.setTextSize(15f);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView tv = view.findViewById(android.R.id.text1);
                tv.setBackgroundColor(getResources().getColor(R.color.brand_surface));
                tv.setTextColor(getResources().getColor(R.color.brand_espresso));
                tv.setTextSize(15f);
                tv.setPadding(24, 24, 24, 24);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spPaymentMethod.setAdapter(adapter);

        // Toggle between Cash message and QRIS view
        spPaymentMethod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    // Cash selected
                    llCashView.setVisibility(View.VISIBLE);
                    llQrisView.setVisibility(View.GONE);
                } else {
                    // QRIS selected
                    llCashView.setVisibility(View.GONE);
                    llQrisView.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupOrderTypeListener() {
        rgOrderType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbDineIn) {
                // Dine-in: hide cutlery preferences
                llTakeawayPreferences.setVisibility(View.GONE);
            } else if (checkedId == R.id.rbPickup) {
                // Takeaway: show cutlery preferences
                llTakeawayPreferences.setVisibility(View.VISIBLE);
            }
        });
    }

    private void populateSummary() {
        CartManager cm = CartManager.getInstance();
        tvCheckoutSubtotal.setText(currencyFormatter.format(cm.getSubtotal()));
        tvCheckoutTax.setText(currencyFormatter.format(cm.getTax()));
        tvCheckoutTotal.setText(currencyFormatter.format(cm.getTotalPrice()));
    }

    private void handlePlaceOrder() {
        tilCustomerName.setError(null);

        String customerName = etCustomerName.getText() != null ? etCustomerName.getText().toString().trim() : "";
        if (TextUtils.isEmpty(customerName)) {
            tilCustomerName.setError("Order name is required");
            tilCustomerName.requestFocus();
            return;
        }

        boolean isDineIn = rbDineIn.isChecked();
        String orderType = isDineIn ? "Dine-in" : "Pickup";
        String orderTypeDisplay = isDineIn ? "Dine-in" : "Takeaway / Pickup";
        String selectedPayment = spPaymentMethod.getSelectedItem().toString();
        boolean isQris = spPaymentMethod.getSelectedItemPosition() == 1;

        if (isQris && TextUtils.isEmpty(paymentProofBase64)) {
            Toast.makeText(this, "Please upload your QRIS / transfer payment proof first.", Toast.LENGTH_SHORT).show();
            btnUploadProof.requestFocus();
            return;
        }

        CartManager cm = CartManager.getInstance();
        int totalAmount = cm.getTotalPrice();
        String orderCode = "ORD-" + (1000 + new Random().nextInt(9000));

        String notes = etOrderNotes.getText() != null ? etOrderNotes.getText().toString().trim() : "";
        String fullNote = notes;
        if (!isDineIn && cbCutlery.isChecked()) {
            fullNote = notes.isEmpty() ? "Need disposable cutlery & paper carry bag"
                    : notes + " (Need disposable cutlery & paper carry bag)";
        }

        // Save order to Cloud Firestore using Order.java schema (for AdminOrderList & OrderHistory)
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        String userId = currentUser != null ? currentUser.getUid() : "guest_user";

        Map<String, Object> orderData = new HashMap<>();
        orderData.put("orderCode", orderCode);
        orderData.put("userId", userId);
        orderData.put("userName", customerName);
        orderData.put("orderType", orderType);
        orderData.put("pickupName", customerName);
        orderData.put("paymentMethod", selectedPayment);
        if (isQris && !TextUtils.isEmpty(paymentProofBase64)) {
            orderData.put("paymentProofBase64", paymentProofBase64);
        }
        orderData.put("note", fullNote);
        orderData.put("status", Order.STATUS_DIPROSES);
        orderData.put("total", (double) totalAmount);
        orderData.put("subtotal", (double) cm.getSubtotal());
        orderData.put("tax", (double) cm.getTax());
        orderData.put("createdAt", new Date());

        List<Map<String, Object>> itemsList = new ArrayList<>();
        for (CartItem item : cm.getCartItems()) {
            Map<String, Object> itemMap = new HashMap<>();
            itemMap.put("name", item.getName());
            itemMap.put("quantity", item.getQuantity());
            itemMap.put("size", item.getSize());
            itemMap.put("price", (double) item.getUnitPrice());
            itemMap.put("toppings", item.getToppings());
            itemMap.put("notes", item.getNotes());
            itemsList.add(itemMap);
        }
        orderData.put("items", itemsList);

        // Save order to Cloud Firestore (non-blocking)
        FirebaseFirestore.getInstance("default").collection("orders").add(orderData)
                .addOnSuccessListener(docRef -> {
                    android.util.Log.d("Checkout", "Order saved successfully with ID: " + docRef.getId());
                })
                .addOnFailureListener(e -> {
                    android.util.Log.e("Checkout", "Failed to save order to Firestore: " + e.getMessage());
                });

        // Inflate elegant custom order success dialog
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_order_success, null);
        TextView tvSuccessOrderId = dialogView.findViewById(R.id.tvSuccessOrderId);
        TextView tvSuccessCustomer = dialogView.findViewById(R.id.tvSuccessCustomer);
        TextView tvSuccessType = dialogView.findViewById(R.id.tvSuccessType);
        TextView tvSuccessPayment = dialogView.findViewById(R.id.tvSuccessPayment);
        TextView tvSuccessTotal = dialogView.findViewById(R.id.tvSuccessTotal);
        MaterialButton btnSuccessBackMenu = dialogView.findViewById(R.id.btnSuccessBackMenu);
        MaterialButton btnSuccessViewHistory = dialogView.findViewById(R.id.btnSuccessViewHistory);

        tvSuccessOrderId.setText(orderCode);
        tvSuccessCustomer.setText(customerName);
        tvSuccessType.setText(orderTypeDisplay);
        tvSuccessPayment.setText(selectedPayment);
        tvSuccessTotal.setText(currencyFormatter.format(totalAmount));

        AlertDialog successDialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(false)
                .create();

        if (successDialog.getWindow() != null) {
            successDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        btnSuccessBackMenu.setOnClickListener(v -> {
            CartManager.getInstance().clearCart();
            Intent intent = new Intent(CheckoutActivity.this, MenuListActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            successDialog.dismiss();
            finish();
        });

        btnSuccessViewHistory.setOnClickListener(v -> {
            CartManager.getInstance().clearCart();
            Intent intent = new Intent(CheckoutActivity.this, OrderHistoryActivity.class);
            startActivity(intent);
            successDialog.dismiss();
            finish();
        });

        successDialog.show();
    }

    private void processSelectedProof(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            Bitmap original = BitmapFactory.decodeStream(inputStream);
            if (inputStream != null) inputStream.close();
            if (original == null) {
                Toast.makeText(this, "Could not read selected image.", Toast.LENGTH_SHORT).show();
                return;
            }

            // Resize to max 600px width/height to keep Firestore document lightweight
            int maxDim = 600;
            int w = original.getWidth();
            int h = original.getHeight();
            float scale = Math.min((float) maxDim / w, (float) maxDim / h);
            Bitmap resized = scale < 1f
                    ? Bitmap.createScaledBitmap(original, Math.round(w * scale), Math.round(h * scale), true)
                    : original;

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            resized.compress(Bitmap.CompressFormat.JPEG, 70, baos);
            paymentProofBase64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);

            ivProofPreview.setImageBitmap(resized);
            ivProofPreview.setVisibility(View.VISIBLE);
            tvProofStatus.setText("Payment proof attached");
            tvProofStatus.setTextColor(getResources().getColor(R.color.status_siap));
            btnUploadProof.setText("Change Payment Proof");
        } catch (Exception e) {
            Toast.makeText(this, "Failed to process image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}