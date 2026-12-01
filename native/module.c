/* Каждая библиотека содержит JAR одного модуля с Java-контроллерами.
   Имена экспортов совпадают с journal.menu.entry. Заголовок создаёт tools/build.py. */
#include <jni.h>
#include "module_data.h"

JNIEXPORT jbyteArray JNICALL FEATURE_ENTRY(JNIEnv *env) {
    jbyteArray result = (*env)->NewByteArray(env, sizeof(feature_jar));
    if (result != NULL)
        (*env)->SetByteArrayRegion(env, result, 0, sizeof(feature_jar), (const jbyte *) feature_jar);
    return result;
}

JNIEXPORT jbyteArray JNICALL JNI_ENTRY(JNIEnv *env, jclass owner) {
    (void) owner;
    return FEATURE_ENTRY(env);
}
