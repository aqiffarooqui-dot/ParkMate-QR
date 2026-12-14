package com.parkmate.companion

import com.google.firebase.firestore.DocumentSnapshot

internal fun nativeHasPremiumFeature(
    feature: String,
    subscription: DocumentSnapshot?,
    globalFlags: Map<String, Any>?,
    overrides: Map<String, Any>?
): Boolean {
    if (globalFlags?.get(feature) == false) return false
    if (overrides?.get(feature) == false) return false
    if (overrides?.get(feature) == true) return true
    val active = subscription?.getBoolean("active") == true &&
        (subscription?.getLong("expiresAt") ?: 0L) > System.currentTimeMillis()
    if (!active) return false
    val plan = subscription?.getString("plan") ?: "free"
    val features = when (plan) {
        "basic" -> setOf("smartParking", "qrStudio")
        "plus" -> setOf("smartParking", "emergencyAlerts", "qrStudio", "multipleVehicles")
        "pro" -> setOf("smartParking", "emergencyAlerts", "qrStudio", "multipleVehicles", "vehicleCare", "vehicleSecurity", "qrAnalytics", "personalization")
        else -> emptySet()
    }
    return feature in features
}

internal fun nativeVehicleLimit(
    subscription: DocumentSnapshot?,
    globalFlags: Map<String, Any>?,
    overrides: Map<String, Any>?
): Int {
    val active = subscription?.getBoolean("active") == true &&
        (subscription.getLong("expiresAt") ?: 0L) > System.currentTimeMillis()
    if (!active || !nativeHasPremiumFeature("multipleVehicles", subscription, globalFlags, overrides)) return 1
    return when (subscription?.getString("plan")) {
        "pro" -> 10
        "plus" -> 3
        else -> 1
    }
}
