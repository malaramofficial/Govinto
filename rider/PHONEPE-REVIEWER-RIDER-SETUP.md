# PhonePe Reviewer — Rider App Setup (permanent test rider)

Rider app v1.5 (versionCode 7) se login screen par Google ke saath-saath
**email/password login** bhi hai. Ye sirf permanent reviewer/test rider
account ke liye hai — app se naya account (registration) **nahi** banta,
account hamesha Firebase console se team banati hai.

> **Sabse zaroori niyam:** test rider account kabhi delete mat karo, uska
> password kabhi badlo to PhonePe reviewer notes bhi usi samay update karo.
> Har future submission par yahi account kaam aayega — yahi wajah hai ki
> ye "temporary demo" nahi, permanent rakha gaya hai.

Asli password is file me, code me ya chat me **kabhi mat likho** — sirf
PhonePe console ke reviewer-notes wale khane me daalo.

---

## 1. Firebase console steps (Mala ko ek baar karna hai)

Firebase project: `govinto-3b4ca`

1. **Email/Password provider ON karo** (agar pehle se ON nahi hai):
   Firebase console → Authentication → Sign-in method → Email/Password →
   Enable → Save. (Spark plan par muft hai; customer app ke reviewer
   account ke liye bhi yahi provider lagega, ek baar ON karna kaafi hai.)
2. **Permanent test rider account banao:**
   Authentication → Users → Add user → test rider ka email aur ek mazboot
   password daalo. Email aisa rakho jo lambe samay tak team ke paas rahe
   (kisi ek vyakti ke personal email par nirbhar mat rakho).
3. **App me ek baar login karke profile banwao:**
   Rider app v1.5 kholo → login screen par wahi email/password daalo →
   "Email se login karein". Pehle login par profile apne aap ban jayegi
   `riders/{uid}` me `approved=false` ke saath (bilkul Google flow jaisi),
   aur "Approval pending hai" screen dikhegi — ye sahi hai. Naam email se
   banega; chaaho to console me `riders/{uid}.name` badal kar saaf naam
   (jaise "GoVinto Test Rider") kar do.
4. **Approve karo:** Firestore → `riders` collection → usi uid wala
   document → `approved` ko `true` karo (ya Admin app se approve karo).
   App khula ho to approval screen apne aap hat jayegi, band karke kholne
   ki zaroorat nahi. Saath me check karo:
   - `isOnline = true`
   - `activeOrderId` khaali (`""`) ho — bhara hoga to naya order accept
     nahi hoga (ek samay par ek order wala niyam).
   - `phone` me team ka ek chalu 10-digit number daal do, taaki profile
     adhoori na lage.
5. **Dobara login karke khud test karo:** logout → email se login → order
   pool (Available tab) khulna chahiye, "Approval pending" nahi aana
   chahiye.

## 2. Review ke samay data ready rakho (har resubmit se pehle)

Reviewer ko khaali app dikha to phir hold lagega. Resubmit dabane se
**turant pehle** ye checklist chalao:

- [ ] Test rider se login hota hai aur wo **approved** hai (upar step 5).
- [ ] **Ek PACKED demo order pool me ready hai:** Customer app se demo
      dukaan (Demo Store) par order karo → Vendor app se accept karo →
      pack karo. Order `status = PACKED` aur `riderId` khaali hona
      chahiye, tabhi wo approved rider ke pool me dikhega. Dhyaan rahe:
      koi asli rider use accept na kar le — review chalne tak nazar rakho,
      accept ho jaye to turant dusra packed demo order bana do.
- [ ] Us packed order ke **dono OTP note kar lo**: pickup OTP (Vendor app
      me dikhta hai) aur delivery OTP (customer ke order me dikhta hai).
      Reviewer ke paas sirf Rider app hoga, isliye dono OTP reviewer
      notes me dene padenge (neeche template me jagah hai). Order badle
      to notes ke OTP bhi badlo.
- [ ] **2–3 purane DELIVERED orders / earnings history:** test rider ki
      "Mere order" aur "Kamai" screens khaali na dikhen. Sabse surakshit
      tareeka hai asli flow se 2–3 demo order pure karwana (accept →
      pickup OTP → delivery OTP). Console se haath se order banana pade
      to: `orders` me document, `status = "DELIVERED"`,
      `riderId = <test rider uid>`, `riderName`, `shopName`, `items`,
      `totalPaise`, `createdAt`/`updatedAt` epoch-millis me (updatedAt hi
      delivery ka samay mana jata hai, usi se kamayi judti hai).
      Haath se banaye order asal customer ke order jaise mat banao —
      demo dukaan ka naam rakho.
- [ ] Test rider ka `activeOrderId` khaali hai aur wo Online hai.
- [ ] Reviewer notes (neeche) me email/password/OTP taaza bhare hain.

## 3. PhonePe reviewer notes (English — copy-paste, placeholders bharo)

```text
GoVinto Rider is the delivery-partner app for GoVinto, a local
shop-ordering service for the Gudamalani/Balotra area of Rajasthan
(PIN 344031 / 344033). Riders see packed orders from local shops,
accept an order, collect it from the shop with a pickup OTP, and
deliver it to the customer with a delivery OTP.

REVIEWER TEST ACCOUNT (already approved — please use this account):
Email: <TEST_RIDER_EMAIL>
Password: <TEST_RIDER_PASSWORD>

HOW TO REVIEW:
1. Open the app. On the login screen, enter the email and password
   above in the "ya email se" (email login) section and tap
   "Email se login karein". (Google Sign-In is for our real riders;
   the test account uses email login. There is no in-app sign-up —
   rider accounts are created by our team and approved manually.)
2. The test rider is pre-approved, so after login you will see the
   order pool ("Available" tab) with a packed demo order ready.
3. Tap the packed order and accept it.
4. At pickup, enter the pickup OTP: <PICKUP_OTP>
   The order then moves to "Out for delivery".
5. At delivery, enter the delivery OTP: <DELIVERY_OTP>
   The order is marked delivered and the earning appears in the
   "Kamai" (earnings) tab.
6. The "Mere order" (my orders) and "Kamai" (earnings) tabs already
   contain completed demo deliveries so the full history can be seen.

The demo order is from our demo store and is kept packed and ready
for review. The test account is permanent and will remain active
for every future submission. If the packed order is not visible or
an OTP does not work, please contact us and we will refresh the
demo order immediately.
```

## 4. Dhyaan dene wali baatein

- Email login **sign-in only** hai: galat email/password par Hindi me
  "Email ya password galat hai" aayega, naya account nahi banega.
- Pehle email login par profile `approved=false` se banti hai — approval
  hamesha console/Admin se hi hoga, app se nahi (firestore.rules bhi yahi
  rokta hai; is fix me rules badalne ki zaroorat nahi padi).
- Reviewer agar packed order accept karke beech me chhod de, to order
  test rider par atka rahega aur pool khaali dikhega. Review ke baad
  order ki haalat check karke pool me naya packed demo order ready
  kar do, aur test rider ka `activeOrderId` saaf rakho.
- Password/OTP sirf PhonePe reviewer notes me jayein — repo, chat ya
  screenshot me nahi.
