#ifndef AXIOM_THREAD_JNI_ENV_H
#define AXIOM_THREAD_JNI_ENV_H

#include <jni.h>
#include <cstdlib>

namespace axiom {
// Android has one JavaVM. JNIEnv belongs to its executing thread, not an account slot.
class ThreadJniAttachment final {
public:
    ThreadJniAttachment() = default;
    ThreadJniAttachment(const ThreadJniAttachment&) = delete;
    ThreadJniAttachment& operator=(const ThreadJniAttachment&) = delete;

    JNIEnv *get(JavaVM *vm) {
        if (vm == nullptr) std::abort();
        JNIEnv *env = nullptr;
        const jint status = vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
        if (status == JNI_OK && env != nullptr) return env;
        if (status != JNI_EDETACHED || vm->AttachCurrentThread(&env, nullptr) != JNI_OK || env == nullptr) {
            std::abort();
        }
        attachedVm = vm;
        return env;
    }

    ~ThreadJniAttachment() {
        if (attachedVm != nullptr) {
            JNIEnv *env = nullptr;
            if (attachedVm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK) {
                attachedVm->DetachCurrentThread();
            }
        }
    }

private:
    JavaVM *attachedVm = nullptr;
};

inline JNIEnv *currentThreadJniEnv(JavaVM *vm) {
    thread_local ThreadJniAttachment attachment;
    return attachment.get(vm);
}
}
#endif
