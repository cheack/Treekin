# Rules the :geni module adds to the app's R8 configuration.

# The app log names the screens the user goes through (app.familygem.geni.log.Breadcrumbs): fragments keep their class names.
# Activities keep theirs already, being in the manifest. Stack traces in reports still need the build's mapping.txt to retrace.
-keepnames class * extends androidx.fragment.app.Fragment

# Gson fills and reads these classes by their field names: Geni's answers and the stored versions of profiles and unions.
# Without this a minified build gets every profile empty (no sign-in, no sync). A class used with Gson belongs here.
-keepattributes Signature, *Annotation*
-keep class app.familygem.geni.api.GeniDate, app.familygem.geni.api.GeniLocation, app.familygem.geni.api.GeniEvent { <init>(...); <fields>; }
-keep class app.familygem.geni.api.GeniProfile, app.familygem.geni.api.GeniUnion { <init>(...); <fields>; }
-keep class app.familygem.geni.api.RawPhoto, app.familygem.geni.api.RawDocument, app.familygem.geni.api.RawVideo { <init>(...); <fields>; }

# The unsaved forms, kept over a restart of the process as JSON (in the app module: EditProfileViewModel, EventEditorHost)
-keep class app.familygem.geni.edit.EditState, app.familygem.geni.edit.*Draft, app.familygem.geni.edit.DatePoint { <init>(...); <fields>; }
-keep enum app.familygem.geni.edit.** { *; }
