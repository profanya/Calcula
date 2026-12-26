#include <jni.h>

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_expressivecalculator_NativeBridge_version(JNIEnv* env, jobject) {
    return env->NewStringUTF("1.0");
}