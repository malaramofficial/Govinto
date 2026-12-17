package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Saved customer profile (Rohit ki hidayat): naam, mobile number aur pura
 * pata ek baar profile me save ho jaye, phir har order par checkout me
 * bhara hua mile — baar-baar wahi cheez na mangi jaye.
 *
 * Mobile number zaroori hai: bina sahi 10-ank mobile ke profile adhuri
 * hai aur save nahi hoti.
 *
 * Phone par SharedPreferences me rehta hai (offline bhi kaam kare), aur
 * login user ke liye Firestore users/{uid} me bhi merge hota hai taaki
 * naye phone par login karte hi profile wapas mil jaye. Cloud write
 * best-effort hai — rules/internet ki wajah se fail ho to local profile
 * phir bhi kaam karti hai.
 *
 * Profile ek account ki hoti hai: saved uid alag account ka ho to purani
 * profile nahi dikhti (sign-out/account-badalne par saaf bhi hoti hai).
 * Location bhi yahin yaad rehti hai taaki har order par dobara na mangi
 * jaye; checkout par fresh-location wala niyam phir bhi waisa hi hai.
 */
data class CustomerProfile(
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    /** Firebase uid jis account ki ye profile hai; "" = abhi koi nahi. */
    val uid: String = ""
) {
    /** Mobile sahi ho tabhi profile poori mani jati hai. */
    val isComplete: Boolean
        get() = name.trim().length >= 2 &&
            PhoneValidation.isValid(phone) &&
            address.trim().length >= 10
}

object CustomerProfileStore {
    private const val PREFS = "govinto_profile"
    private const val KEY_NAME = "name"
    private const val KEY_PHONE = "phone"
    private const val KEY_ADDRESS = "address"
    private const val KEY_UID = "uid"
    private const val KEY_LOC_LAT = "loc_lat"
    private const val KEY_LOC_LNG = "loc_lng"
    private const val KEY_LOC_ACCURACY = "loc_accuracy"
    private const val KEY_LOC_FIX_TIME = "loc_fix_time"
    private const val KEY_LOC_APPROX = "loc_approx"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Saved profile, lekin sirf tab jab woh [currentUid] ki ho (ya abhi
     * kisi account se judi na ho). Dusre account ki profile kabhi nahi
     * dikhti.
     */
    fun load(context: Context, currentUid: String): CustomerProfile {
        val p = prefs(context)
        val savedUid = p.getString(KEY_UID, "").orEmpty()
        if (savedUid.isNotBlank() && currentUid.isNotBlank() && savedUid != currentUid) {
            return CustomerProfile(uid = currentUid)
        }
        return CustomerProfile(
            name = p.getString(KEY_NAME, "").orEmpty(),
            phone = p.getString(KEY_PHONE, "").orEmpty(),
            address = p.getString(KEY_ADDRESS, "").orEmpty(),
            uid = savedUid.ifBlank { currentUid }
        )
    }

    /** Local save (turant, offline bhi) + cloud merge best-effort. */
    fun save(context: Context, profile: CustomerProfile) {
        prefs(context).edit()
            .putString(KEY_NAME, profile.name.trim())
            .putString(KEY_PHONE, PhoneValidation.normalize(profile.phone) ?: profile.phone.trim())
            .putString(KEY_ADDRESS, profile.address.trim())
            .putString(KEY_UID, profile.uid)
            .apply()
        saveToCloud(profile)
    }

    /** Sign-out / account badalne par profile aur location dono saaf. */
    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    // ---- Yaad rakhi hui location ----

    fun saveLocation(context: Context, location: DeliveryLocation) {
        prefs(context).edit()
            .putLong(KEY_LOC_LAT, location.lat.toRawBits())
            .putLong(KEY_LOC_LNG, location.lng.toRawBits())
            .putFloat(KEY_LOC_ACCURACY, location.accuracyMeters ?: -1f)
            .putLong(KEY_LOC_FIX_TIME, location.fixTimeMs)
            .putBoolean(KEY_LOC_APPROX, location.isApproximate)
            .apply()
    }

    /** Pichhli baar set ki gayi location, ya null jab kabhi set hi nahi hui. */
    fun loadLocation(context: Context): DeliveryLocation? {
        val p = prefs(context)
        if (!p.contains(KEY_LOC_LAT) || !p.contains(KEY_LOC_LNG)) return null
        val lat = Double.fromBits(p.getLong(KEY_LOC_LAT, 0L))
        val lng = Double.fromBits(p.getLong(KEY_LOC_LNG, 0L))
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val accuracy = p.getFloat(KEY_LOC_ACCURACY, -1f)
        return DeliveryLocation(
            lat = lat,
            lng = lng,
            accuracyMeters = accuracy.takeIf { it >= 0f },
            fixTimeMs = p.getLong(KEY_LOC_FIX_TIME, 0L),
            isApproximate = p.getBoolean(KEY_LOC_APPROX, false)
        )
    }

    // ---- Firestore users/{uid} (best-effort, local hi asal hai) ----

    private fun saveToCloud(profile: CustomerProfile) {
        val uid = profile.uid.ifBlank { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
        if (uid.isBlank() || !profile.isComplete) return
        runCatching {
            FirebaseFirestore.getInstance().collection("users").document(uid).set(
                hashMapOf<String, Any>(
                    "name" to profile.name.trim(),
                    "phone" to (PhoneValidation.normalize(profile.phone) ?: profile.phone.trim()),
                    "address" to profile.address.trim(),
                    "profileUpdatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
        }
    }

    /**
     * Naye phone par login ke baad cloud se profile wapas lane ki koshish.
     * Local profile pehle se poori ho to cloud use nahi chhedta.
     */
    suspend fun loadFromCloud(context: Context, currentUid: String): CustomerProfile? {
        if (currentUid.isBlank()) return null
        val local = load(context, currentUid)
        if (local.isComplete) return local
        val doc = runCatching {
            FirebaseFirestore.getInstance().collection("users").document(currentUid).get().await()
        }.getOrNull() ?: return null
        val cloud = CustomerProfile(
            name = doc.getString("name").orEmpty().ifBlank { local.name },
            phone = doc.getString("phone").orEmpty().ifBlank { local.phone },
            address = doc.getString("address").orEmpty().ifBlank { local.address },
            uid = currentUid
        )
        if (cloud.isComplete) {
            // Local me bhi save kar do taaki agli baar offline bhi mile.
            prefs(context).edit()
                .putString(KEY_NAME, cloud.name.trim())
                .putString(KEY_PHONE, PhoneValidation.normalize(cloud.phone) ?: cloud.phone.trim())
                .putString(KEY_ADDRESS, cloud.address.trim())
                .putString(KEY_UID, currentUid)
                .apply()
            return cloud
        }
        return null
    }
}
