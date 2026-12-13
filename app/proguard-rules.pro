# AGP's optimized Android defaults retain manifest entry points (Application, Activity,
# NotificationListenerService, FileProvider) and framework callback overrides.
# AndroidX Compose, DataStore, core and ProfileInstaller ship their own consumer rules;
# do not blanket-keep their implementation, which would defeat realistic R8 measurement.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Explicitly preserve the OS-created listener and widget host callbacks for OEM frameworks.
-keep,allowoptimization class org.openminimal.launcher.system.LauncherNotificationListener {
    public <init>();
}
-keepclassmembers,allowoptimization class org.openminimal.launcher.widget.WidgetViewHost {
    public void onProvidersChanged();
    public void onProviderChanged(int, android.appwidget.AppWidgetProviderInfo);
}

# BackupCodec invokes platform org.json APIs directly; no model reflection or Gson rules
# are needed. org.json belongs to android.jar and is never shrunk into the APK.
# FileProvider paths are referenced by manifest XML; resource shrinking retains that graph.
