package com.sheirenarnelia.pondokbukitcoffee;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class AdminMenuActivity extends AppCompatActivity {

    private RecyclerView rvAdminMenu;
    private TextView tvEmptyMenu;
    private MaterialButton btnAddMenu;

    private FirebaseFirestore db;
    private ListenerRegistration menuListener;
    private AdminMenuAdapter adapter;

    private boolean adminVerified = false;

    private final List<MenuItem> menuList = new ArrayList<>();

    private Uri selectedImageUri = null;
    private ImageView imgPreviewDialogRef = null;
    private View layoutPhotoPlaceholderDialogRef = null;
    private ActivityResultLauncher<String> imagePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_menu);

        db = FirebaseFirestore.getInstance("default");

        rvAdminMenu = findViewById(R.id.rvAdminMenu);
        tvEmptyMenu = findViewById(R.id.tvEmptyMenu);
        btnAddMenu = findViewById(R.id.btnAddMenu);

        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        selectedImageUri = uri;
                        if (imgPreviewDialogRef != null && layoutPhotoPlaceholderDialogRef != null) {
                            layoutPhotoPlaceholderDialogRef.setVisibility(View.GONE);
                            imgPreviewDialogRef.setVisibility(View.VISIBLE);
                            imgPreviewDialogRef.setImageURI(uri);
                        }
                    }
                }
        );

        MaterialButton btnBack = findViewById(R.id.btnBackMenu);
        btnBack.setOnClickListener(v -> finish());

        rvAdminMenu.setLayoutManager(new LinearLayoutManager(this));

        adapter = new AdminMenuAdapter(menuList,
                new AdminMenuAdapter.MenuActionListener() {

                    @Override
                    public void onEdit(MenuItem item) {
                        showMenuDialog(item);
                    }

                    @Override
                    public void onDelete(MenuItem item) {
                        confirmDelete(item);
                    }
                });

        rvAdminMenu.setAdapter(adapter);

        btnAddMenu.setEnabled(false);
        btnAddMenu.setOnClickListener(v -> showMenuDialog(null));
    }

    @Override
    protected void onStart() {
        super.onStart();
        verifyAdmin();
    }

    // Check Firebase admin account
    private void verifyAdmin() {

        adminVerified = false;
        btnAddMenu.setEnabled(false);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        boolean hasAdminSession = getIntent().getBooleanExtra("IS_ADMIN_SESSION", false);
        boolean isOfficialAdmin = user != null && "admin@pondokbukit.com".equalsIgnoreCase(user.getEmail());

        // Fast-path: Navigated from AdminDashboardActivity or logged in as official admin
        if (hasAdminSession || isOfficialAdmin) {
            adminVerified = true;
            btnAddMenu.setEnabled(true);
            loadMenus();
            return;
        }

        if (user == null) {
            tvEmptyMenu.setText("Please sign in as admin.");
            return;
        }

        db.collection("users")
                .document(user.getUid())
                .get()
                .addOnSuccessListener(document -> {

                    if (isFinishing() ||
                            !getLifecycle().getCurrentState().isAtLeast(
                                    androidx.lifecycle.Lifecycle.State.STARTED)) {
                        return;
                    }

                    if (document.exists() &&
                            "admin".equalsIgnoreCase(document.getString("role"))) {

                        adminVerified = true;
                        btnAddMenu.setEnabled(true);
                        loadMenus();

                    } else {
                        tvEmptyMenu.setText("Admin access required.");
                    }
                })
                .addOnFailureListener(e -> {
                    if (hasAdminSession) {
                        adminVerified = true;
                        btnAddMenu.setEnabled(true);
                        loadMenus();
                    } else {
                        tvEmptyMenu.setText("Unable to verify admin access. Check Firestore rules.");
                    }
                });
    }

    // Read menu data from Firebase
    private void loadMenus() {

        if (menuListener != null) {
            menuListener.remove();
        }

        menuListener = db.collection("menus")
                .addSnapshotListener((snapshot, error) -> {

                    if (error != null) {
                        menuList.clear();
                        adapter.notifyDataSetChanged();

                        tvEmptyMenu.setVisibility(View.VISIBLE);
                        tvEmptyMenu.setText("Failed to load menu.");
                        return;
                    }

                    if (snapshot == null) return;

                    if (snapshot.isEmpty()) {
                        // Automatically seed default 21 menu items so admin can view, edit and delete them
                        FirebaseSeeder.seedMenuDataIfEmpty(db, null);
                        tvEmptyMenu.setVisibility(View.VISIBLE);
                        tvEmptyMenu.setText("Seeding menu catalog to Firebase...");
                        return;
                    }

                    menuList.clear();

                    for (DocumentSnapshot document : snapshot) {

                        MenuItem item = document.toObject(MenuItem.class);

                        if (item != null) {
                            item.setId(document.getId());
                            menuList.add(item);
                        }
                    }

                    adapter.notifyDataSetChanged();

                    tvEmptyMenu.setText("No menu items yet.");
                    tvEmptyMenu.setVisibility(menuList.isEmpty()
                            ? View.VISIBLE : View.GONE);
                });
    }

    // Add and Edit Menu (styled dialog)
    private void showMenuDialog(MenuItem item) {

        if (!adminVerified) return;

        boolean isEdit = item != null;
        selectedImageUri = null;

        View view = LayoutInflater.from(this)
                .inflate(R.layout.dialog_add_menu, null);

        TextView tvTitle = view.findViewById(R.id.tvDialogTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvDialogSubtitle);

        TextInputLayout tilName = view.findViewById(R.id.tilMenuName);
        TextInputLayout tilCategory = view.findViewById(R.id.tilMenuCategory);
        TextInputLayout tilPrice = view.findViewById(R.id.tilMenuPrice);

        TextInputEditText etName = view.findViewById(R.id.etMenuName);
        AutoCompleteTextView actvCategory = view.findViewById(R.id.actvMenuCategory);
        TextInputEditText etPrice = view.findViewById(R.id.etMenuPrice);
        TextInputEditText etDescription = view.findViewById(R.id.etMenuDescription);

        View boxPhotoContainer = view.findViewById(R.id.boxPhotoContainer);
        View layoutPhotoPlaceholder = view.findViewById(R.id.layoutPhotoPlaceholder);
        ImageView imgPreview = view.findViewById(R.id.imgPreview);

        imgPreviewDialogRef = imgPreview;
        layoutPhotoPlaceholderDialogRef = layoutPhotoPlaceholder;

        MaterialButton btnCancel = view.findViewById(R.id.btnCancelMenu);
        MaterialButton btnSave = view.findViewById(R.id.btnSaveMenu);

        // Category dropdown (Coffee, Non-Coffee, Main Course, Snacks)
        String[] categories = {
                "Coffee",
                "Non-Coffee",
                "Main Course",
                "Snacks"
        };

        actvCategory.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, categories));

        tvTitle.setText(isEdit ? "Edit Menu" : "Add New Menu");

        tvSubtitle.setText(isEdit
                ? "Update the details of this item"
                : "Fill in the details of the new item");

        btnSave.setText(isEdit ? "Save Changes" : "Save Menu");

        if (isEdit) {
            etName.setText(item.getName());

            // "false" keeps the dropdown from filtering by the current value
            actvCategory.setText(item.getCategory(), false);

            etPrice.setText(String.valueOf(item.getPrice()));
            etDescription.setText(item.getDescription());

            if (item.getImageUrl() != null && !item.getImageUrl().isEmpty()) {
                layoutPhotoPlaceholder.setVisibility(View.GONE);
                imgPreview.setVisibility(View.VISIBLE);
                Glide.with(this).load(item.getImageUrl()).into(imgPreview);
            } else {
                layoutPhotoPlaceholder.setVisibility(View.VISIBLE);
                imgPreview.setVisibility(View.GONE);
            }
        } else {
            layoutPhotoPlaceholder.setVisibility(View.VISIBLE);
            imgPreview.setVisibility(View.GONE);
        }

        boxPhotoContainer.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(view)
                .create();

        // Let the rounded corners of the background show
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {

            if (!adminVerified) {
                dialog.dismiss();
                return;
            }

            tilName.setError(null);
            tilCategory.setError(null);
            tilPrice.setError(null);

            String name = etName.getText() != null
                    ? etName.getText().toString().trim() : "";

            String category = actvCategory.getText().toString().trim();

            String priceText = etPrice.getText() != null
                    ? etPrice.getText().toString().trim() : "";

            String description = etDescription.getText() != null
                    ? etDescription.getText().toString().trim() : "";

            if (name.isEmpty()) {
                tilName.setError("Enter menu name");
                tilName.requestFocus();
                return;
            }

            if (category.isEmpty()) {
                tilCategory.setError("Choose a category");
                tilCategory.requestFocus();
                return;
            }

            long price;

            try {
                price = Long.parseLong(priceText);

                if (price <= 0) {
                    tilPrice.setError("Enter a valid price");
                    tilPrice.requestFocus();
                    return;
                }

            } catch (NumberFormatException e) {
                tilPrice.setError("Enter a valid price");
                tilPrice.requestFocus();
                return;
            }

            btnSave.setEnabled(false);
            btnSave.setText("Saving...");

            String existingImageUrl = isEdit ? item.getImageUrl() : "";

            if (selectedImageUri != null) {
                StorageReference storageRef = FirebaseStorage.getInstance()
                        .getReference("menus/" + UUID.randomUUID().toString() + ".jpg");

                storageRef.putFile(selectedImageUri)
                        .addOnSuccessListener(taskSnapshot -> storageRef.getDownloadUrl()
                                .addOnSuccessListener(uri -> saveMenuData(item, isEdit, name, category, price, description, uri.toString(), dialog, btnSave))
                                .addOnFailureListener(e -> {
                                    btnSave.setEnabled(true);
                                    btnSave.setText(isEdit ? "Save Changes" : "Save Menu");
                                    Toast.makeText(this, "Failed to get image URL: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }))
                        .addOnFailureListener(e -> {
                            btnSave.setEnabled(true);
                            btnSave.setText(isEdit ? "Save Changes" : "Save Menu");
                            Toast.makeText(this, "Image upload failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
            } else {
                saveMenuData(item, isEdit, name, category, price, description, existingImageUrl != null ? existingImageUrl : "", dialog, btnSave);
            }
        });

        dialog.show();
    }

    private void saveMenuData(MenuItem item, boolean isEdit, String name, String category, long price, String description, String imageUrl, AlertDialog dialog, MaterialButton btnSave) {
        DocumentReference reference;

        if (isEdit) {
            reference = db.collection("menus").document(item.getId());
        } else {
            reference = db.collection("menus").document();
        }

        Map<String, Object> data = new HashMap<>();

        data.put("id", reference.getId());
        data.put("name", name);
        data.put("category", category);
        data.put("price", price);
        data.put("description", description);
        data.put("imageUrl", imageUrl);

        com.google.android.gms.tasks.Task<Void> task =
                isEdit ? reference.update(data) : reference.set(data);

        task.addOnSuccessListener(unused -> {

                    Toast.makeText(this,
                            isEdit ? "Menu updated" : "Menu added",
                            Toast.LENGTH_SHORT).show();

                    dialog.dismiss();
                })
                .addOnFailureListener(e -> {

                    btnSave.setEnabled(true);
                    btnSave.setText(isEdit ? "Save Changes" : "Save Menu");

                    Toast.makeText(this,
                            "Save failed: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // Delete Menu
    private void confirmDelete(MenuItem item) {

        if (!adminVerified) return;

        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Menu")
                .setMessage("Delete " + item.getName() + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {

                    if (!adminVerified) return;

                    db.collection("menus")
                            .document(item.getId())
                            .delete()
                            .addOnSuccessListener(unused ->
                                    Toast.makeText(this,
                                            "Menu deleted",
                                            Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e ->
                                    Toast.makeText(this,
                                            "Delete failed: " + e.getMessage(),
                                            Toast.LENGTH_LONG).show());
                })
                .show();
    }

    @Override
    protected void onStop() {
        super.onStop();

        adminVerified = false;
        btnAddMenu.setEnabled(false);

        if (menuListener != null) {
            menuListener.remove();
            menuListener = null;
        }

        menuList.clear();
        adapter.notifyDataSetChanged();

        tvEmptyMenu.setVisibility(View.VISIBLE);
        tvEmptyMenu.setText("Loading menu...");
    }
}