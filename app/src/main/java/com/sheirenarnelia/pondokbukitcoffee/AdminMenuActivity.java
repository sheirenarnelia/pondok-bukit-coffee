package com.sheirenarnelia.pondokbukitcoffee;

import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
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

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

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

            // Validate image format and file size if selected
            if (selectedImageUri != null) {
                String mimeType = getContentResolver().getType(selectedImageUri);
                if (mimeType == null || (!mimeType.equals("image/jpeg") && !mimeType.equals("image/png") && !mimeType.equals("image/jpg") && !mimeType.equals("image/webp"))) {
                    Toast.makeText(this, "Please select a valid JPEG or PNG image.", Toast.LENGTH_SHORT).show();
                    return;
                }

                try (Cursor cursor = getContentResolver().query(selectedImageUri, null, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                        if (sizeIndex != -1) {
                            long size = cursor.getLong(sizeIndex);
                            if (size > 5 * 1024 * 1024) { // 5MB limit
                                Toast.makeText(this, "Image file size must be less than 5MB.", Toast.LENGTH_SHORT).show();
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            btnSave.setEnabled(false);
            btnSave.setText("Uploading image...");

            String existingImageUrl = isEdit ? item.getImageUrl() : "";

            if (selectedImageUri != null) {
                uploadImageToCloudinary(selectedImageUri, new OnImageUploadListener() {
                    @Override
                    public void onSuccess(String secureUrl) {
                        saveMenuData(item, isEdit, name, category, price, description, secureUrl, dialog, btnSave);
                    }

                    @Override
                    public void onError(String error) {
                        btnSave.setEnabled(true);
                        btnSave.setText(isEdit ? "Save Changes" : "Save Menu");
                        Toast.makeText(AdminMenuActivity.this, "Image upload failed: " + error, Toast.LENGTH_LONG).show();
                    }
                });
            } else {
                btnSave.setText("Saving...");
                saveMenuData(item, isEdit, name, category, price, description, existingImageUrl != null ? existingImageUrl : "", dialog, btnSave);
            }
        });

        dialog.show();
    }

    private byte[] readBytesFromUri(Uri uri) {
        try (InputStream inputStream = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream byteBuffer = new ByteArrayOutputStream()) {
            if (inputStream == null) return null;
            int bufferSize = 1024;
            byte[] buffer = new byte[bufferSize];
            int len;
            while ((len = inputStream.read(buffer)) != -1) {
                byteBuffer.write(buffer, 0, len);
            }
            return byteBuffer.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private void uploadImageToCloudinary(Uri uri, OnImageUploadListener listener) {
        byte[] imageBytes = readBytesFromUri(uri);
        if (imageBytes == null) {
            listener.onError("Failed to read image file.");
            return;
        }

        OkHttpClient client = new OkHttpClient();

        RequestBody requestBody = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", "menu_image.jpg",
                        RequestBody.create(imageBytes, MediaType.parse("image/*")))
                .addFormDataPart("upload_preset", "pondok_menu_upload")
                .addFormDataPart("folder", "pondok_menus")
                .build();

        Request request = new Request.Builder()
                .url("https://api.cloudinary.com/v1_1/pjb0d8ex/image/upload")
                .post(requestBody)
                .build();

        client.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(okhttp3.Call call, IOException e) {
                runOnUiThread(() -> listener.onError(e.getMessage() != null ? e.getMessage() : "Network error"));
            }

            @Override
            public void onResponse(okhttp3.Call call, okhttp3.Response response) throws IOException {
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "Unknown error";
                    runOnUiThread(() -> listener.onError("Server error (" + response.code() + "): " + errorBody));
                    return;
                }

                try {
                    String jsonResponse = response.body().string();
                    JSONObject jsonObject = new JSONObject(jsonResponse);
                    String secureUrl = jsonObject.getString("secure_url");
                    runOnUiThread(() -> listener.onSuccess(secureUrl));
                } catch (Exception e) {
                    runOnUiThread(() -> listener.onError("Failed to parse response: " + e.getMessage()));
                }
            }
        });
    }

    interface OnImageUploadListener {
        void onSuccess(String secureUrl);
        void onError(String error);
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
