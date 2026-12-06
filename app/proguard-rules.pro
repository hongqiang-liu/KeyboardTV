# KeyboardTV M0 has no native/reflection-heavy code yet.
# Keep the IME service and XML-instantiated views when minification is enabled later.
-keep class com.keyboardtv.ime.service.TvImeService { *; }
-keep class com.keyboardtv.ime.TvKeyboardView { *; }
-keep class com.keyboardtv.ime.voice.** { *; }
