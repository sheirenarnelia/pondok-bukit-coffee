# Pondok Bukit Coffee — Android App

> Final Project — Mobile Application Development (Semester 20261)  
> *"Your Cozy Corner for Coffee"*

<p align="center">
  <img src="assets/logo_pondokbukit.png" alt="Pondok Bukit Coffee Logo" width="220" />
</p>

## Overview

**Pondok Bukit Coffee** is an Android coffee ordering and cafe management application built with Java and Firebase. It allows customers to browse the menu, customize drinks and food, place orders, and track order statuses in real time, while enabling store admins to manage incoming orders and menu items.

## Key Features

### Customer
- **Authentication:** Register and sign in using Firebase Authentication.
- **Menu Catalog:** Browse coffee, non-coffee, main course, and snack items with category filters and search.
- **Order Customization:** Select temperature (Hot/Iced), cup size/portion, add-ons/toppings, and custom notes.
- **Shopping Cart & Checkout:** Manage cart items, view subtotal and 10% tax, choose Dine-in or Takeaway/Pickup, and select Cash or QRIS payment.
- **Order History:** Track active and past orders with real-time status updates.

### Admin
- **Order Management:** View incoming customer orders in real time and update statuses (`Processing` → `Ready` → `Completed`).
- **Menu Management:** Add, edit, and delete menu items with category selection and photo upload.

## Tech Stack
- **Language:** Java (Android SDK)
- **Database & Auth:** Firebase Authentication & Cloud Firestore
- **UI & Libraries:** Material Components, `ViewPager2`, `RecyclerView`, Glide

## Demo Accounts
- **Customer:** `customer@pondokbukit.com` / `123456`
- **Admin:** `admin@pondokbukit.com` / `admin123`
