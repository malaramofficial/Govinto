# PhonePe Reviewer Setup — Govinto Customer App

Customer app v1.5 (versionCode 7) ke liye permanent reviewer route.
Ye account **kabhi delete mat karna** — har future PhonePe/Play review
me yahi account kaam aayega. Demo account hataya to agla review phir
location/login par rukega.

**Is file me koi asli password nahi hai.** Reviewer email/password sirf
PhonePe reviewer notes me dalo, repo/code/chat me kabhi nahi.

## Mala ke console steps (Firebase: govinto-3b4ca)

1. **Email/Password login ON karo**
   Firebase Console → Authentication → Sign-in method →
   Email/Password → Enable → Save. (Spark plan par muft hai.)

2. **Permanent reviewer customer account banao**
   Authentication → Users → Add user → reviewer email + ek mazboot
   password set karo. Password apne paas surakshit rakho; yahi
   PhonePe notes me jayega. Account kabhi delete/disable mat karna.

3. **Reviewer flag lagao**
   Firestore Database → `users` collection → document banao jiska ID
   reviewer account ka **UID** ho (Authentication → Users me dikhta
   hai) → field add karo: `isReviewer` = `true` (boolean).
   - Sirf yahi account location/8km/GPS gate se exempt hoga.
   - App ke andar se koi user ye flag khud nahi laga sakta
     (firestore.rules me band hai — step 6).
   - Chaaho to isi doc me `name`, `phone` (10-digit), `address`
     bhi daal do, taaki checkout pehle se bhara mile.

4. **Demo Store pakka karo**
   Firestore → `shops` → demo shop doc par:
   - `isDemoShop` = `true`
   - `isOpen` = `true`
   - `isApproved` = `true`
   - Products sub-collection me kam se kam kuch products:
     `available`/`isAvailable` = `true`, stock (`stockQty` ya
     `stock`) > 0, `pricePaise` > 0.
   - Note: v1.5 me demo shop Home par hamesha dikhti hai aur band
     ho tab bhi test order chalta hai, **lekin products 0 hue to
     reviewer phir bhi atkega** — stock har resubmit se pehle check
     karo.

5. **Seed orders (khaali screen na dikhe)**
   Reviewer account se app me login karke demo shop se 2-3 test
   order karo, phir Firestore `orders` me unka `status` =
   `DELIVERED` kar do (ya vendor/admin flow se delivered tak le
   jao). Orders screen bhari dikhegi.

6. **Updated firestore.rules deploy karo**
   Is branch ki `firestore.rules` Firebase Console → Firestore →
   Rules me paste karke Publish karo (ya Firebase CLI se deploy).
   Isme `isReviewer` flag self-change se protected hai.
   Deploy se pehle purani rules se ek baar mila lo ki console wali
   copy repo se alag to nahi hai.

7. **Resubmit se pehle khud test karo (reviewer ki nazar se)**
   Service area se bahar / GPS band karke: email login → Demo Store
   (pehli dukaan) → item add → checkout → 10-digit number → COD →
   Place order. Order placed dikhna chahiye. Ek asli (khuli) dukaan
   se bhi order test karo — reviewer account par location gate nahi
   lagega.

## PhonePe reviewer notes (copy-paste, placeholders bharo)

```
Govinto is a local grocery/shop delivery service for Gudamalani /
Balotra area, Rajasthan (PIN 344031 / 344033). Real customers order
only within 8 km of a shop, so from outside the service area shops
show as out of range. For review, please use the permanent test
account below — it is exempt from the location check and can place
a full test order from anywhere. The "Demo shop" shown first on the
home screen is a test shop for the same purpose.

Test account (email/password login, on the login screen below the
Google button):
Email: <REVIEWER_EMAIL>
Password: <REVIEWER_PASSWORD>

Steps:
1. Open the app, choose language, browse shops (no login needed).
2. Tap the Demo shop (first shop, labelled "Demo shop"), add any
   item to the cart, tap Checkout.
3. Sign in with the email/password above (or Google).
4. Enter name, any 10-digit mobile number, and a full address
   (at least 10 characters).
5. Payment is Cash on Delivery (COD). Tap "Place order".
6. The order appears under Orders with live status and OTPs.

The same test account can also order from any open real shop from
any location. Manual area selection ("Choose area") is available
near the location button if GPS is off. This test account is
permanent and will remain available for every future review.
```

## Checklist har resubmit par

- [ ] Reviewer account login ho raha hai (email/password)
- [ ] `users/{uid}.isReviewer = true` hai
- [ ] Demo shop: isDemoShop/isOpen/isApproved true, products stock > 0
- [ ] Reviewer ke purane DELIVERED orders dikh rahe hain
- [ ] firestore.rules deployed hai (repo wali copy)
- [ ] PhonePe notes me email/password sahi bhare hain
- [ ] Khud ek test order placed karke dekha hai
