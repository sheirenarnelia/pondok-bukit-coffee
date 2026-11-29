package com.sheirenarnelia.pondokbukitcoffee;

import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DetailMenuActivity extends AppCompatActivity {

    private ImageView ivDetailPhoto;
    private ImageButton btnBack;
    private TextView tvDetailName, tvDetailPrice, tvDetailDescription;
    private LinearLayout llTemperature;
    private RadioGroup rgTemperature, rgSelection;
    private RadioButton rbIced, rbHot, rbOption1, rbOption2;
    private TextView tvSelectionTitle, tvAddonsTitle;
    private CheckBox cbAddon1, cbAddon2, cbAddon3;
    private EditText etNotes;
    private TextView btnMinus, tvQuantity, btnPlus;
    private MaterialButton btnAddToCart;

    private MenuItem menuItem;
    private boolean isCoffee = false;
    private boolean isNonCoffee = false;
    private boolean isFood = false;

    private int quantity = 1;
    private long basePrice = 25000;
    private long sizeExtra = 0;
    private long addonsExtra = 0;
    private long totalPrice = 25000;

    private FirebaseFirestore db;
    private FirebaseAuth auth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail_menu);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        initViews();
        extractIntentData();
        setupDynamicForm();
        setupListeners();
        updatePriceDisplay();
    }

    private void initViews() {
        ivDetailPhoto = findViewById(R.id.ivDetailPhoto);
        btnBack = findViewById(R.id.btnBack);
        tvDetailName = findViewById(R.id.tvDetailName);
        tvDetailPrice = findViewById(R.id.tvDetailPrice);
        tvDetailDescription = findViewById(R.id.tvDetailDescription);

        llTemperature = findViewById(R.id.llTemperature);
        rgTemperature = findViewById(R.id.rgTemperature);
        rbIced = findViewById(R.id.rbIced);
        rbHot = findViewById(R.id.rbHot);

        tvSelectionTitle = findViewById(R.id.tvSelectionTitle);
        tvAddonsTitle = findViewById(R.id.tvAddonsTitle);
        rgSelection = findViewById(R.id.rgSelection);
        rbOption1 = findViewById(R.id.rbOption1);
        rbOption2 = findViewById(R.id.rbOption2);

        cbAddon1 = findViewById(R.id.cbAddon1);
        cbAddon2 = findViewById(R.id.cbAddon2);
        cbAddon3 = findViewById(R.id.cbAddon3);
        etNotes = findViewById(R.id.etNotes);

        btnMinus = findViewById(R.id.btnMinus);
        tvQuantity = findViewById(R.id.tvQuantity);
        btnPlus = findViewById(R.id.btnPlus);
        btnAddToCart = findViewById(R.id.btnAddToCart);

        btnBack.setOnClickListener(v -> finish());
    }

    private void extractIntentData() {
        if (getIntent() != null && getIntent().hasExtra("menu_item")) {
            menuItem = (MenuItem) getIntent().getSerializableExtra("menu_item");
            if (menuItem != null) {
                tvDetailName.setText(menuItem.getName());
                tvDetailDescription.setText(menuItem.getDescription());
                basePrice = menuItem.getPrice();

                String cat = menuItem.getCategory() != null ? menuItem.getCategory() : "Coffee";
                isCoffee = cat.equalsIgnoreCase("Coffee");
                isNonCoffee = cat.equalsIgnoreCase("Non-Coffee");
                isFood = !isCoffee && !isNonCoffee;

                Glide.with(this)
                        .load(menuItem.getImageUrl())
                        .placeholder(R.drawable.ic_launcher_background)
                        .error(R.drawable.ic_launcher_background)
                        .centerCrop()
                        .into(ivDetailPhoto);
            }
        }
    }

    private void setupDynamicForm() {
        if (isCoffee) {
            llTemperature.setVisibility(View.VISIBLE);
            rbIced.setChecked(true);

            tvSelectionTitle.setText("Cup Size");
            rbOption1.setText("Regular");
            rbOption2.setText("Large (+Rp 4.000)");

            tvAddonsTitle.setText("Coffee Add-ons");
            cbAddon1.setText("Extra Espresso Shot (+Rp 5.000)");
            cbAddon2.setText("Plant-based Oat Milk (+Rp 7.000)");
            cbAddon3.setVisibility(View.GONE);
            etNotes.setHint("e.g., Less sweet, less ice, normal sugar...");

        } else if (isNonCoffee) {
            llTemperature.setVisibility(View.VISIBLE);
            rbIced.setChecked(true);

            tvSelectionTitle.setText("Cup Size");
            rbOption1.setText("Regular");
            rbOption2.setText("Large (+Rp 4.000)");

            tvAddonsTitle.setText("Toppings");
            cbAddon1.setText("Cream Cheese (+Rp 5.000)");
            cbAddon2.setText("Chewy Boba (+Rp 4.000)");
            cbAddon3.setVisibility(View.VISIBLE);
            cbAddon3.setText("Sea Salt Cream (+Rp 5.000)");
            etNotes.setHint("e.g., Less ice, 50% sugar...");

        } else {
            llTemperature.setVisibility(View.GONE);
            tvSelectionTitle.setText("Portion & Spiciness");
            rbOption1.setText("Regular (Mild / Normal)");
            rbOption2.setText("Jumbo Portion (+Rp 4.000)");

            tvAddonsTitle.setText("Side Dishes & Add-ons");
            cbAddon1.setText("Extra Steamed Rice / Nasi (+Rp 5.000)");
            cbAddon2.setText("Extra Fried Egg / Telur (+Rp 5.000)");
            cbAddon3.setVisibility(View.VISIBLE);
            cbAddon3.setText("Iced Sweet Tea / Es Teh Manis (+Rp 5.000)");
            etNotes.setHint("e.g., Extra spicy, sauce separated, no onions...");
        }
    }

    private void setupListeners() {
        rgSelection.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbOption2) {
                sizeExtra = 4000;
            } else {
                sizeExtra = 0;
            }
            updatePriceDisplay();
        });

        cbAddon1.setOnCheckedChangeListener((buttonView, isChecked) -> calculateAddons());
        cbAddon2.setOnCheckedChangeListener((buttonView, isChecked) -> calculateAddons());
        cbAddon3.setOnCheckedChangeListener((buttonView, isChecked) -> calculateAddons());

        btnMinus.setOnClickListener(v -> {
            if (quantity > 1) {
                quantity--;
                tvQuantity.setText(String.valueOf(quantity));
                updatePriceDisplay();
            }
        });

        btnPlus.setOnClickListener(v -> {
            if (quantity < 50) {
                quantity++;
                tvQuantity.setText(String.valueOf(quantity));
                updatePriceDisplay();
            }
        });

        btnAddToCart.setOnClickListener(v -> saveItemToCart());
    }

    private void calculateAddons() {
        addonsExtra = 0;

        if (isCoffee) {
            if (cbAddon1.isChecked()) addonsExtra += 5000;
            if (cbAddon2.isChecked()) addonsExtra += 7000;
        } else if (isNonCoffee) {
            if (cbAddon1.isChecked()) addonsExtra += 5000;
            if (cbAddon2.isChecked()) addonsExtra += 4000;
            if (cbAddon3.isChecked()) addonsExtra += 5000;
        } else {
            if (cbAddon1.isChecked()) addonsExtra += 5000;
            if (cbAddon2.isChecked()) addonsExtra += 5000;
            if (cbAddon3.isChecked()) addonsExtra += 5000;
        }

        updatePriceDisplay();
    }

    private void updatePriceDisplay() {
        long unitPrice = basePrice + sizeExtra + addonsExtra;
        totalPrice = unitPrice * quantity;

        String formattedBasePrice = "Rp " + String.format(Locale.GERMAN, "%,d", basePrice);
        tvDetailPrice.setText(formattedBasePrice);

        String formattedTotal = "Rp " + String.format(Locale.GERMAN, "%,d", totalPrice);
        btnAddToCart.setText("Add to Cart • " + formattedTotal);
    }

    private void saveItemToCart() {
        String selectedOption = (rgSelection.getCheckedRadioButtonId() == R.id.rbOption2) ?
                (isFood ? "Jumbo" : "Large") : "Regular";

        String selectedTemperature = "N/A";
        if (isCoffee || isNonCoffee) {
            selectedTemperature = (rgTemperature.getCheckedRadioButtonId() == R.id.rbHot) ? "Hot" : "Iced";
        }

        List<String> toppingsList = new ArrayList<>();
        if (isCoffee) {
            if (cbAddon1.isChecked()) toppingsList.add("Extra Shot");
            if (cbAddon2.isChecked()) toppingsList.add("Oat Milk");
        } else if (isNonCoffee) {
            if (cbAddon1.isChecked()) toppingsList.add("Cream Cheese");
            if (cbAddon2.isChecked()) toppingsList.add("Boba");
            if (cbAddon3.isChecked()) toppingsList.add("Sea Salt Cream");
        } else {
            if (cbAddon1.isChecked()) toppingsList.add("Extra Nasi");
            if (cbAddon2.isChecked()) toppingsList.add("Extra Telur");
            if (cbAddon3.isChecked()) toppingsList.add("Es Teh Manis");
        }

        String notesInput = etNotes.getText().toString().trim();
        StringBuilder fullNotes = new StringBuilder();
        if (!selectedTemperature.equals("N/A")) {
            fullNotes.append("[").append(selectedTemperature).append("] ");
        }
        if (!notesInput.isEmpty() && !notesInput.equals("-")) {
            fullNotes.append(notesInput);
        }
        String finalNotes = fullNotes.length() > 0 ? fullNotes.toString().trim() : "-";

        int actualUnitPrice = (int) (basePrice + sizeExtra + addonsExtra);
        int baseParam = actualUnitPrice - ("Large".equalsIgnoreCase(selectedOption) ? 5000 : 0) - (toppingsList.size() * 5000);

        // 1. Simpan langsung ke CartManager (Keranjang lokal Sheiren langsung terisi!)
        CartItem cartItemObj = new CartItem(
                menuItem != null ? menuItem.getId() : "item",
                menuItem != null ? menuItem.getName() : "Item",
                selectedOption,
                toppingsList,
                finalNotes,
                baseParam,
                quantity
        );
        CartManager.getInstance().addItem(cartItemObj);

        // 2. Simpan juga ke Firestore cart sebagai backup secara background
        try {
            String userId = (auth.getCurrentUser() != null) ? auth.getCurrentUser().getUid() : "guest_user";
            Map<String, Object> cartItemMap = new HashMap<>();
            cartItemMap.put("menuId", menuItem != null ? menuItem.getId() : "item");
            cartItemMap.put("name", menuItem != null ? menuItem.getName() : "Item");
            cartItemMap.put("unitPrice", actualUnitPrice);
            cartItemMap.put("quantity", quantity);
            cartItemMap.put("totalPrice", (long) actualUnitPrice * quantity);
            cartItemMap.put("temperature", selectedTemperature);
            cartItemMap.put("optionSize", selectedOption);
            cartItemMap.put("addons", String.join(", ", toppingsList));
            cartItemMap.put("notes", finalNotes);
            cartItemMap.put("timestamp", System.currentTimeMillis());

            db.collection("users").document(userId)
                    .collection("cart")
                    .add(cartItemMap);
        } catch (Exception ignored) {}

        // 3. Tampilkan pesan sukses & langsung tutup kembali ke halaman menu
        Toast.makeText(this, "Added " + quantity + "x " + (menuItem != null ? menuItem.getName() : "Item") + " to cart!", Toast.LENGTH_SHORT).show();
        finish();
    }
}