//
// Created by mrxenginner on 14/07/2025.
//

#include "common.h"
#include "JavaWrapper.h"

#if defined ANDROID

extern "C" JavaVM *javaVM;

JNIEnv* CJavaWrapper::GetEnv() {

    JNIEnv* env = NULL;

    int getEnvStat = javaVM->GetEnv((void**)&env, JNI_VERSION_1_6);

    if (getEnvStat == JNI_EDETACHED) {
        debug("GetEnv: not attached");
        if (javaVM->AttachCurrentThread(&env, NULL) != 0) {
            debug("Failed to attach");
            return NULL;
        }
    }

    if (getEnvStat == JNI_EVERSION) {
        debug("GetEnv: version not supported");
        return NULL;
    }

    if (getEnvStat == JNI_ERR) {
        debug("GetEnv: JNI_ERR");
        return NULL;
    }
    return env;
}

void CJavaWrapper::ExitGame() {

    JNIEnv* env = GetEnv();

    if (!env) {
        debug("No env");
        return;
    }

    env->CallVoidMethod(this->activity, this->s_ExitGame);
}

void CJavaWrapper::SpeakVietnamese(const char* utf8Text) {
    if (!utf8Text || !utf8Text[0] || !s_SpeakVietnamese || !activity) return;
    JNIEnv* env = GetEnv();
    if (!env) return;
    jstring jText = env->NewStringUTF(utf8Text);
    if (jText) {
        env->CallVoidMethod(this->activity, this->s_SpeakVietnamese, jText);
        if (env->ExceptionCheck()) {
            env->ExceptionDescribe();
            env->ExceptionClear();
        }
        env->DeleteLocalRef(jText);
    }
}

void CJavaWrapper::StopVietnameseTts() {
    if (!s_StopVietnameseTts || !activity) return;
    JNIEnv* env = GetEnv();
    if (!env) return;
    env->CallVoidMethod(this->activity, this->s_StopVietnameseTts);
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
    }
}

CJavaWrapper::CJavaWrapper(JNIEnv *env, jobject activity) {
    this->activity = env->NewGlobalRef(activity);
    this->s_ExitGame = nullptr;
    this->s_SpeakVietnamese = nullptr;
    this->s_StopVietnameseTts = nullptr;

    jclass nvEventClass = env->GetObjectClass(activity);

    if (!nvEventClass) {
        debug("nvEventClass null");
        return;
    }

    s_ExitGame = env->GetMethodID(nvEventClass, "exitGame", "()V");
    if (env->ExceptionCheck()) env->ExceptionClear();

    s_SpeakVietnamese = env->GetMethodID(nvEventClass, "speakVietnamese", "(Ljava/lang/String;)V");
    if (env->ExceptionCheck()) env->ExceptionClear();

    s_StopVietnameseTts = env->GetMethodID(nvEventClass, "stopVietnameseTts", "()V");
    if (env->ExceptionCheck()) env->ExceptionClear();

    env->DeleteLocalRef(nvEventClass);
    env->DeleteLocalRef(activity);
}

CJavaWrapper::~CJavaWrapper() {
    JNIEnv* pEnv = GetEnv();
    if (pEnv) {
        pEnv->DeleteGlobalRef(this->activity);
    }
}

CJavaWrapper* g_pJavaWrapper = nullptr;
#endif