# Home Online

## چۆن APK دروست بکەیت

### ڕێگای ١: GitHub (بێ Android Studio)
1. لە github.com ریپۆیەکی نوێ دروست بکە (Private یان Public).
2. هەموو ناوەڕۆکی ئەم فۆڵدەرە (بەتایبەت `.github` و `app/homeonline.jks`) بخەرە ناو ریپۆکە.
3. بچۆ بۆ تابی **Actions** ← **Build APK** ← چاوەڕێ بکە (٤-٦ خولەک).
4. لە خوارەوەی ئەو run ە، لە **Artifacts** فایلی `HomeOnline-APK` دابەزێنە ← zip بکەرەوە ← `app-release.apk`.

### ڕێگای ٢: Android Studio
1. فۆڵدەرەکە بکەرەوە (Open) ← چاوەڕێ بکە Sync تەواو بێت.
2. Build ← Build Bundle(s)/APK(s) ← Build APK(s).
3. APK لە `app/build/outputs/apk/release/` دەبێت.

## ئاگاداری
- فایلی `app/homeonline.jks` کلیلی واژووکردنە. ئەگەر بیگۆڕیت یان ون بێت، ANDROID_ID ی مۆبایلەکان دەگۆڕێت و یوزەرەکان دەگۆڕدرێن.
- دەربارە: دەقەکەی لە `app/src/main/res/values/strings.xml` ە (about_text).
