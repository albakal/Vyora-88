# إعداد Backblaze B2 (بدون بطاقة بنكية) + Cloudflare Worker CDN

تم تعديل خادم التوقيع والبث (`backend/cloudflare-r2-worker/`) ليعمل مباشرةً مع **Backblaze B2 عبر S3-Compatible API** على **الخطة المجانية بالكامل وبدون إضافة بطاقة بنكية**، مع الحفاظ على نفس واجهات التطبيق الحالية (`app-release.apk`) دون أي تعديل أو إعادة بناء.

---

## 1. لماذا هذه البنية آمنة ومجانية 100%؟
- **بدون بطاقة بنكية نهائياً**:
  - **Backblaze B2** يمنحك **10 GB تخزين مجاني** وعمليات رفع/قراءة مجانية بدون طلب بطاقة بنكية (بشرط إبقاء الـ Bucket بحالة **Private**).
  - **Cloudflare Workers + KV Free** يعمل أيضاً بدون بطاقة بنكية (100,000 طلب يومياً).
- **الخصوصية والأمان**:
  - الـ Bucket يظل **Private** بالكامل (لا يستطيع أحد الوصول المباشر لروابط Backblaze).
  - مفاتيح Backblaze (`B2_KEY_ID` و `B2_APPLICATION_KEY`) محفوظة حصرياً داخل **Cloudflare Worker Secrets** ولا تدخل تطبيق Android أبداً.
  - عند رفع أي فيديو أو صورة، يتحقق الـ Worker من `Firebase ID Token` أولاً، ثم يولّد رابط رفع مؤقت **`AWS SigV4 Presigned PUT URL`** لمدة 300 ثانية مقيّد بمجلد المستخدم فقط.
- **بث الفيديو السريع عبر CDN (`Range Requests 206`)**:
  - يمر البث عبر مسار الـ Worker (`/cdn/*`) بتوقيع S3 داخلي قصير الأمد، مع دعم كامل لطلبات `Range` (`206 Partial Content`) لمشغل **Media3 ExoPlayer**، وتخزين مؤقت على حافة Cloudflare Edge (`Cache-Control: immutable`) لتسريع المشاهدة وتقليل استهلاك الباندويدث (ضمن **Bandwidth Alliance** بين Cloudflare و Backblaze).
- **مراقبة الاستهلاك ومنع أي مصاريف غير متوقعة**:
  - إيقاف تلقائي للرفع (`HTTP 429`) عند **`95%`** من حد الـ `10 GB` (`9.5 GB`).
  - حد يومي لكل مستخدم (`250 MB` / `30` ملف يومياً).
  - تنبيهات Webhook تلقائية عند **`70%`** و **`85%`** و **`95%`**، مع متابعة حية في **لوحة تحكم المدير ← الإحصائيات**.

---

## 2. خطوات التفعيل (بدون بطاقة بنكية)

### الخطوة 1: إنشاء حساب و Bucket خاص على Backblaze B2
1. سجّل مجاناً على [Backblaze B2](https://www.backblaze.com/cloud-storage) (بدون إدخال بطاقة بنكية).
2. من **Buckets ← Create a Bucket**:
   - **Bucket Unique Name**: اختر اسماً مثل `vyora-media-001` (يجب أن يطابق `B2_BUCKET` في `wrangler.toml`).
   - **Files in Bucket are**: اختر **Private** (مهم جداً للبقاء بدون بطاقة بنكية وللأمان).
3. انسخ قيمة **Endpoint** الظاهرة بجانب الـ Bucket، مثلاً: `s3.us-west-004.backblazeb2.com` (المنطقة هي `us-west-004`).
4. من **Bucket Settings ← CORS Rules**: فعّل **"Share everything in this bucket with every origin"** (أو اسمح بـ `PUT`, `GET`, `HEAD` و Header `Content-Type`).

### الخطوة 2: إنشاء Application Key مقيّد بالـ Bucket فقط
1. من القائمة الجانبية في Backblaze: **Application Keys ← Add a New Application Key**.
2. سمّ المفتاح مثلاً `vyora-worker-key`.
3. **Allow access to Bucket(s)**: حدد الـ Bucket الخاص بك فقط.
4. **Type of Access**: **Read and Write**.
5. انسخ القيمتين فوراً *(تُوضعان فقط في Cloudflare Secrets)*:
   - `keyID` → `B2_KEY_ID`
   - `applicationKey` → `B2_APPLICATION_KEY`

### الخطوة 3: نشر الـ Worker مباشرةً من Termux على الأندرويد (بدون Wrangler نهائياً)
> **لماذا بدون Wrangler؟** أداة `wrangler` تعتمد على `workerd` (ثنائيات Linux/glibc غير مدعومة على Termux/Android)، ولذلك تفشل أو تكرر التثبيت على الهاتف. تم إضافة أداة رفع مباشرة **`deploy-direct.mjs`** تعمل بـ **Node.js فقط** عبر Cloudflare REST API الرسمي وتحافظ تلقائياً على جميع الأسرار (`Secrets`) و `USAGE_KV` الموجودة في لوحة Cloudflare.

#### الطريقة الأولى (الأسرع — مباشرة من Termux على جهازك):
1. أنشئ **API Token** مرة واحدة من لوحة Cloudflare:
   - افتح [Cloudflare API Tokens](https://dash.cloudflare.com/profile/api-tokens) ← **Create Token** ← اختر قالب **Edit Cloudflare Workers** (أو امنحه صلاحية **Workers Scripts: Edit** + **Workers KV Storage: Edit** + **Account Settings: Read**) ثم انسخ التوكن.
2. داخل تطبيق **Termux** نفّذ:
```bash
pkg update -y && pkg install -y nodejs git
cd backend/cloudflare-r2-worker

# الرفع المباشر (يكتشف الحساب والـ Worker الحالي تلقائياً ويحافظ على الأسرار و KV)
CLOUDFLARE_API_TOKEN="ضع_التوكن_هنا" node deploy-direct.mjs

# اختياري: إنشاء وربط USAGE_KV تلقائياً إذا لم يكن مربوطاً بعد
CLOUDFLARE_API_TOKEN="ضع_التوكن_هنا" node deploy-direct.mjs --ensure-kv
```
*(يمكنك أيضاً تشغيل `node deploy-direct.mjs` بدون متغيرات وسيطلب منك التوكن بشكل تفاعلي، ثم يتحقق تلقائياً من `/health` و `/.well-known/assetlinks.json` و `/channels` فور انتهاء الرفع.)*

#### الطريقة الثانية (بضغطة زر من GitHub Actions بدون استخدام Termux):
1. في مستودع GitHub الخاص بك افتح: **Settings ← Secrets and variables ← Actions ← New repository secret** وأضف `CLOUDFLARE_API_TOKEN`.
2. افتح تبويب **Actions ← Deploy VYORA Cloudflare Worker ← Run workflow** ليتم اختبار الـ Worker ورفعه تلقائياً.

#### الطريقة الثالثة (نسخ ولصق مباشر من لوحة Cloudflare على المتصفح):
إذا كنت تفضل عدم استخدام Termux أو GitHub، انسخ محتوى الملف الموحّد `backend/cloudflare-r2-worker/worker-single-file.mjs` بالكامل والصقه في **Cloudflare Dashboard ← Workers & Pages ← الـ Worker الخاص بك ← Edit code ← Deploy**.

### الخطوة 4: ربط الـ Worker بالتطبيق دون إعادة بناء الـ APK
1. افتح تطبيق VYORA (`app-release.apk`) بحساب الأدمن.
2. اذهب إلى: **لوحة تحكم المدير ← الإعدادات ← رابط خادم التوقيع**.
3. الصق رابط الـ Worker المنشور (`https://vyora-b2-signer.<subdomain>.workers.dev`) واضغط **حفظ**.
4. لتفعيل **التخزين الاحتياطي (VYORA Cloud Storage)** تلقائياً عند امتلاء الأساسي: أضف قاعدة من نوع **VYORA Backup** في قسم قواعد التخزين وأدخل رابط الـ Worker، بينما يبقى مفتاح `VYORA_BACKUP_API_KEY` محفوظاً على الخادم فقط ولا يدخل ملفات الـ APK أبداً.
