# VYORA Self-Hosted Live Stack (Supabase + LiveKit SFU)

حزمة استضافة ذاتية مفتوحة المصدر بالكامل لفصل نظام البث المباشر في **VYORA** عن Firebase:
- **PostgreSQL 16 + PostgREST + Supabase Realtime**: لبيانات البث المباشر والتعليقات والهدايا وتحديات PK فقط.
- **LiveKit SFU (Apache 2.0) + TURN**: لنقل الفيديو والصوت بتكلفة خادم منخفضة وقابلية توسع دون حدود مصطنعة.
- **vyora-live-bridge**: جسر آمن يتحقق من رمز مصادقة Firebase ويعالج الهدايا وعمولات الوكالات ذرياً على Firestore دون نقل المحافظ أو المستخدمين أو الفيديوهات خارج Firebase.

## خطوات التشغيل السريع
1. انسخ `.env.example` إلى `.env` واملأ كلمات المرور ومفاتيح JWT وLiveKit وحساب خدمة Firebase للجسر المالي.
2. شغّل الحزمة:
   ```bash
   docker compose up -d --build
   ```
3. (اختياري) لنقل بيانات البث المباشر السابقة فقط من Firestore إلى PostgreSQL دون أي مساس بـ `users` أو `videos`:
   ```bash
   cd live-bridge
   npm install
   npm run migrate:dry
   npm run migrate
   ```
4. ضع الروابط والمفاتيح العامة في **Secrets panel** في AI Studio:
   - `SUPABASE_LIVE_URL=https://live.your-domain.com`
   - `SUPABASE_LIVE_ANON_KEY=<SUPABASE_ANON_KEY>`
   - `LIVEKIT_WS_URL=wss://live.your-domain.com/livekit`
