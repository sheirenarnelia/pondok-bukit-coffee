package com.sheirenarnelia.pondokbukitcoffee;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.util.Patterns;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "Login";

    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnLoginSubmit;
    private TextView tvGoToRegister;
    private UserManager userManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        userManager = new UserManager(this);

        // Initialize Views
        tilEmail = findViewById(R.id.tilEmail);
        tilPassword = findViewById(R.id.tilPassword);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLoginSubmit = findViewById(R.id.btnLoginSubmit);
        tvGoToRegister = findViewById(R.id.tvGoToRegister);

        // Check if redirected from RegisterActivity with prefilled email
        String registeredEmail = getIntent().getStringExtra("REGISTERED_EMAIL");
        if (registeredEmail != null && !registeredEmail.isEmpty()) {
            etEmail.setText(registeredEmail);
            etPassword.requestFocus();
        }

        // Auto-clear error when user types
        setupErrorClearing();

        // Submit Login Action
        btnLoginSubmit.setOnClickListener(v -> handleLogin());

        // Navigate to Register Screen
        tvGoToRegister.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });
    }

    private void setupErrorClearing() {
        etEmail.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilEmail.setError(null);
            }
        });

        etPassword.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilPassword.setError(null);
            }
        });
    }

    private void handleLogin() {
        tilEmail.setError(null);
        tilPassword.setError(null);

        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

        boolean isValid = true;

        // Email Validation
        if (TextUtils.isEmpty(email)) {
            tilEmail.setError("Email address is required");
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.setError("Please enter a valid email address (e.g. name@domain.com)");
            isValid = false;
        }

        // Password Validation
        if (TextUtils.isEmpty(password)) {
            tilPassword.setError("Password is required");
            isValid = false;
        } else if (password.length() < 6) {
            tilPassword.setError("Password must be at least 6 characters");
            isValid = false;
        }

        if (!isValid) {
            return;
        }

        // Show loading state
        btnLoginSubmit.setEnabled(false);
        btnLoginSubmit.setText("Signing in...");
        Log.d(TAG, "Attempting Firebase Authentication for email: " + email);

        // Enforce Firebase Authentication (no local fallback bypassing Firebase Auth session)
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user == null) {
                        Log.e(TAG, "Firebase Auth succeeded but current user is null");
                        showLoginError("Authentication failed.");
                        return;
                    }

                    String uid = user.getUid();
                    Log.d(TAG, "Firebase Authentication successful. UID: " + uid);

                    fetchUserRoleAndRoute(uid, email);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Firebase Authentication failed: " + e.getMessage(), e);

                    // If user not found in Firebase Auth but exists in local UserManager (pre-seeded demo accounts),
                    // auto-provision them into Firebase Auth so FirebaseAuth session is established properly.
                    if (userManager.isEmailRegistered(email) && userManager.checkPassword(email, password)) {
                        Log.d(TAG, "Pre-seeded demo account found locally. Auto-provisioning into Firebase Auth...");
                        String role = userManager.getUserRole(email);
                        String fullName = userManager.getUserFullName(email);

                        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
                                .addOnSuccessListener(regResult -> {
                                    FirebaseUser newUser = regResult.getUser();
                                    if (newUser != null) {
                                        String uid = newUser.getUid();
                                        saveUserProfileToFirestore(uid, fullName, email, role);
                                        Log.d(TAG, "Demo account auto-provisioned and signed in. UID: " + uid);
                                        routeUserByRole(role, fullName);
                                    } else {
                                        showLoginError("Failed to initialize user session.");
                                    }
                                })
                                .addOnFailureListener(regErr -> {
                                    // If user already exists in Firebase Auth, attempt signing in again
                                    FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                                            .addOnSuccessListener(signInResult -> {
                                                FirebaseUser existingUser = signInResult.getUser();
                                                if (existingUser != null) {
                                                    fetchUserRoleAndRoute(existingUser.getUid(), email);
                                                } else {
                                                    routeUserByRole(role, fullName);
                                                }
                                            })
                                            .addOnFailureListener(signInErr -> {
                                                Log.e(TAG, "Fallback sign in also failed: " + signInErr.getMessage());
                                                showLoginError("Authentication error: " + e.getMessage());
                                            });
                                });
                        return;
                    }

                    String msg = e.getMessage() != null ? e.getMessage() : "Authentication failed";
                    if (msg.contains("no user record") || msg.contains("user-not-found")) {
                        showLoginError("Email not registered. Please sign up first.");
                    } else if (msg.contains("supplied auth credential is incorrect")
                            || msg.contains("INVALID_LOGIN_CREDENTIALS")
                            || msg.contains("wrong-password")
                            || msg.contains("password")) {
                        showLoginError("Incorrect email or password. Please try again.");
                    } else if (msg.contains("network") || msg.contains("Network")) {
                        showLoginError("Network error. Please check your internet connection.");
                    } else {
                        showLoginError("Sign in failed. Please check your credentials and try again.");
                    }
                });
    }

    private void fetchUserRoleAndRoute(String uid, String email) {
        FirebaseFirestore.getInstance("default").collection("users").document(uid).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (isFinishing() || isDestroyed()) return;

                    String role = documentSnapshot.exists() && documentSnapshot.getString("role") != null
                            ? documentSnapshot.getString("role")
                            : ("admin@pondokbukit.com".equalsIgnoreCase(email) ? "admin" : "user");

                    String fullName = documentSnapshot.exists() && documentSnapshot.getString("fullName") != null
                            ? documentSnapshot.getString("fullName")
                            : userManager.getUserFullName(email);

                    // Ensure demo admin always has role="admin" in Firestore
                    if ("admin@pondokbukit.com".equalsIgnoreCase(email) && !"admin".equalsIgnoreCase(role)) {
                        role = "admin";
                        saveUserProfileToFirestore(uid, fullName, email, "admin");
                    } else if (!documentSnapshot.exists() && !uid.isEmpty()) {
                        saveUserProfileToFirestore(uid, fullName, email, role);
                    }

                    Log.d(TAG, "Routing user with role: " + role);
                    routeUserByRole(role, fullName);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to fetch user role from Firestore: " + e.getMessage(), e);
                    if (isFinishing() || isDestroyed()) return;

                    String role = "admin@pondokbukit.com".equalsIgnoreCase(email) ? "admin" : userManager.getUserRole(email);
                    String fullName = userManager.getUserFullName(email);
                    routeUserByRole(role, fullName);
                });
    }

    private void saveUserProfileToFirestore(String uid, String fullName, String email, String role) {
        Map<String, Object> userData = new HashMap<>();
        userData.put("uid", uid);
        userData.put("fullName", fullName);
        userData.put("email", email);
        userData.put("role", role);
        userData.put("createdAt", FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance("default").collection("users").document(uid).set(userData);
    }

    private void showLoginError(String message) {
        if (isFinishing() || isDestroyed()) return;
        btnLoginSubmit.setEnabled(true);
        btnLoginSubmit.setText(R.string.btn_login);
        tilEmail.setError(message);
        tilEmail.requestFocus();
    }

    private void routeUserByRole(String role, String fullName) {
        if (isFinishing() || isDestroyed()) return;
        if ("admin".equalsIgnoreCase(role)) {
            Toast.makeText(this, "Welcome back, " + fullName + " (Admin)", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(LoginActivity.this, AdminDashboardActivity.class);
            startActivity(intent);
        } else {
            Toast.makeText(this, "Signed in successfully as " + fullName, Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(LoginActivity.this, MenuListActivity.class);
            startActivity(intent);
        }
        finish();
    }

    // Helper text watcher
    private abstract static class SimpleTextWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override
        public void afterTextChanged(Editable s) {}
    }
}
