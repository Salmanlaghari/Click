# Click Browser — R8/ProGuard rules (release builds run with minify + shrinkResources).
#
# Play DEX-optimization requirement (15 Feb 2027): apps with >10 MB DEX need
# >=25% optimization, shrinking AND obfuscation coverage each. Every broad
# `-keep ... { *; }` blocks all three for that class, so keeps here are kept
# as narrow as runtime behavior allows. Libraries (OkHttp, DataStore,
# AndroidX WebKit, ML Kit, Media3) ship their own consumer rules for their
# reflection entry points — do not duplicate them as blanket keeps.

# WebView JavascriptInterface bridges: JS calls @JavascriptInterface methods
# BY NAME via addJavascriptInterface, so the annotated method names must
# survive. That is the only name-based contract — JS reaches the bridge via
# the string name given to addJavascriptInterface, not the class name, and
# un-annotated members are unreachable from JS. Bridge classes themselves are
# instantiated from Kotlin, so reachability keeps them; no class keep needed.
# (Currently WebRtcTestBridge is the @JavascriptInterface user; DevTools/
# userscript/password bridges use GeckoView WebExtensions/WebMessageListener,
# not addJavascriptInterface. The matcher stays `class *` on purpose: it is
# scoped by the annotation, so it only ever keeps annotated methods, and it
# also covers any library/future bridge outside the engine package.)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Manifest-declared components: the framework instantiates these by the class
# name in the manifest, so keep the class name + no-arg constructor. Members
# are dispatched through framework supertypes (Application/Service/Receiver
# lifecycle overrides), which R8 preserves — `{ *; }` would needlessly block
# shrinking/obfuscation of every member. These are standard components with
# no reflective public-method entry points beyond framework lifecycle; if one
# is ever added, keep that exact method here, not `{ *; }`.
-keep class com.click.browser.ClickApplication {
    public <init>();
}
-keep class com.click.browser.engine.V9VpnService {
    public <init>();
}
-keep class com.click.browser.engine.ClickDownloadActionReceiver {
    public <init>();
}

# Background work: WorkManager instantiates workers by stored class name via
# reflection (names persist in its database across updates), so the exact
# constructor must survive. Already minimal — do not widen, do not remove.
-keep class com.click.browser.engine.NewsNotificationWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.click.browser.engine.ClickDownloadWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Deliberately NO keeps for:
# - BuildConfig: generated, referenced internally, constants inlined by R8.
# - V9Engine: plain Kotlin object, no JNI/native/reflection entry points;
#   reachability from ClickApplication keeps what is used.
# - VoiceInputListener: SpeechRecognizer dispatches through the
#   RecognitionListener interface; R8 preserves override dispatch.
# - ML Kit Translation classes: ML Kit AARs ship consumer rules with the
#   precise keeps their internals need.
