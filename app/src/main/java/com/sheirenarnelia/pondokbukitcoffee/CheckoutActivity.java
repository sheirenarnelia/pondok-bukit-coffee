package com.sheirenarnelia.pondokbukitcoffee;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CheckoutActivity extends AppCompatActivity {

    private RadioGroup rgOrderType;
    private RadioButton rbDineIn, rbPickup;
    private TextInputLayout tilTableNumber, tilPickupName;
    private TextInputEditText etTableNumber, etPickupName, etOrderNotes;
    private CheckBox cbStraw, cbSeparateIce;
    private Spinner spPaymentMethod;
    private TextView tvCheckoutSubtotal, tvCheckoutTax, tvCheckoutTotal;
    private MaterialButton btnConfirmOrder;
    private ImageButton btnBackCheckout;

    private final NumberFormat currencyFormatter = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));
    private FirebaseFirestore db; // Tambahan inisialisasi Firebase

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);

        // Inisialisasi Firebase
        db = FirebaseFirestore.getInstance();

   
        rgOrderType = findViewById(R.id.rgOrderType);
        rbDineIn = findViewById(R.id.rbDineIn);
        rbPickup = findViewById(R.id.rbPickup);

        tilTableNumber = findViewById(R.id.tilTableNumber);
        tilPickupName = findViewById(R.id.tilPickupName);
        etTableNumber = findViewById(R.id.etTableNumber);
        etPickupName = findViewById(R.id.etPickupName);
        etOrderNotes = findViewById(R.id.etOrderNotes);

        cbStraw = findViewById(R.id.cbStraw);
        cbSeparateIce = findViewById(R.id.cbSeparateIce);
        spPaymentMethod = findViewById(R.id.spPaymentMethod);

        tvCheckoutSubtotal = findViewById(R.id.tvCheckoutSubtotal);
        tvCheckoutTax = findViewById(R.id.tvCheckoutTax);
        tvCheckoutTotal = findViewById(R.id.tvCheckoutTotal);

        btnConfirmOrder = findViewById(R.id.btnConfirmOrder);
        btnBackCheckout = findViewById(R.id.btnBackCheckout);

        // Setup Payment Spinner (Selection - Syarat Dosen #2c)
        setupPaymentSpinner();

        // Setup Dynamic Order Type toggle (RadioGroup - Syarat Dosen #2d)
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
                "QRIS / E-Wallet (GoPay, OVO, ShopeePay)",
                "Debit / Credit Card"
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
                tv.setTextColor(getResources().getColor(R.color.brand_espresso));
                tv.setTextSize(15f);
                tv.setPadding(24, 24, 24, 24);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spPaymentMethod.setAdapter(adapter);
    }

    private void setupOrderTypeListener() {
        rgOrderType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbDineIn) {
                tilTableNumber.setVisibility(View.VISIBLE);
                tilPickupName.setVisibility(View.GONE);
                tilPickupName.setError(null);
            } else if (checkedId == R.id.rbPickup) {
                tilTableNumber.setVisibility(View.GONE);
                tilPickupName.setVisibility(View.VISIBLE);
                tilTableNumber.setError(null);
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
        tilTableNumber.setError(null);
        tilPickupName.setError(null);

        boolean isDineIn = rbDineIn.isChecked();
        String orderDestination;

        if (isDineIn) {
            String tableNo = etTableNumber.getText() != null ? etTableNumber.getText().toString().trim() : "";
            if (TextUtils.isEmpty(tableNo)) {
                tilTableNumber.setError("Please enter your table number");
                tilTableNumber.requestFocus();
                return;
            }
            orderDestination = "Dine-in (" + tableNo + ")";
        } else {
            String pickupName = etPickupName.getText() != null ? etPickupName.getText().toString().trim() : "";
            if (TextUtils.isEmpty(pickupName)) {
                tilPickupName.setError("Please enter your name or phone number for pickup");
                tilPickupName.requestFocus();
                return;
            }
            orderDestination = "Pickup for " + pickupName;
        }

        String selectedPayment = spPaymentMethod.getSelectedItem().toString();
        CartManager cm = CartManager.getInstance();
        int totalAmount = cm.getTotalPrice();

        // -------------------------------------------------------------
        // SATU-SATUNYA PENAMBAHAN: Simpan ke Firestore untuk Orang 3
        // -------------------------------------------------------------
        Map<String, Object> orderData = new HashMap<>();
        orderData.put("orderType", isDineIn ? "Dine-in" : "Takeaway");
        orderData.put("orderDestination", orderDestination);
        orderData.put("paymentMethod", selectedPayment);
        orderData.put("subtotal", cm.getSubtotal());
        orderData.put("tax", cm.getTax());
        orderData.put("totalAmount", totalAmount);
        orderData.put("status", "Diproses"); // Status default agar Orang 3 bisa update
        orderData.put("timestamp", System.currentTimeMillis());

        List<Map<String, Object>> itemsList = new ArrayList<>();
        for (CartItem item : cm.getCartItems()) {
            Map<String, Object> itemMap = new HashMap<>();
            itemMap.put("name", item.getName());
            itemMap.put("quantity", item.getQuantity());
            itemMap.put("unitPrice", item.getUnitPrice());
            itemMap.put("subtotal", item.getSubtotal());
            itemMap.put("size", item.getSize());
            itemMap.put("toppings", item.getToppings());
            itemMap.put("notes", item.getNotes());
            itemsList.add(itemMap);
        }
        orderData.put("items", itemsList);

        String specialNotes = etOrderNotes.getText() != null ? etOrderNotes.getText().toString().trim() : "";
        orderData.put("orderNotes", specialNotes.isEmpty() ? "-" : specialNotes);
        orderData.put("needStraw", cbStraw.isChecked());
        orderData.put("separateIce", cbSeparateIce.isChecked());

        // 2. Kirim pesanan ke koleksi orders di Firebase
        db.collection("orders").add(orderData);

        // 3. Tampilkan Toast dalam bahasa Inggris
        Toast.makeText(this, "Order submitted to barista!", Toast.LENGTH_SHORT).show();

        // 4. Pop-up dialog sukses resmi dalam bahasa Inggris
        new AlertDialog.Builder(CheckoutActivity.this)
                .setTitle("Order Placed Successfully! ☕")
                .setMessage("Thank you for ordering at Pondok Bukit Coffee!\n\n" +
                        "• Order Destination: " + orderDestination + "\n" +
                        "• Payment: " + selectedPayment + "\n" +
                        "• Total Amount: " + currencyFormatter.format(totalAmount) + "\n\n" +
                        "Your order has been sent to the barista and is being prepared.\nPlease wait a moment.")
                .setPositiveButton("Back to Home", (dialog, which) -> {
                    // Bersihkan keranjang (halaman order kembali bersih)
                    CartManager.getInstance().clearCart();
                    // Otomatis kembali ke Beranda (MainActivity)
                    Intent intent = new Intent(CheckoutActivity.this, MainActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(intent);
                    finish();
                })
                .setCancelable(false)
                .show();
    }
}