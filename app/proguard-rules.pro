# ML Kit finds these by name and calls their constructor. Its own rules keep only the classes, and without the
# constructor the barcode scanner crashes as soon as the camera opens.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
