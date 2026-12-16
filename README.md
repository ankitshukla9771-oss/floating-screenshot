# Floating Screenshot (Android)

Floating कैमरा बटन से किसी भी नॉर्मल ऐप का screenshot लेने वाली ऐप। Root नहीं चाहिए। Android 10 या उससे नया।

## GitHub से APK बनाना
1. GitHub पर नई repo बनाएँ।
2. "Add file > Upload files" से इस ZIP की **सारी फ़ाइलें और फ़ोल्डर** upload करें (`.github` फ़ोल्डर भी)।
3. **Actions** टैब खोलें > "Build APK" पूरा होने दें (3-5 मिनट)।
4. पूरे हुए run को खोलें, नीचे **Artifacts** में `FloatingScreenshot-APK` डाउनलोड करें, ZIP खोलें, `app-debug.apk` फ़ोन पर install करें।

## इस्तेमाल
1. ऐप खोलें > **Start**।
2. "Display over other apps" ऑन करें, वापस आकर फिर **Start** दबाएँ।
3. Capture permission में **Entire screen / पूरी स्क्रीन** चुनें।
4. कोई भी ऐप खोलें, नीला कैमरा बटन दबाएँ। बटन को खींचकर कहीं भी रख सकते हैं।
5. Screenshots: `Pictures/FloatingScreenshot` (Gallery में दिखेंगे)।

बंद करने के लिए ऐप में **Stop** दबाएँ।

नोट: जो ऐप्स जानबूझकर screenshot ब्लॉक करती हैं (FLAG_SECURE), उनमें ये काली स्क्रीन देगी।
