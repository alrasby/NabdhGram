# ربط NabdhGram الخاص مرة واحدة

استخدم حاسوبك الشخصي الموثوق وحساب Google المالك للمجلد. لا ترفع ملفات بيانات الاعتماد للمستودع ولا ترسلها في المحادثة.

## إعداد Google

1. أنشئ مشروعًا مخصّصًا في [Google Cloud](https://console.cloud.google.com/projectcreate) وفعّل [Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com) و[Google Picker API](https://console.cloud.google.com/apis/library/picker.googleapis.com) في المشروع نفسه.
2. في [Google Auth Platform](https://console.cloud.google.com/auth/overview) أكمل بيانات التطبيق وبريد الدعم. لحساب Gmail اختر External، وأضف في Data Access النطاق الوحيد `https://www.googleapis.com/auth/drive.file`. لا تضف صلاحية الوصول الكامل. استخدم تطبيقًا ومشروعًا مخصصين لم يسبق منحهما صلاحيات أخرى.
3. في Audience اختر Publish app للوصول إلى In production قبل إصدار التفويض الدائم. في وضع Testing قد ينتهي رمز التجديد بعد سبعة أيام. لا ينشر ذلك ملفاتك أو مجلدك. إذا طلب Google إجراءات تحقق فاتبعها.
4. في [Clients](https://console.cloud.google.com/auth/clients) أنشئ OAuth client ID من نوع Web application. ضع `http://localhost:8765` في Authorized JavaScript origins و`http://localhost:8765/callback` في Authorized redirect URIs. نزّل ملف JSON واحفظه خارج المستودع.
5. في [Credentials](https://console.cloud.google.com/apis/credentials) أنشئ API key في المشروع نفسه. قيّده بموقع `http://localhost:8765/*` وبخدمة Google Picker API فقط. هذا المفتاح مخصص لواجهة الاختيار.

## التوصيل

1. ثبّت [Python 3.11 أو أحدث](https://www.python.org/downloads/) و[GitHub CLI](https://cli.github.com/). افتح الطرفية من مجلد أداة الإعداد بعد فك الضغط، أو من مجلد .github في نسخة موثوقة من المستودع.
2. شغّل `gh auth login --hostname github.com --web` بحساب يملك صلاحية إدارة أسرار alrasby/NabdhGram. تأكد من الحساب عبر `gh auth status`.
3. شغّل الأمر التالي واستبدل المسار بمكان ملف JSON الحقيقي. في ويندوز يمكنك استخدام py بدل python3.

```sh
python3 setup_drive.py "/path/to/client_secret.json"
```

4. أدخل مفتاح Picker عندما تطلبه الأداة محليًا. لن يظهر على الشاشة. وافق على التفويض بحساب المالك، واختر مجلد NabdhGram الخاص ثم الملف `nabdhgram-release-v74369-13.4.6.apk` داخله. أغلِق التبويب بعد ظهور رسالة نجاح الحفظ.
5. تتحقق الأداة من تجديد الرمز ومطابقة المجلد وخصوصية الملف وبصمته ثم تحفظ الإعداد باسم NABDH_DRIVE_OAUTH عبر GitHub CLI. لا تطبع رمز التجديد. إن فشلت الخطوة ألغِ وصول التطبيق من حساب Google قبل تكرار التفويض عند الحاجة.
6. شغّل [Verify private Drive connection](https://github.com/alrasby/NabdhGram/actions/workflows/verify-private-drive.yml) على main من Run workflow أو نفّذ الأمر أدناه. لا يبني الفحص تطبيقًا ولا يستخدم مفتاح التوقيع.

```sh
gh workflow run verify-private-drive.yml --repo alrasby/NabdhGram --ref main
```

بعد نجاح الربط، ألغِ تفويض OAuth Playground القديم من [اتصالات حساب Google](https://myaccount.google.com/connections)، وأزل فقط NABDH_DRIVE_TOKEN وNABDH_DRIVE_BASELINE_ID القديمين من أسرار المستودع عند عدم الحاجة إليهما. لا تحذف NABDH_DRIVE_OAUTH ولا أسرار التوقيع.

## حدود الوصول والتشغيل

تمنح Google صلاحية drive.file للعناصر المختارة وما ينشئه التطبيق، ولا توفر نطاق OAuth محصورًا بشجرة مجلد. يتحقق المسار من معرّف المجلد المثبت وملكيته وخصوصيته ومن الأب المباشر للملفات. لا تختَر عناصر إضافية لهذا التطبيق. قد يتطلب إلغاء التفويض أو انتهاء صلاحية رمز التجديد أو تغيير سياسات الحساب موافقة جديدة.

لإصدار هاتف خاص اختر candidate_only على main وحدد expected_sha وفحص Android المطابق في android_validation_run. اترك مدخلي الترقية فارغين لاستخدام الأساس المثبت. يجب أن يتجاوز رقم النسخة الجديدة 74369. تُحفظ ملفات APK و.sha256 و.json بأسماء خاصة بكل نسخة. يسجل JSON بصمة الملف والشهادة والالتزام والتشغيل وبصمة أساس الترقية. يبقى 74369 أساسًا حتى اعتماد نسخة أخرى صراحةً. النسخة الاحتياطية المشفّرة في Actions مدتها 14 يومًا. مفتاح الاسترداد منفصل عن مفتاح التوقيع ولا تتضمنه هذه الحزمة.
