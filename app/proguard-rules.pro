# libVimeEngine.so binds to NativeEngine by its JNI symbol names
# (Java_com_voltline_vime_engine_NativeEngine_*) and calls back the static
# onUpdate(String) by name from jni.c, so the class keeps its name and members.
-keep class com.voltline.vime.engine.NativeEngine { *; }

# The input method service, job service and activity are named in the
# manifest; AAPT's generated rules keep those. Nothing else is reached by
# reflection.
