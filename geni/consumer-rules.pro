# Rules the :geni module adds to the app's R8 configuration.

# The app log names the screens the user goes through (app.familygem.geni.log.Breadcrumbs): fragments keep their class names.
# Activities keep theirs already, being in the manifest. Stack traces in reports still need the build's mapping.txt to retrace.
-keepnames class * extends androidx.fragment.app.Fragment
