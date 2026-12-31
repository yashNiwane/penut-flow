# Keep JNI bridge class and native methods intact
-keep class com.penutflow.app.engine.TinyAsrNative { *; }

# Keep AccessibilityService & OverlayService entrypoints
-keep public class com.penutflow.app.service.OverlayService
-keep public class com.penutflow.app.service.PenutAccessibilityService
