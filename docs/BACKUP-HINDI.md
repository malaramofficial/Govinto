# Govinto Backup — Hindi Guide (28 December 2026)

## Baat kya hai

Firestore (dukaan, saaman, order, customer, rider ka data) ka automatic
backup pehle nahi tha. Data galti se delete ho jaye to wapas laane ka
koi rasta nahi tha.

Firebase ka apna scheduled backup **Blaze (paid) plan** maangta hai —
Spark (muft) plan par wo chalta hi nahi. Isliye muft wala rasta banaya
hai, jo pehle se chal rahe FCM Notify jaisa hi hai:

- Har **Ravivaar raat** GitHub Actions apne aap backup banayega
  (`scripts/firestore_backup.py` + `.github/workflows/firestore-backup.yml`).
- Backup me ye sab aayega: shops (saaman ke saath), orders, users,
  riders, admins, blockedPhones, listings, chats (messages ke saath).
- Backup **passphrase (taale wale password) se encrypt** hokar
  GitHub artifact me **90 din** rahega. Repo public hai aur backup me
  customer ke naam/mobile/pata hote hain, isliye bina taale ke backup
  kabhi upload nahi hoga — passphrase na ho to kaam wahi ruk jayega.

## Mala ko ek baar kya karna hai (10 minute)

0. **Workflow file jodo** (Muse ke GitHub connection ko workflow file
   jodne ki permission nahi mili, isliye ye ek kadam haath se hoga):
   GitHub repo → **Actions** tab → **New workflow** → **set up a
   workflow yourself** → file ka naam `firestore-backup.yml` rakho,
   Muse ki di hui `firestore-backup-workflow.yml` file ka poora
   matter paste karo → **Commit changes**. (Ya Muse ko bolo, wo
   browser se kar dega — Mala ko sirf login/OTP me madad karni hogi.)

1. Ek lamba passphrase socho (jaise 4-5 shabd jodkar) aur use kagaz par
   likhkar surakshit rakho. **Ye bhool gaye to backup khulega nahi.**
2. GitHub par Govinto repo kholo → **Settings** → **Secrets and
   variables** → **Actions** → **New repository secret**.
3. Naam likho `BACKUP_PASSPHRASE`, value me wahi passphrase, **Add secret**.
4. Phir **Actions** tab → **Firestore Backup** → **Run workflow** dabakar
   pehla backup abhi banakar dekh lo. Green tick aaye to samjho chal gaya.

`FIREBASE_KEY_JSON` secret pehle se hai (FCM Notify wala), use chhedna nahi.

## Kharcha

- Ye wala backup: **₹0** (public repo par GitHub Actions muft, Firestore
  reads hafte me ek baar — muft quota ke andar).
- Firebase ka apna backup chahiye to Blaze plan lagega (card jodna
  padega, backup storage ka paisa lagega). Abhi zaroorat nahi hai.

## Backup wapas kaise layen (restore)

1. GitHub repo → **Actions** → **Firestore Backup** ki taaza run →
   neeche **govinto-firestore-backup** artifact download karo.
2. File `govinto-backup.json.enc` milegi. Use kholne ke liye computer
   par ye command (passphrase manga jayega):

   ```
   openssl enc -d -aes-256-cbc -pbkdf2 -in govinto-backup.json.enc -out govinto-backup.json
   ```

3. Khuli JSON file me saara data saaf dikhega. Data wapas Firestore me
   daalna ho to Muse ko ye file de do — wo collection-dar-collection
   wapas likh dega. Khud haath se kuch mat daalo, galat data live app
   bigaad sakta hai.

## Dhyaan rahe

- Backup hafte me ek baar hai — beech ke dinon ka naya data isme nahi
  hoga. Roz wala backup chahiye to workflow me cron badal sakte hain,
  kharcha phir bhi ₹0 rahega, sirf Firestore reads badhenge.
- Artifact 90 din baad apne aap mit jata hai; har hafte naya ban jata hai.
