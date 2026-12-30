import os, shutil
base = 'android/app/src/main/'
for f in ('MainActivity.kt', 'Lock.kt'):
    shutil.copy('native/' + f, base + 'kotlin/com/noor/noor/' + f)
os.makedirs(base + 'res/xml', exist_ok=True)
open(base + 'res/xml/lock.xml', 'w').write('<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android" android:accessibilityEventTypes="typeWindowStateChanged" android:accessibilityFeedbackType="feedbackGeneric" android:notificationTimeout="200"/>')
p = base + 'AndroidManifest.xml'
s = open(p).read().replace('android:label="noor"', 'android:label="نور"')
s = s.replace('<application', '<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>\n<queries><intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent></queries>\n<application', 1)
s = s.replace('</application>', '''<activity android:name=".LockActivity" android:exported="false" android:excludeFromRecents="true" android:launchMode="singleTask" android:taskAffinity=""/>
<service android:name=".LockService" android:label="نور" android:exported="true" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
<intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter>
<meta-data android:name="android.accessibilityservice" android:resource="@xml/lock"/>
</service>
</application>''')
open(p, 'w').write(s)
