# Gemini Phone Agent (Personal Autonomous Android AI Assistant)

यह एक **पर्सनल यूज़ Android ऐप** प्रोजेक्ट है जो आपकी **Gemini API Key** और **Android AccessibilityService** की मदद से बोलकर या लिखकर आपका फ़ोन चलाता है—ऐप खोलना, स्क्रॉल करना, क्लिक करना, टाइप करना, शर्त पूरी होने तक काम जारी रखना, और किसी भी समय **बीच में तुरंत रुकना (3-Layer STOP)**।

---

## तरीका 1: बिना लैपटॉप के फ़्री में APK बनाएं (GitHub Actions — सबसे आसान)

1. [GitHub.com](https://github.com) पर लॉग इन करें और एक नया **Private** या **Public** Repository बनाएं (जैसे `GeminiPhoneAgent`)।
2. इस ZIP फ़ाइल को Extract करें और अंदर की सारी फ़ाइलें (`.github` फ़ोल्डर सहित) अपने GitHub Repository में अपलोड (Push) कर दें।
3. Repository के ऊपर **Actions** टैब पर क्लिक करें → **Build Debug APK** वर्कफ़्लो अपने-आप चलेगा (या **Run workflow** बटन दबाएं)।
4. लगभग 3–5 मिनट में बिल्ड पूरा हो जाएगा। बिल्ड पर क्लिक करें और नीचे **Artifacts** से `GeminiPhoneAgent-debug-apk` डाउनलोड करें।
5. डाउनलोड की गई ZIP के अंदर `app-debug.apk` मिलेगी—उसे अपने Android फ़ोन में इंस्टॉल कर लें।

## तरीका 2: Android Studio से APK बनाएं (PC/Laptop)

1. इस ZIP को Extract करें।
2. **Android Studio** खोलें → **Open** → `GeminiPhoneAgent` फ़ोल्डर चुनें।
3. Gradle Sync पूरा होने दें।
4. ऊपर मेन्यू में **Build → Build Bundle(s) / APK(s) → Build APK(s)** पर क्लिक करें।
5. तैयार APK आपको `app/build/outputs/apk/debug/app-debug.apk` में मिल जाएगी।

---

## फ़ोन में सेटअप कैसे करें

1. ऐप खोलें और ऊपर **Settings (⚙️)** में जाकर [Google AI Studio](https://aistudio.google.com/) से मिली अपनी **Gemini API Key** पेस्ट करके Save करें।
2. होम स्क्रीन पर दिखने वाली चारों अनुमतियाँ (Permissions) चालू करें:
   - **Accessibility Service:** Settings → Accessibility → Installed apps → **Gemini Phone Agent** → ON
   - **Display Over Other Apps:** Allow (हर ऐप के ऊपर लाल STOP बटन दिखाने के लिए)
   - **Microphone:** Allow (हिंदी/Hinglish वॉइस कमांड के लिए)
   - **Notifications:** Allow (नोटिफ़िकेशन बार से STOP करने के लिए)
3. अब माइक बटन दबाएं या कमांड लिखें और **Start Agent** दबा दें।

### बीच में रोकने के 3 तरीके (Instant STOP)
- स्क्रीन के कोने में दिख रहे **लाल STOP बटन** पर टैप करें।
- ऊपर नोटिफ़िकेशन बार में **STOP AGENT** दबाएं।
- या फ़ोन का **Volume Down** बटन दबाएं (एजेंट चलते समय तुरंत रुक जाएगा)।

### उदाहरण कमांड
- `"YouTube खोलो, UPSC History सर्च करो और जब तक 1 घंटे से लंबा वीडियो न मिले तब तक नीचे स्क्रॉल करो, मिलते ही क्लिक कर दो"`
- `"Settings खोलो और Wi-Fi सेटिंग तक जाओ"`
- `"Chrome खोलो और आज का मौसम सर्च करो"`

> **नोट:** यह ऐप केवल निजी इस्तेमाल (sideloaded APK) के लिए बनाया गया है। सुरक्षा के लिए इसमें UPI/बैंकिंग ऐप्स (GPay, PhonePe, Paytm) का डिफ़ॉल्ट ब्लॉक और Max Steps सीमा दी गई है।
