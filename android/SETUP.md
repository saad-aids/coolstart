# Android app setup (phone)

1. Android Studio > New Project > Empty Activity.
   Name: ColdStart. Package: com.zerocrank.coldstart. Save to D:\coldstart\android.
   Let the first sync finish.

2. Copy the four .kt files into app/src/main/java/com/zerocrank/coldstart/
   (replace MainActivity.kt).

3. app/src/main/AndroidManifest.xml, above <application>:

       <uses-permission android:name="android.permission.INTERNET" />
       <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

4. app/build.gradle.kts

   Very first line:

       import java.util.Properties

   After the plugins { } block:

       val localProps = Properties().apply {
           val f = rootProject.file("local.properties")
           if (f.exists()) f.inputStream().use { load(it) }
       }

   Inside android { defaultConfig { } }:

       buildConfigField("String", "API_BASE_URL", "\"${localProps.getProperty("coldstart.baseUrl", "")}\"")
       buildConfigField("String", "API_KEY", "\"${localProps.getProperty("coldstart.apiKey", "")}\"")

   Inside android { buildFeatures { } } add:

       buildConfig = true

5. android/local.properties (keep the sdk.dir line, add these; never commit this file):

       coldstart.baseUrl=https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/
       coldstart.apiKey=PASTE_THE_KEY_VALUE

   Use the key VALUE, not the key ID:
   aws apigateway get-api-key --api-key vpx5khkg07 --include-value --region ap-south-1 --query value --output text

6. Sync Gradle, then Run.
