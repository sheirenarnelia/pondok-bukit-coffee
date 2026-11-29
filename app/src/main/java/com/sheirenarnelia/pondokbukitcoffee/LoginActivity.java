package com.sheirenarnelia.pondokbukitcoffee;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "LoginActivity";
    private static final long LOGIN_TIMEOUT_MS = 15000;

    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnLoginSubmit;
    private TextView tvGoToRegister;

    private Handler timeoutHandler;
    private Runnable timeoutRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timeoutHandler != null && timeoutRunnable != null) {
            timeoutHandler.removeCallbacks(timeoutRunnable);
        }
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
        // Password is sent to Firebase exactly as typed (no trim), so it matches the registered password
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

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

        final boolean[] isHandled = {false};
        timeoutHandler = new Handler(Looper.getMainLooper());
        // Timeout only shows an error. It never logs the user in.
        timeoutRunnable = () -> {
            if (!isHandled[0] && !isFinishing()) {
                isHandled[0] = true;
                resetLoginButton();
                tilEmail.setError("Connection timeout. Please check your network and try again.");
                tilEmail.requestFocus();
            }
        };
        timeoutHandler.postDelayed(timeoutRunnable, LOGIN_TIMEOUT_MS);

        // Firebase Authentication is the ONLY way to sign in
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();

                    // Request already timed out or screen closed: do not keep a half-finished session
                    if (isHandled[0] || isFinishing()) {
                        FirebaseAuth.getInstance().signOut();
                        return;
                    }

                    if (firebaseUser == null) {
                        isHandled[0] = true;
                        timeoutHandler.removeCallbacks(timeoutRunnable);
                        resetLoginButton();
                        tilEmail.setError("Sign in error: no user returned by Firebase");
                        tilEmail.requestFocus();
                        return;
                    }

                    String uid = firebaseUser.getUid();

                    // Query role from Firestore
                    FirebaseFirestore.getInstance().collection("users").document(uid).get()
                            .addOnSuccessListener(documentSnapshot -> {
                                if (isHandled[0] || isFinishing()) {
                                    FirebaseAuth.getInstance().signOut();
                                    return;
                                }
                                isHandled[0] = true;
                                timeoutHandler.removeCallbacks(timeoutRunnable);

                                // Role comes ONLY from Firestore. Missing role = normal user (least privilege)
                                String role = documentSnapshot.exists() && documentSnapshot.getString("role") != null
                                        ? documentSnapshot.getString("role")
                                        : "user";
                                String fullName = documentSnapshot.exists() && documentSnapshot.getString("fullName") != null
                                        ? documentSnapshot.getString("fullName")
                                        : (firebaseUser.getDisplayName() != null && !firebaseUser.getDisplayName().isEmpty()
                                           ? firebaseUser.getDisplayName()
                                           : email);

                                routeUserByRole(role, fullName);
                            })
                            .addOnFailureListener(e -> {
                                if (isHandled[0] || isFinishing()) {
                                    FirebaseAuth.getInstance().signOut();
                                    return;
                                }
                                isHandled[0] = true;
                                timeoutHandler.removeCallbacks(timeoutRunnable);

                                // Firestore read failed: do NOT guess the role, do NOT enter the app
                                Log.e(TAG, "Failed to read user profile from Firestore", e);
                                FirebaseAuth.getInstance().signOut();
                                resetLoginButton();
                                tilEmail.setError("Could not load your profile: "
                                        + (e.getMessage() != null ? e.getMessage() : "unknown error"));
                                tilEmail.requestFocus();
                            });
                })
                .addOnFailureListener(e -> {
                    if (isHandled[0] || isFinishing()) return;
                    isHandled[0] = true;
                    timeoutHandler.removeCallbacks(timeoutRunnable);

                    // Show the real Firebase error (also printed in Logcat with tag LoginActivity)
                    Log.e(TAG, "Firebase sign in failed", e);
                    resetLoginButton();
                    showFirebaseError(e);
                });
    }

    private void resetLoginButton() {
        btnLoginSubmit.setEnabled(true);
        btnLoginSubmit.setText(R.string.btn_login);
    }

    private void showFirebaseError(Exception e) {
        String msg = e.getMessage() != null ? e.getMessage() : "Authentication failed";

        if (e instanceof FirebaseNetworkException) {
            tilEmail.setError("Network error. Please check your internet connection and try again.");
            tilEmail.requestFocus();
        } else if (e instanceof FirebaseAuthInvalidUserException) {
            tilEmail.setError("Account not found or disabled. Please register first.");
            tilEmail.requestFocus();
        } else if (e instanceof FirebaseAuthInvalidCredentialsException) {
            // Newer Firebase versions return this for both wrong email and wrong password
            tilPassword.setError("Incorrect email or password. Please try again.");
            tilPassword.requestFocus();
        } else {
            tilEmail.setError("Sign in error: " + msg);
            tilEmail.requestFocus();
        }
    }

    private void routeUserByRole(String role, String fullName) {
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