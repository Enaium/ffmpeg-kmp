/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * JNI bridge for cn.enaium.ffmpeg.native.FFmpegJni. Every function forwards
 * to the C shim in ffmpeg_kmp.c; handles are jlong-cast pointers.
 */

#include <jni.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>

#include "ffmpeg_kmp.h"

#define JNI_FN(name) Java_cn_enaium_ffmpeg_native_FFmpegJni_##name

static void *from_handle(jlong handle) { return (void *)(intptr_t)handle; }
static jlong to_handle(const void *pointer) { return (jlong)(intptr_t)pointer; }

static const char *get_utf(JNIEnv *env, jstring value) {
    return value ? (*env)->GetStringUTFChars(env, value, NULL) : NULL;
}

static void release_utf(JNIEnv *env, jstring value, const char *chars) {
    if (value && chars) (*env)->ReleaseStringUTFChars(env, value, chars);
}

static jstring new_string(JNIEnv *env, const char *value) {
    return value ? (*env)->NewStringUTF(env, value) : NULL;
}

#if defined(__ANDROID__)
int fk_jni_set_java_vm(void *vm);

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)reserved;
    if (vm) fk_jni_set_java_vm(vm);
    return JNI_VERSION_1_6;
}
#endif

/* ==================== Custom AVIO callbacks ==================== */

typedef struct fk_avio_jni {
    JavaVM *vm;
    jobject read;
    jmethodID read_method;
    jobject write;
    jmethodID write_method;
    jobject seek;
    jmethodID seek_method;
} fk_avio_jni;

static JNIEnv *fk_jni_env(fk_avio_jni *state, int *attached) {
    *attached = 0;
    if (!state || !state->vm) return NULL;
    JNIEnv *env = NULL;
    jint result = (*state->vm)->GetEnv(state->vm, (void **)&env, JNI_VERSION_1_6);
    if (result == JNI_EDETACHED) {
#ifdef __ANDROID__
        if ((*state->vm)->AttachCurrentThread(state->vm, &env, NULL) != JNI_OK) {
#else
        if ((*state->vm)->AttachCurrentThread(state->vm, (void **)&env, NULL) != JNI_OK) {
#endif
            return NULL;
        }
        *attached = 1;
    } else if (result != JNI_OK) {
        return NULL;
    }
    return env;
}

static int fk_jni_avio_read(void *opaque, uint8_t *buf, int buf_size) {
    fk_avio_jni *state = opaque;
    if (!state || !state->read || !buf || buf_size < 0) return fk_error_eio();
    int attached = 0;
    JNIEnv *env = fk_jni_env(state, &attached);
    if (!env) return fk_error_eio();
    jbyteArray array = (*env)->NewByteArray(env, buf_size);
    if (!array) {
        (*env)->ExceptionClear(env);
        if (attached) (*state->vm)->DetachCurrentThread(state->vm);
        return fk_error_eio();
    }
    int result = (int)(*env)->CallIntMethod(env, state->read, state->read_method, array);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        result = fk_error_eio();
    } else if (result > 0) {
        if (result > buf_size) result = buf_size;
        (*env)->GetByteArrayRegion(env, array, 0, result, (jbyte *)buf);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            result = fk_error_eio();
        }
    }
    (*env)->DeleteLocalRef(env, array);
    if (attached) (*state->vm)->DetachCurrentThread(state->vm);
    return result;
}

static int fk_jni_avio_write(void *opaque, const uint8_t *buf, int buf_size) {
    fk_avio_jni *state = opaque;
    if (!state || !state->write || !buf || buf_size < 0) return fk_error_eio();
    int attached = 0;
    JNIEnv *env = fk_jni_env(state, &attached);
    if (!env) return fk_error_eio();
    jbyteArray array = (*env)->NewByteArray(env, buf_size);
    if (!array) {
        (*env)->ExceptionClear(env);
        if (attached) (*state->vm)->DetachCurrentThread(state->vm);
        return fk_error_eio();
    }
    (*env)->SetByteArrayRegion(env, array, 0, buf_size, (const jbyte *)buf);
    int result;
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        result = fk_error_eio();
    } else {
        result = (int)(*env)->CallIntMethod(env, state->write, state->write_method, array);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            result = fk_error_eio();
        }
    }
    (*env)->DeleteLocalRef(env, array);
    if (attached) (*state->vm)->DetachCurrentThread(state->vm);
    return result;
}

static fk_i64 fk_jni_avio_seek(void *opaque, fk_i64 offset, int whence) {
    fk_avio_jni *state = opaque;
    if (!state || !state->seek) return fk_error_eio();
    int attached = 0;
    JNIEnv *env = fk_jni_env(state, &attached);
    if (!env) return fk_error_eio();
    jlong result = (*env)->CallLongMethod(
        env,
        state->seek,
        state->seek_method,
        (jlong)offset,
        (jint)whence);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        result = fk_error_eio();
    }
    if (attached) (*state->vm)->DetachCurrentThread(state->vm);
    return (fk_i64)result;
}

static bool fk_jni_cache_callback(
    JNIEnv *env,
    jobject callback,
    const char *name,
    const char *signature,
    jobject *global,
    jmethodID *method) {
    if (!callback) return true;
    jclass cls = (*env)->GetObjectClass(env, callback);
    if (!cls) return false;
    jmethodID id = (*env)->GetMethodID(env, cls, name, signature);
    (*env)->DeleteLocalRef(env, cls);
    if (!id) {
        (*env)->ExceptionClear(env);
        return false;
    }
    jobject ref = (*env)->NewGlobalRef(env, callback);
    if (!ref) return false;
    *global = ref;
    *method = id;
    return true;
}

static void fk_jni_release_avio(JNIEnv *env, fk_avio_jni *state) {
    if (!state) return;
    if (state->read) (*env)->DeleteGlobalRef(env, state->read);
    if (state->write) (*env)->DeleteGlobalRef(env, state->write);
    if (state->seek) (*env)->DeleteGlobalRef(env, state->seek);
    free(state);
}

/* ==================== Versions ==================== */

JNIEXPORT jstring JNICALL JNI_FN(versionInfo)(JNIEnv *env, jobject self) {
    (void)self;
    return new_string(env, fk_version_info());
}

JNIEXPORT jstring JNICALL JNI_FN(configuration)(JNIEnv *env, jobject self) {
    (void)self;
    return new_string(env, fk_configuration());
}

JNIEXPORT jstring JNICALL JNI_FN(license)(JNIEnv *env, jobject self) {
    (void)self;
    return new_string(env, fk_license());
}

JNIEXPORT jint JNICALL JNI_FN(lastError)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_last_error();
}

JNIEXPORT jint JNICALL JNI_FN(avutilVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_avutil_version();
}

JNIEXPORT jint JNICALL JNI_FN(avcodecVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_avcodec_version();
}

JNIEXPORT jint JNICALL JNI_FN(avformatVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_avformat_version();
}

JNIEXPORT jint JNICALL JNI_FN(avfilterVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_avfilter_version();
}

JNIEXPORT jint JNICALL JNI_FN(swscaleVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_swscale_version();
}

JNIEXPORT jint JNICALL JNI_FN(swresampleVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_swresample_version();
}

JNIEXPORT jint JNICALL JNI_FN(avdeviceVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)fk_avdevice_version();
}

/* ==================== libavutil ==================== */

JNIEXPORT jint JNICALL JNI_FN(logLevel)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_log_level();
}

JNIEXPORT void JNICALL JNI_FN(setLogLevel)(JNIEnv *env, jobject self, jint level) {
    (void)env;
    (void)self;
    fk_log_set_level(level);
}

JNIEXPORT void JNICALL JNI_FN(logMessage)(JNIEnv *env, jobject self, jint level, jstring message) {
    (void)self;
    const char *chars = get_utf(env, message);
    fk_log_message(level, chars);
    release_utf(env, message, chars);
}

JNIEXPORT jint JNICALL JNI_FN(errorEagain)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_error_eagain();
}

JNIEXPORT jint JNICALL JNI_FN(errorEof)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_error_eof();
}

JNIEXPORT jint JNICALL JNI_FN(errorEio)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_error_eio();
}

JNIEXPORT jstring JNICALL JNI_FN(errorString)(JNIEnv *env, jobject self, jint error) {
    (void)self;
    return new_string(env, fk_error_string(error));
}

JNIEXPORT jstring JNICALL JNI_FN(pixFmtName)(JNIEnv *env, jobject self, jint format) {
    (void)self;
    return new_string(env, fk_pix_fmt_name(format));
}

JNIEXPORT jint JNICALL JNI_FN(pixFmtGet)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    int result = fk_pix_fmt_get(chars);
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(sampleFmtName)(JNIEnv *env, jobject self, jint format) {
    (void)self;
    return new_string(env, fk_sample_fmt_name(format));
}

JNIEXPORT jint JNICALL JNI_FN(sampleFmtGet)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    int result = fk_sample_fmt_get(chars);
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(sampleFmtBytes)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_sample_fmt_bytes(format);
}

JNIEXPORT jlong JNICALL JNI_FN(dictCreate)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_dict_create());
}

JNIEXPORT void JNICALL JNI_FN(dictFree)(JNIEnv *env, jobject self, jlong dict) {
    (void)env;
    (void)self;
    fk_dict_free(from_handle(dict));
}

JNIEXPORT jint JNICALL JNI_FN(dictSet)(JNIEnv *env, jobject self, jlong dict, jstring key,
                                         jstring value) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    const char *value_chars = get_utf(env, value);
    int result = fk_dict_set(from_handle(dict), key_chars, value_chars);
    release_utf(env, value, value_chars);
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(dictSetInt)(JNIEnv *env, jobject self, jlong dict, jstring key,
                                           jlong value) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    int result = fk_dict_set_int(from_handle(dict), key_chars, value);
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(dictGet)(JNIEnv *env, jobject self, jlong dict, jstring key) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    jstring result = new_string(env, fk_dict_get(from_handle(dict), key_chars));
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(dictGetInt)(JNIEnv *env, jobject self, jlong dict, jstring key,
                                            jlong fallback) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    jlong result = (jlong)fk_dict_get_int(from_handle(dict), key_chars, fallback);
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(dictCount)(JNIEnv *env, jobject self, jlong dict) {
    (void)env;
    (void)self;
    return fk_dict_count(from_handle(dict));
}

JNIEXPORT jlong JNICALL JNI_FN(frameAlloc)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_frame_alloc());
}

JNIEXPORT void JNICALL JNI_FN(frameFree)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    fk_frame_free(from_handle(frame));
}

JNIEXPORT void JNICALL JNI_FN(frameUnref)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    fk_frame_unref(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameRef)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    return fk_frame_ref(from_handle(dst), from_handle(src));
}

JNIEXPORT jint JNICALL JNI_FN(frameGetBuffer)(JNIEnv *env, jobject self, jlong frame, jint align) {
    (void)env;
    (void)self;
    return fk_frame_get_buffer(from_handle(frame), align);
}

JNIEXPORT jint JNICALL JNI_FN(frameMakeWritable)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_make_writable(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameSetVideo)(JNIEnv *env, jobject self, jlong frame, jint width,
                                              jint height, jint format) {
    (void)env;
    (void)self;
    return fk_frame_set_video(from_handle(frame), width, height, format);
}

JNIEXPORT jint JNICALL JNI_FN(frameSetAudio)(JNIEnv *env, jobject self, jlong frame,
                                              jint sampleRate, jint format, jint nbSamples,
                                              jint channels) {
    (void)env;
    (void)self;
    return fk_frame_set_audio(from_handle(frame), sampleRate, format, nbSamples, channels);
}

JNIEXPORT jint JNICALL JNI_FN(frameWidth)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_width(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameHeight)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_height(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameFormat)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_format(from_handle(frame));
}

JNIEXPORT jlong JNICALL JNI_FN(framePts)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return (jlong)fk_frame_get_pts(from_handle(frame));
}

JNIEXPORT void JNICALL JNI_FN(setFramePts)(JNIEnv *env, jobject self, jlong frame, jlong pts) {
    (void)env;
    (void)self;
    fk_frame_set_pts(from_handle(frame), pts);
}

JNIEXPORT jlong JNICALL JNI_FN(framePktDts)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return (jlong)fk_frame_get_pkt_dts(from_handle(frame));
}

JNIEXPORT jlong JNICALL JNI_FN(frameDuration)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return (jlong)fk_frame_get_duration(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameNbSamples)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_nb_samples(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameSampleRate)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_sample_rate(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameChannels)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_channels(from_handle(frame));
}

JNIEXPORT jboolean JNICALL JNI_FN(frameIsKey)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_is_key(from_handle(frame)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL JNI_FN(frameSampleAspectRatioNum)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_sample_aspect_ratio_num(from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(frameSampleAspectRatioDen)(JNIEnv *env, jobject self, jlong frame) {
    (void)env;
    (void)self;
    return fk_frame_get_sample_aspect_ratio_den(from_handle(frame));
}

JNIEXPORT void JNICALL JNI_FN(setFrameSampleAspectRatio)(JNIEnv *env, jobject self, jlong frame,
                                                          jint num, jint den) {
    (void)env;
    (void)self;
    fk_frame_set_sample_aspect_ratio(from_handle(frame), num, den);
}

JNIEXPORT jint JNICALL JNI_FN(frameLinesize)(JNIEnv *env, jobject self, jlong frame, jint plane) {
    (void)env;
    (void)self;
    return fk_frame_get_linesize(from_handle(frame), plane);
}

JNIEXPORT jint JNICALL JNI_FN(framePlaneSize)(JNIEnv *env, jobject self, jlong frame, jint plane) {
    (void)env;
    (void)self;
    return fk_frame_get_plane_size(from_handle(frame), plane);
}

JNIEXPORT jint JNICALL JNI_FN(frameCopyPlane)(JNIEnv *env, jobject self, jlong frame, jint plane,
                                               jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_frame_copy_plane(from_handle(frame), plane, (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(frameWritePlane)(JNIEnv *env, jobject self, jlong frame, jint plane,
                                                jbyteArray data) {
    (void)self;
    if (!data) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_frame_write_plane(from_handle(frame), plane, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(bufferAlloc)(JNIEnv *env, jobject self, jint size) {
    (void)env;
    (void)self;
    return to_handle(fk_buffer_alloc(size));
}

JNIEXPORT jlong JNICALL JNI_FN(bufferAllocZ)(JNIEnv *env, jobject self, jint size) {
    (void)env;
    (void)self;
    return to_handle(fk_buffer_allocz(size));
}

JNIEXPORT jlong JNICALL JNI_FN(bufferRef)(JNIEnv *env, jobject self, jlong ref) {
    (void)env;
    (void)self;
    return to_handle(fk_buffer_ref(from_handle(ref)));
}

JNIEXPORT void JNICALL JNI_FN(bufferUnref)(JNIEnv *env, jobject self, jlong ref) {
    (void)env;
    (void)self;
    fk_buffer_unref(from_handle(ref));
}

JNIEXPORT jboolean JNICALL JNI_FN(bufferIsWritable)(JNIEnv *env, jobject self, jlong ref) {
    (void)env;
    (void)self;
    return fk_buffer_is_writable(from_handle(ref)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL JNI_FN(bufferMakeWritable)(JNIEnv *env, jobject self, jlong ref) {
    (void)env;
    (void)self;
    return to_handle(fk_buffer_make_writable(from_handle(ref)));
}

JNIEXPORT jint JNICALL JNI_FN(bufferSize)(JNIEnv *env, jobject self, jlong ref) {
    (void)env;
    (void)self;
    return fk_buffer_get_size(from_handle(ref));
}

JNIEXPORT jint JNICALL JNI_FN(bufferCopyData)(JNIEnv *env, jobject self, jlong ref,
                                                jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_buffer_copy_data(from_handle(ref), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(bufferWriteData)(JNIEnv *env, jobject self, jlong ref,
                                                jbyteArray data) {
    (void)self;
    if (!data) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_buffer_write_data(from_handle(ref), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(channelLayoutCreate)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_channel_layout_create());
}

JNIEXPORT void JNICALL JNI_FN(channelLayoutFree)(JNIEnv *env, jobject self, jlong layout) {
    (void)env;
    (void)self;
    fk_channel_layout_free(from_handle(layout));
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutDefault)(JNIEnv *env, jobject self, jlong layout,
                                                      jint channels) {
    (void)env;
    (void)self;
    return fk_channel_layout_default(from_handle(layout), channels);
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutFromString)(JNIEnv *env, jobject self, jlong layout,
                                                        jstring value) {
    (void)self;
    const char *chars = get_utf(env, value);
    int result = fk_channel_layout_from_string(from_handle(layout), chars);
    release_utf(env, value, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutCopy)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    return fk_channel_layout_copy(from_handle(dst), from_handle(src));
}

JNIEXPORT jlong JNICALL JNI_FN(channelLayoutClone)(JNIEnv *env, jobject self, jlong src) {
    (void)env;
    (void)self;
    return to_handle(fk_channel_layout_clone(from_handle(src)));
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutCompare)(JNIEnv *env, jobject self, jlong a, jlong b) {
    (void)env;
    (void)self;
    return fk_channel_layout_compare(from_handle(a), from_handle(b));
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutChannels)(JNIEnv *env, jobject self, jlong layout) {
    (void)env;
    (void)self;
    return fk_channel_layout_get_channels(from_handle(layout));
}

JNIEXPORT jboolean JNICALL JNI_FN(channelLayoutIsValid)(JNIEnv *env, jobject self, jlong layout) {
    (void)env;
    (void)self;
    return fk_channel_layout_is_valid(from_handle(layout)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL JNI_FN(channelLayoutDescribe)(JNIEnv *env, jobject self, jlong layout) {
    (void)self;
    return new_string(env, fk_channel_layout_describe(from_handle(layout)));
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutChannelAt)(JNIEnv *env, jobject self, jlong layout,
                                                       jint index) {
    (void)env;
    (void)self;
    return fk_channel_layout_channel_at(from_handle(layout), index);
}

JNIEXPORT jint JNICALL JNI_FN(channelLayoutIndexOf)(JNIEnv *env, jobject self, jlong layout,
                                                     jint channel) {
    (void)env;
    (void)self;
    return fk_channel_layout_index_of_channel(from_handle(layout), channel);
}

JNIEXPORT jint JNICALL JNI_FN(imageBufferSize)(JNIEnv *env, jobject self, jint format, jint width,
                                                jint height, jint align) {
    (void)env;
    (void)self;
    return fk_image_get_buffer_size(format, width, height, align);
}

JNIEXPORT jint JNICALL JNI_FN(imageCheckSize)(JNIEnv *env, jobject self, jint width, jint height) {
    (void)env;
    (void)self;
    return fk_image_check_size(width, height);
}

JNIEXPORT jint JNICALL JNI_FN(imageLinesize)(JNIEnv *env, jobject self, jint format, jint width,
                                              jint plane) {
    (void)env;
    (void)self;
    return fk_image_get_linesize(format, width, plane);
}

JNIEXPORT jint JNICALL JNI_FN(imageBitsPerPixel)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_image_get_bits_per_pixel(format);
}

JNIEXPORT jint JNICALL JNI_FN(samplesBufferSize)(JNIEnv *env, jobject self, jint channels,
                                                  jint nbSamples, jint format, jint align) {
    (void)env;
    (void)self;
    return fk_samples_get_buffer_size(channels, nbSamples, format, align);
}

JNIEXPORT jboolean JNICALL JNI_FN(sampleFmtIsPlanar)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_sample_fmt_is_planar(format) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL JNI_FN(getPackedSampleFmt)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_get_packed_sample_fmt(format);
}

JNIEXPORT jint JNICALL JNI_FN(getPlanarSampleFmt)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_get_planar_sample_fmt(format);
}

JNIEXPORT jint JNICALL JNI_FN(optSet)(JNIEnv *env, jobject self, jlong obj, jstring name,
                                       jstring value) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    const char *value_chars = get_utf(env, value);
    int result = fk_opt_set(from_handle(obj), name_chars, value_chars);
    release_utf(env, value, value_chars);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(optGet)(JNIEnv *env, jobject self, jlong obj, jstring name) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    const char *value = fk_opt_get(from_handle(obj), name_chars);
    jstring result = new_string(env, value);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(optSetInt)(JNIEnv *env, jobject self, jlong obj, jstring name,
                                          jlong value) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    int result = fk_opt_set_int(from_handle(obj), name_chars, value);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(optGetInt)(JNIEnv *env, jobject self, jlong obj, jstring name,
                                           jlong fallback) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    jlong result = (jlong)fk_opt_get_int(from_handle(obj), name_chars, fallback);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(optSetDouble)(JNIEnv *env, jobject self, jlong obj, jstring name,
                                             jdouble value) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    int result = fk_opt_set_double(from_handle(obj), name_chars, value);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jdouble JNICALL JNI_FN(optGetDouble)(JNIEnv *env, jobject self, jlong obj, jstring name,
                                                jdouble fallback) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    jdouble result = fk_opt_get_double(from_handle(obj), name_chars, fallback);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT void JNICALL JNI_FN(optSetDefaults)(JNIEnv *env, jobject self, jlong obj) {
    (void)env;
    (void)self;
    fk_opt_set_defaults(from_handle(obj));
}

JNIEXPORT void JNICALL JNI_FN(optFree)(JNIEnv *env, jobject self, jlong obj) {
    (void)env;
    (void)self;
    fk_opt_free(from_handle(obj));
}

/* ==================== libavcodec ==================== */

JNIEXPORT jint JNICALL JNI_FN(avctxGetInt)(JNIEnv *env, jobject self, jlong ctx, jint field) {
    (void)env;
    (void)self;
    return fk_avctx_get_int(from_handle(ctx), field);
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetInt)(JNIEnv *env, jobject self, jlong ctx, jint field,
                                            jint value) {
    (void)env;
    (void)self;
    return fk_avctx_set_int(from_handle(ctx), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(avctxGetInt64)(JNIEnv *env, jobject self, jlong ctx, jint field) {
    (void)env;
    (void)self;
    return (jlong)fk_avctx_get_int64(from_handle(ctx), field);
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetInt64)(JNIEnv *env, jobject self, jlong ctx, jint field,
                                              jlong value) {
    (void)env;
    (void)self;
    return fk_avctx_set_int64(from_handle(ctx), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(avctxGetRational)(JNIEnv *env, jobject self, jlong ctx,
                                                  jint field) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_avctx_get_rational(from_handle(ctx), field, &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetRational)(JNIEnv *env, jobject self, jlong ctx, jint field,
                                                 jint num, jint den) {
    (void)env;
    (void)self;
    return fk_avctx_set_rational(from_handle(ctx), field, num, den);
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetExtradata)(JNIEnv *env, jobject self, jlong ctx,
                                                  jbyteArray data) {
    (void)self;
    if (!data) return fk_avctx_set_extradata(from_handle(ctx), NULL, 0);
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes && size > 0) return fk_error_eagain();
    int result = fk_avctx_set_extradata(from_handle(ctx), (const uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(avctxExtradataSize)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_avctx_get_extradata_size(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(avctxCopyExtradata)(JNIEnv *env, jobject self, jlong ctx,
                                                   jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avctx_copy_extradata(from_handle(ctx), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(findDecoderByName)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_find_decoder_by_name(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(findEncoderByName)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_find_encoder_by_name(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(findDecoder)(JNIEnv *env, jobject self, jint id) {
    (void)env;
    (void)self;
    return to_handle(fk_find_decoder(id));
}

JNIEXPORT jlong JNICALL JNI_FN(findEncoder)(JNIEnv *env, jobject self, jint id) {
    (void)env;
    (void)self;
    return to_handle(fk_find_encoder(id));
}

JNIEXPORT jstring JNICALL JNI_FN(codecName)(JNIEnv *env, jobject self, jlong codec) {
    (void)self;
    return new_string(env, fk_codec_get_name(from_handle(codec)));
}

JNIEXPORT jint JNICALL JNI_FN(codecId)(JNIEnv *env, jobject self, jlong codec) {
    (void)env;
    (void)self;
    return fk_codec_get_id(from_handle(codec));
}

JNIEXPORT jint JNICALL JNI_FN(codecType)(JNIEnv *env, jobject self, jlong codec) {
    (void)env;
    (void)self;
    return fk_codec_get_type(from_handle(codec));
}

JNIEXPORT jboolean JNICALL JNI_FN(codecIsDecoder)(JNIEnv *env, jobject self, jlong codec) {
    (void)env;
    (void)self;
    return fk_codec_is_decoder(from_handle(codec)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL JNI_FN(codecIsEncoder)(JNIEnv *env, jobject self, jlong codec) {
    (void)env;
    (void)self;
    return fk_codec_is_encoder(from_handle(codec)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL JNI_FN(codecIdFromName)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    int result = fk_codec_id_from_name(chars);
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(avctxAlloc)(JNIEnv *env, jobject self, jlong codec) {
    (void)env;
    (void)self;
    return to_handle(fk_avctx_alloc(from_handle(codec)));
}

JNIEXPORT void JNICALL JNI_FN(avctxFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_avctx_free(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(avctxOpen2)(JNIEnv *env, jobject self, jlong ctx, jlong codec,
                                           jlong dict) {
    (void)env;
    (void)self;
    return fk_avctx_open2(from_handle(ctx), from_handle(codec), from_handle(dict));
}

JNIEXPORT jint JNICALL JNI_FN(avctxSendPacket)(JNIEnv *env, jobject self, jlong ctx,
                                                jlong packet) {
    (void)env;
    (void)self;
    return fk_avctx_send_packet(from_handle(ctx), from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(avctxReceiveFrame)(JNIEnv *env, jobject self, jlong ctx,
                                                  jlong frame) {
    (void)env;
    (void)self;
    return fk_avctx_receive_frame(from_handle(ctx), from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(avctxSendFrame)(JNIEnv *env, jobject self, jlong ctx, jlong frame) {
    (void)env;
    (void)self;
    return fk_avctx_send_frame(from_handle(ctx), from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(avctxReceivePacket)(JNIEnv *env, jobject self, jlong ctx,
                                                   jlong packet) {
    (void)env;
    (void)self;
    return fk_avctx_receive_packet(from_handle(ctx), from_handle(packet));
}

JNIEXPORT void JNICALL JNI_FN(avctxFlush)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_avctx_flush(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(packetAlloc)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_packet_alloc());
}

JNIEXPORT void JNICALL JNI_FN(packetFree)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    fk_packet_free(from_handle(packet));
}

JNIEXPORT void JNICALL JNI_FN(packetUnref)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    fk_packet_unref(from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(packetAllocData)(JNIEnv *env, jobject self, jlong packet,
                                                jint size) {
    (void)env;
    (void)self;
    return fk_packet_alloc_data(from_handle(packet), size);
}

JNIEXPORT jint JNICALL JNI_FN(packetSetData)(JNIEnv *env, jobject self, jlong packet,
                                              jbyteArray data) {
    (void)self;
    if (!data) return fk_packet_set_data(from_handle(packet), NULL, 0);
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_packet_set_data(from_handle(packet), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(packetSize)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    return fk_packet_get_size(from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(packetCopyData)(JNIEnv *env, jobject self, jlong packet,
                                               jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_packet_copy_data(from_handle(packet), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(packetGetInt64)(JNIEnv *env, jobject self, jlong packet,
                                                jint field) {
    (void)env;
    (void)self;
    return (jlong)fk_packet_get_int64(from_handle(packet), field);
}

JNIEXPORT void JNICALL JNI_FN(packetSetInt64)(JNIEnv *env, jobject self, jlong packet, jint field,
                                               jlong value) {
    (void)env;
    (void)self;
    fk_packet_set_int64(from_handle(packet), field, value);
}

JNIEXPORT void JNICALL JNI_FN(packetRescaleTs)(JNIEnv *env, jobject self, jlong packet,
                                                jint srcNum, jint srcDen, jint dstNum,
                                                jint dstDen) {
    (void)env;
    (void)self;
    fk_packet_rescale_ts(from_handle(packet), srcNum, srcDen, dstNum, dstDen);
}

JNIEXPORT jint JNICALL JNI_FN(packetRef)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    return fk_packet_ref(from_handle(dst), from_handle(src));
}

JNIEXPORT jint JNICALL JNI_FN(packetCopyProps)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    return fk_packet_copy_props(from_handle(dst), from_handle(src));
}

JNIEXPORT void JNICALL JNI_FN(packetMoveRef)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    fk_packet_move_ref(from_handle(dst), from_handle(src));
}

JNIEXPORT jlong JNICALL JNI_FN(packetClone)(JNIEnv *env, jobject self, jlong src) {
    (void)env;
    (void)self;
    return to_handle(fk_packet_clone(from_handle(src)));
}

JNIEXPORT jint JNICALL JNI_FN(packetMakeRefcounted)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    return fk_packet_make_refcounted(from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(packetMakeWritable)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    return fk_packet_make_writable(from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(packetSetSideData)(JNIEnv *env, jobject self, jlong packet,
                                                  jint type, jbyteArray data) {
    (void)self;
    if (!data) return fk_packet_set_side_data(from_handle(packet), type, NULL, 0);
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_packet_set_side_data(from_handle(packet), type, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(packetGetSideDataSize)(JNIEnv *env, jobject self, jlong packet,
                                                      jint type) {
    (void)env;
    (void)self;
    return fk_packet_get_side_data_size(from_handle(packet), type);
}

JNIEXPORT jint JNICALL JNI_FN(packetCopySideData)(JNIEnv *env, jobject self, jlong packet,
                                                   jint type, jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_packet_copy_side_data(from_handle(packet), type, (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(packetRemoveSideData)(JNIEnv *env, jobject self, jlong packet,
                                                     jint type) {
    (void)env;
    (void)self;
    return fk_packet_remove_side_data(from_handle(packet), type);
}

JNIEXPORT jstring JNICALL JNI_FN(packetSideDataName)(JNIEnv *env, jobject self, jint type) {
    (void)self;
    return new_string(env, fk_packet_side_data_name(type));
}

JNIEXPORT jlong JNICALL JNI_FN(packetGetPos)(JNIEnv *env, jobject self, jlong packet) {
    (void)env;
    (void)self;
    return (jlong)fk_packet_get_pos(from_handle(packet));
}

JNIEXPORT void JNICALL JNI_FN(packetSetPos)(JNIEnv *env, jobject self, jlong packet, jlong pos) {
    (void)env;
    (void)self;
    fk_packet_set_pos(from_handle(packet), pos);
}

JNIEXPORT jlong JNICALL JNI_FN(bsfFindByName)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_bsf_find_by_name(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(bsfGetName)(JNIEnv *env, jobject self, jlong filter) {
    (void)self;
    return new_string(env, fk_bsf_get_name(from_handle(filter)));
}

JNIEXPORT jlong JNICALL JNI_FN(bsfAlloc)(JNIEnv *env, jobject self, jlong filter) {
    (void)env;
    (void)self;
    return to_handle(fk_bsf_alloc(from_handle(filter)));
}

JNIEXPORT void JNICALL JNI_FN(bsfFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_bsf_free(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(bsfInit)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_bsf_init(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(bsfSendPacket)(JNIEnv *env, jobject self, jlong ctx, jlong packet) {
    (void)env;
    (void)self;
    return fk_bsf_send_packet(from_handle(ctx), from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(bsfReceivePacket)(JNIEnv *env, jobject self, jlong ctx,
                                                 jlong packet) {
    (void)env;
    (void)self;
    return fk_bsf_receive_packet(from_handle(ctx), from_handle(packet));
}

JNIEXPORT void JNICALL JNI_FN(bsfFlush)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_bsf_flush(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(bsfSetCodecParameters)(JNIEnv *env, jobject self, jlong ctx,
                                                      jlong par) {
    (void)env;
    (void)self;
    return fk_bsf_set_codec_parameters(from_handle(ctx), from_handle(par));
}

JNIEXPORT jlong JNICALL JNI_FN(bsfGetCodecParameters)(JNIEnv *env, jobject self, jlong ctx,
                                                       jboolean output) {
    (void)env;
    (void)self;
    return to_handle(fk_bsf_get_codec_parameters(from_handle(ctx), output ? 1 : 0));
}

JNIEXPORT jlong JNICALL JNI_FN(parserInit)(JNIEnv *env, jobject self, jint codecId) {
    (void)env;
    (void)self;
    return to_handle(fk_parser_init(codecId));
}

JNIEXPORT void JNICALL JNI_FN(parserClose)(JNIEnv *env, jobject self, jlong parser) {
    (void)env;
    (void)self;
    fk_parser_close(from_handle(parser));
}

JNIEXPORT jint JNICALL JNI_FN(parserParse)(JNIEnv *env, jobject self, jlong parser, jlong avctx,
                                            jbyteArray data, jbyteArray out, jintArray consumed) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize data_size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *data_bytes = data && data_size > 0
        ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && data_size > 0 && !data_bytes) return fk_error_eagain();
    jsize out_size = (*env)->GetArrayLength(env, out);
    jbyte *out_bytes = out_size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (out_size > 0 && !out_bytes) {
        if (data_bytes) (*env)->ReleaseByteArrayElements(env, data, data_bytes, JNI_ABORT);
        return fk_error_eagain();
    }
    int consumed_value = 0;
    int result = fk_parser_parse(
        from_handle(parser),
        from_handle(avctx),
        (const uint8_t *)data_bytes,
        (int)data_size,
        (uint8_t *)out_bytes,
        (int)out_size,
        &consumed_value);
    if (out_bytes) (*env)->ReleaseByteArrayElements(env, out, out_bytes, 0);
    if (data_bytes) (*env)->ReleaseByteArrayElements(env, data, data_bytes, JNI_ABORT);
    if (consumed) {
        jint jni_consumed = (jint)consumed_value;
        (*env)->SetIntArrayRegion(env, consumed, 0, 1, &jni_consumed);
    }
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(codecparAlloc)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_codecpar_alloc());
}

JNIEXPORT void JNICALL JNI_FN(codecparFree)(JNIEnv *env, jobject self, jlong par) {
    (void)env;
    (void)self;
    fk_codecpar_free(from_handle(par));
}

JNIEXPORT jint JNICALL JNI_FN(codecparFromContext)(JNIEnv *env, jobject self, jlong par,
                                                    jlong ctx) {
    (void)env;
    (void)self;
    return fk_codecpar_from_context(from_handle(par), from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(codecparToContext)(JNIEnv *env, jobject self, jlong ctx,
                                                  jlong par) {
    (void)env;
    (void)self;
    return fk_codecpar_to_context(from_handle(ctx), from_handle(par));
}

JNIEXPORT jint JNICALL JNI_FN(codecparCopy)(JNIEnv *env, jobject self, jlong dst, jlong src) {
    (void)env;
    (void)self;
    return fk_codecpar_copy(from_handle(dst), from_handle(src));
}

JNIEXPORT jint JNICALL JNI_FN(codecparGetInt)(JNIEnv *env, jobject self, jlong par, jint field) {
    (void)env;
    (void)self;
    return fk_codecpar_get_int(from_handle(par), field);
}

JNIEXPORT jint JNICALL JNI_FN(codecparSetInt)(JNIEnv *env, jobject self, jlong par, jint field,
                                               jint value) {
    (void)env;
    (void)self;
    return fk_codecpar_set_int(from_handle(par), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(codecparGetInt64)(JNIEnv *env, jobject self, jlong par,
                                                  jint field) {
    (void)env;
    (void)self;
    return (jlong)fk_codecpar_get_int64(from_handle(par), field);
}

JNIEXPORT jint JNICALL JNI_FN(codecparSetInt64)(JNIEnv *env, jobject self, jlong par, jint field,
                                                 jlong value) {
    (void)env;
    (void)self;
    return fk_codecpar_set_int64(from_handle(par), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(codecparGetRational)(JNIEnv *env, jobject self, jlong par,
                                                     jint field) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_codecpar_get_rational(from_handle(par), field, &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jint JNICALL JNI_FN(codecparSetRational)(JNIEnv *env, jobject self, jlong par,
                                                    jint field, jint num, jint den) {
    (void)env;
    (void)self;
    return fk_codecpar_set_rational(from_handle(par), field, num, den);
}

JNIEXPORT jint JNICALL JNI_FN(codecparSetExtradata)(JNIEnv *env, jobject self, jlong par,
                                                     jbyteArray data) {
    (void)self;
    if (!data) return fk_codecpar_set_extradata(from_handle(par), NULL, 0);
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes && size > 0) return fk_error_eagain();
    int result = fk_codecpar_set_extradata(from_handle(par), (const uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(codecparExtradataSize)(JNIEnv *env, jobject self, jlong par) {
    (void)env;
    (void)self;
    return fk_codecpar_get_extradata_size(from_handle(par));
}

JNIEXPORT jint JNICALL JNI_FN(codecparCopyExtradata)(JNIEnv *env, jobject self, jlong par,
                                                      jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_codecpar_copy_extradata(from_handle(par), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

/* ==================== libavformat ==================== */

JNIEXPORT jlong JNICALL JNI_FN(formatFindInputFormat)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_format_find_input_format(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(formatFindOutputFormat)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_format_find_output_format(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(inputFormatName)(JNIEnv *env, jobject self, jlong format) {
    (void)self;
    return new_string(env, fk_input_format_get_name(from_handle(format)));
}

JNIEXPORT jstring JNICALL JNI_FN(outputFormatName)(JNIEnv *env, jobject self, jlong format) {
    (void)self;
    return new_string(env, fk_output_format_get_name(from_handle(format)));
}

JNIEXPORT jlong JNICALL JNI_FN(inputOpen)(JNIEnv *env, jobject self, jstring url, jlong dict) {
    (void)self;
    const char *chars = get_utf(env, url);
    jlong result = to_handle(fk_input_open(chars, from_handle(dict)));
    release_utf(env, url, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(inputOpenFormat)(JNIEnv *env, jobject self, jstring url,
                                                 jstring formatName, jlong dict) {
    (void)self;
    const char *url_chars = get_utf(env, url);
    const char *format_chars = get_utf(env, formatName);
    jlong result = to_handle(fk_input_open_format(url_chars, format_chars, from_handle(dict)));
    release_utf(env, formatName, format_chars);
    release_utf(env, url, url_chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(inputOpenAvio)(JNIEnv *env, jobject self, jlong avio,
                                               jstring formatName, jlong dict) {
    (void)self;
    const char *format_chars = get_utf(env, formatName);
    jlong result = to_handle(fk_input_open_avio(from_handle(avio), format_chars, from_handle(dict)));
    release_utf(env, formatName, format_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(inputFindStreamInfo)(JNIEnv *env, jobject self, jlong ctx,
                                                    jlong dict) {
    (void)env;
    (void)self;
    return fk_input_find_stream_info(from_handle(ctx), from_handle(dict));
}

JNIEXPORT void JNICALL JNI_FN(inputClose)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_input_close(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(inputReadFrame)(JNIEnv *env, jobject self, jlong ctx, jlong packet) {
    (void)env;
    (void)self;
    return fk_input_read_frame(from_handle(ctx), from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(inputSeek)(JNIEnv *env, jobject self, jlong ctx, jint streamIndex,
                                          jlong timestamp, jint flags) {
    (void)env;
    (void)self;
    return fk_input_seek(from_handle(ctx), streamIndex, timestamp, flags);
}

JNIEXPORT jint JNICALL JNI_FN(formatNbStreams)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_format_get_nb_streams(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatGetStream)(JNIEnv *env, jobject self, jlong ctx, jint index) {
    (void)env;
    (void)self;
    return to_handle(fk_format_get_stream(from_handle(ctx), index));
}

JNIEXPORT jlong JNICALL JNI_FN(formatStartTime)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return (jlong)fk_format_get_start_time(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatDuration)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return (jlong)fk_format_get_duration(from_handle(ctx));
}

JNIEXPORT jstring JNICALL JNI_FN(formatName)(JNIEnv *env, jobject self, jlong ctx) {
    (void)self;
    return new_string(env, fk_format_get_format_name(from_handle(ctx)));
}

JNIEXPORT jlong JNICALL JNI_FN(outputOpen)(JNIEnv *env, jobject self, jstring formatName,
                                            jstring filename) {
    (void)self;
    const char *format_chars = get_utf(env, formatName);
    const char *file_chars = get_utf(env, filename);
    jlong result = to_handle(fk_output_open(format_chars, file_chars));
    release_utf(env, filename, file_chars);
    release_utf(env, formatName, format_chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(outputOpenAvio)(JNIEnv *env, jobject self, jstring formatName,
                                                jlong avio) {
    (void)self;
    const char *format_chars = get_utf(env, formatName);
    jlong result = to_handle(fk_output_open_avio(format_chars, from_handle(avio)));
    release_utf(env, formatName, format_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(outputWriteHeader)(JNIEnv *env, jobject self, jlong ctx, jlong dict) {
    (void)env;
    (void)self;
    return fk_output_write_header(from_handle(ctx), from_handle(dict));
}

JNIEXPORT jint JNICALL JNI_FN(outputWritePacket)(JNIEnv *env, jobject self, jlong ctx,
                                                  jlong packet) {
    (void)env;
    (void)self;
    return fk_output_write_packet(from_handle(ctx), from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(outputWriteTrailer)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_output_write_trailer(from_handle(ctx));
}

JNIEXPORT void JNICALL JNI_FN(outputClose)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_output_close(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatNewStream)(JNIEnv *env, jobject self, jlong ctx, jlong codec) {
    (void)env;
    (void)self;
    return to_handle(fk_format_new_stream(from_handle(ctx), from_handle(codec)));
}

JNIEXPORT jint JNICALL JNI_FN(streamIndex)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    return fk_stream_get_index(from_handle(stream));
}

JNIEXPORT jlong JNICALL JNI_FN(streamTimeBase)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_stream_get_time_base(from_handle(stream), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jint JNICALL JNI_FN(streamSetTimeBase)(JNIEnv *env, jobject self, jlong stream, jint num,
                                                  jint den) {
    (void)env;
    (void)self;
    return fk_stream_set_time_base(from_handle(stream), num, den);
}

JNIEXPORT jlong JNICALL JNI_FN(streamDuration)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    return (jlong)fk_stream_get_duration(from_handle(stream));
}

JNIEXPORT jlong JNICALL JNI_FN(streamAvgFrameRate)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_stream_get_avg_frame_rate(from_handle(stream), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jlong JNICALL JNI_FN(streamCodecpar)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    return to_handle(fk_stream_get_codecpar(from_handle(stream)));
}

JNIEXPORT jint JNICALL JNI_FN(streamSetCodecpar)(JNIEnv *env, jobject self, jlong stream,
                                                  jlong par) {
    (void)env;
    (void)self;
    return fk_stream_set_codecpar(from_handle(stream), from_handle(par));
}

JNIEXPORT jlong JNICALL JNI_FN(avioAlloc)(JNIEnv *env, jobject self, jint bufferSize,
                                           jboolean writeFlag, jobject read, jobject write,
                                           jobject seek) {
    (void)self;
    fk_avio_jni *state = (fk_avio_jni *)calloc(1, sizeof(*state));
    if (!state) return 0;
    if ((*env)->GetJavaVM(env, &state->vm) != JNI_OK) {
        free(state);
        return 0;
    }
    if (!fk_jni_cache_callback(env, read, "read", "([B)I", &state->read, &state->read_method) ||
        !fk_jni_cache_callback(env, write, "write", "([B)I", &state->write, &state->write_method) ||
        !fk_jni_cache_callback(env, seek, "seek", "(JI)J", &state->seek, &state->seek_method)) {
        fk_jni_release_avio(env, state);
        return 0;
    }
    void *handle = fk_avio_alloc(
        bufferSize,
        writeFlag ? 1 : 0,
        state,
        state->read ? fk_jni_avio_read : NULL,
        state->write ? fk_jni_avio_write : NULL,
        state->seek ? fk_jni_avio_seek : NULL);
    if (!handle) {
        fk_jni_release_avio(env, state);
        return 0;
    }
    return to_handle(handle);
}

JNIEXPORT void JNICALL JNI_FN(avioFree)(JNIEnv *env, jobject self, jlong avio) {
    (void)self;
    void *handle = from_handle(avio);
    if (!handle) return;
    fk_avio_jni *state = (fk_avio_jni *)fk_avio_get_opaque(handle);
    int result = fk_avio_free(handle);
    if (result < 0) {
        jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (cls) {
            const char *message = fk_error_string(result);
            (*env)->ThrowNew(env, cls, message ? message : "avio_free failed");
            (*env)->DeleteLocalRef(env, cls);
        }
        return;
    }
    fk_jni_release_avio(env, state);
}

JNIEXPORT void JNICALL JNI_FN(avioFlush)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    fk_avio_flush(from_handle(avio));
}

/* ==================== libavfilter ==================== */

JNIEXPORT jlong JNICALL JNI_FN(avioOpen)(JNIEnv *env, jobject self, jstring url, jint flags,
                                          jlong dict) {
    (void)self;
    const char *chars = get_utf(env, url);
    jlong result = to_handle(fk_avio_open(chars, flags, from_handle(dict)));
    release_utf(env, url, chars);
    return result;
}

JNIEXPORT void JNICALL JNI_FN(avioClose)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    fk_avio_close(from_handle(avio));
}

JNIEXPORT jint JNICALL JNI_FN(avioRead)(JNIEnv *env, jobject self, jlong avio,
                                         jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avio_read(from_handle(avio), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(avioWrite)(JNIEnv *env, jobject self, jlong avio,
                                          jbyteArray data) {
    (void)self;
    if (!data) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, data);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avio_write(from_handle(avio), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(avioSeek)(JNIEnv *env, jobject self, jlong avio, jlong offset,
                                         jint whence) {
    (void)env;
    (void)self;
    return (jlong)fk_avio_seek(from_handle(avio), offset, whence);
}

JNIEXPORT jlong JNICALL JNI_FN(avioTell)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    return (jlong)fk_avio_tell(from_handle(avio));
}

JNIEXPORT jlong JNICALL JNI_FN(avioSize)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    return (jlong)fk_avio_size(from_handle(avio));
}

JNIEXPORT jboolean JNICALL JNI_FN(avioFeof)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    return fk_avio_feof(from_handle(avio)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL JNI_FN(avioError)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    return fk_avio_error(from_handle(avio));
}

JNIEXPORT jlong JNICALL JNI_FN(avioOpenDynBuf)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_avio_open_dyn_buf());
}

JNIEXPORT jlong JNICALL JNI_FN(avioCloseDynBuf)(JNIEnv *env, jobject self, jlong avio) {
    (void)env;
    (void)self;
    return to_handle(fk_avio_close_dyn_buf(from_handle(avio)));
}

JNIEXPORT jint JNICALL JNI_FN(avioDynBufSize)(JNIEnv *env, jobject self, jlong buf) {
    (void)env;
    (void)self;
    return fk_avio_dyn_buf_size(from_handle(buf));
}

JNIEXPORT jint JNICALL JNI_FN(avioDynBufCopy)(JNIEnv *env, jobject self, jlong buf,
                                                jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avio_dyn_buf_copy(from_handle(buf), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT void JNICALL JNI_FN(avioDynBufFree)(JNIEnv *env, jobject self, jlong buf) {
    (void)env;
    (void)self;
    fk_avio_dyn_buf_free(from_handle(buf));
}

JNIEXPORT jint JNICALL JNI_FN(formatNetworkInit)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_format_network_init();
}

JNIEXPORT void JNICALL JNI_FN(formatNetworkDeinit)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    fk_format_network_deinit();
}

JNIEXPORT jint JNICALL JNI_FN(formatSeekFile)(JNIEnv *env, jobject self, jlong ctx,
                                               jint streamIndex, jlong minTs, jlong ts,
                                               jlong maxTs, jint flags) {
    (void)env;
    (void)self;
    return fk_format_seek_file(from_handle(ctx), streamIndex, minTs, ts, maxTs, flags);
}

JNIEXPORT jint JNICALL JNI_FN(outputWriteFrame)(JNIEnv *env, jobject self, jlong ctx,
                                                 jlong packet) {
    (void)env;
    (void)self;
    return fk_output_write_frame(from_handle(ctx), from_handle(packet));
}

JNIEXPORT jint JNICALL JNI_FN(formatFindBestStream)(JNIEnv *env, jobject self, jlong ctx,
                                                     jint type, jint wanted, jint related) {
    (void)env;
    (void)self;
    return fk_format_find_best_stream(from_handle(ctx), type, wanted, related);
}

JNIEXPORT jint JNICALL JNI_FN(formatFlush)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_format_flush(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(formatMetadataCount)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_format_metadata_count(from_handle(ctx));
}

JNIEXPORT jstring JNICALL JNI_FN(formatMetadataKeyAt)(JNIEnv *env, jobject self, jlong ctx,
                                                       jint index) {
    (void)self;
    return new_string(env, fk_format_metadata_key_at(from_handle(ctx), index));
}

JNIEXPORT jstring JNICALL JNI_FN(formatMetadataValueAt)(JNIEnv *env, jobject self, jlong ctx,
                                                         jint index) {
    (void)self;
    return new_string(env, fk_format_metadata_value_at(from_handle(ctx), index));
}

JNIEXPORT jstring JNICALL JNI_FN(formatMetadataGet)(JNIEnv *env, jobject self, jlong ctx,
                                                     jstring key) {
    (void)self;
    const char *chars = get_utf(env, key);
    jstring result = new_string(env, fk_format_metadata_get(from_handle(ctx), chars));
    release_utf(env, key, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(formatMetadataSet)(JNIEnv *env, jobject self, jlong ctx,
                                                  jstring key, jstring value) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    const char *value_chars = get_utf(env, value);
    int result = fk_format_metadata_set(from_handle(ctx), key_chars, value_chars);
    release_utf(env, value, value_chars);
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(streamMetadataCount)(JNIEnv *env, jobject self, jlong stream) {
    (void)env;
    (void)self;
    return fk_stream_metadata_count(from_handle(stream));
}

JNIEXPORT jstring JNICALL JNI_FN(streamMetadataKeyAt)(JNIEnv *env, jobject self, jlong stream,
                                                       jint index) {
    (void)self;
    return new_string(env, fk_stream_metadata_key_at(from_handle(stream), index));
}

JNIEXPORT jstring JNICALL JNI_FN(streamMetadataValueAt)(JNIEnv *env, jobject self, jlong stream,
                                                         jint index) {
    (void)self;
    return new_string(env, fk_stream_metadata_value_at(from_handle(stream), index));
}

JNIEXPORT jstring JNICALL JNI_FN(streamMetadataGet)(JNIEnv *env, jobject self, jlong stream,
                                                     jstring key) {
    (void)self;
    const char *chars = get_utf(env, key);
    jstring result = new_string(env, fk_stream_metadata_get(from_handle(stream), chars));
    release_utf(env, key, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(streamMetadataSet)(JNIEnv *env, jobject self, jlong stream,
                                                  jstring key, jstring value) {
    (void)self;
    const char *key_chars = get_utf(env, key);
    const char *value_chars = get_utf(env, value);
    int result = fk_stream_metadata_set(from_handle(stream), key_chars, value_chars);
    release_utf(env, value, value_chars);
    release_utf(env, key, key_chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(graphAlloc)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return to_handle(fk_graph_alloc());
}

JNIEXPORT void JNICALL JNI_FN(graphFree)(JNIEnv *env, jobject self, jlong graph) {
    (void)env;
    (void)self;
    fk_graph_free(from_handle(graph));
}

JNIEXPORT jlong JNICALL JNI_FN(graphCreateFilter)(JNIEnv *env, jobject self, jlong graph,
                                                   jstring name, jstring instanceName,
                                                   jstring args) {
    (void)self;
    const char *name_chars = get_utf(env, name);
    const char *instance_chars = get_utf(env, instanceName);
    const char *args_chars = get_utf(env, args);
    jlong result = to_handle(fk_graph_create_filter(from_handle(graph), name_chars,
                                                    instance_chars, args_chars));
    release_utf(env, args, args_chars);
    release_utf(env, instanceName, instance_chars);
    release_utf(env, name, name_chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(graphLink)(JNIEnv *env, jobject self, jlong src, jint srcPad,
                                          jlong dst, jint dstPad) {
    (void)env;
    (void)self;
    return fk_graph_link(from_handle(src), srcPad, from_handle(dst), dstPad);
}

JNIEXPORT jint JNICALL JNI_FN(graphConfig)(JNIEnv *env, jobject self, jlong graph) {
    (void)env;
    (void)self;
    return fk_graph_config(from_handle(graph));
}

JNIEXPORT jint JNICALL JNI_FN(buffersrcAddFrame)(JNIEnv *env, jobject self, jlong src,
                                                  jlong frame) {
    (void)env;
    (void)self;
    return fk_buffersrc_add_frame(from_handle(src), from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkGetFrame)(JNIEnv *env, jobject self, jlong sink,
                                                   jlong frame) {
    (void)env;
    (void)self;
    return fk_buffersink_get_frame(from_handle(sink), from_handle(frame));
}

/* ==================== libswscale ==================== */

JNIEXPORT jlong JNICALL JNI_FN(filterFindByName)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_filter_find_by_name(chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(filterName)(JNIEnv *env, jobject self, jlong filter) {
    (void)self;
    return new_string(env, fk_filter_get_name(from_handle(filter)));
}

JNIEXPORT jstring JNICALL JNI_FN(filterDescription)(JNIEnv *env, jobject self, jlong filter) {
    (void)self;
    return new_string(env, fk_filter_get_description(from_handle(filter)));
}

JNIEXPORT jint JNICALL JNI_FN(filterCount)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return fk_filter_count();
}

JNIEXPORT jstring JNICALL JNI_FN(filterNameAt)(JNIEnv *env, jobject self, jint index) {
    (void)self;
    return new_string(env, fk_filter_name_at(index));
}

JNIEXPORT jstring JNICALL JNI_FN(filterDescriptionAt)(JNIEnv *env, jobject self, jint index) {
    (void)self;
    return new_string(env, fk_filter_description_at(index));
}

JNIEXPORT jint JNICALL JNI_FN(graphParse)(JNIEnv *env, jobject self, jlong graph, jstring filters) {
    (void)self;
    const char *chars = get_utf(env, filters);
    int result = fk_graph_parse(from_handle(graph), chars);
    release_utf(env, filters, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(graphGetFilter)(JNIEnv *env, jobject self, jlong graph,
                                                jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    jlong result = to_handle(fk_graph_get_filter(from_handle(graph), chars));
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(graphDump)(JNIEnv *env, jobject self, jlong graph) {
    (void)self;
    return new_string(env, fk_graph_dump(from_handle(graph)));
}

JNIEXPORT jlong JNICALL JNI_FN(graphSegmentParse)(JNIEnv *env, jobject self, jlong graph,
                                                   jstring filters) {
    (void)self;
    const char *chars = get_utf(env, filters);
    jlong result = to_handle(fk_graph_segment_parse(from_handle(graph), chars));
    release_utf(env, filters, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(graphSegmentCreateFilters)(JNIEnv *env, jobject self,
                                                         jlong segment) {
    (void)env;
    (void)self;
    return fk_graph_segment_create_filters(from_handle(segment));
}

JNIEXPORT jint JNICALL JNI_FN(graphSegmentApplyOpts)(JNIEnv *env, jobject self, jlong segment) {
    (void)env;
    (void)self;
    return fk_graph_segment_apply_opts(from_handle(segment));
}

JNIEXPORT jint JNICALL JNI_FN(graphSegmentInit)(JNIEnv *env, jobject self, jlong segment) {
    (void)env;
    (void)self;
    return fk_graph_segment_init(from_handle(segment));
}

JNIEXPORT jint JNICALL JNI_FN(graphSegmentLink)(JNIEnv *env, jobject self, jlong segment) {
    (void)env;
    (void)self;
    return fk_graph_segment_link(from_handle(segment));
}

JNIEXPORT jint JNICALL JNI_FN(graphSegmentApply)(JNIEnv *env, jobject self, jlong segment) {
    (void)env;
    (void)self;
    return fk_graph_segment_apply(from_handle(segment));
}

JNIEXPORT void JNICALL JNI_FN(graphSegmentFree)(JNIEnv *env, jobject self, jlong segment) {
    (void)env;
    (void)self;
    fk_graph_segment_free(from_handle(segment));
}

JNIEXPORT jint JNICALL JNI_FN(buffersrcAddFrameFlags)(JNIEnv *env, jobject self, jlong src,
                                                       jlong frame, jint flags) {
    (void)env;
    (void)self;
    return fk_buffersrc_add_frame_flags(from_handle(src), from_handle(frame), flags);
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkGetFrameFlags)(JNIEnv *env, jobject self, jlong sink,
                                                        jlong frame, jint flags) {
    (void)env;
    (void)self;
    return fk_buffersink_get_frame_flags(from_handle(sink), from_handle(frame), flags);
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkGetSamples)(JNIEnv *env, jobject self, jlong sink,
                                                     jlong frame, jint nbSamples) {
    (void)env;
    (void)self;
    return fk_buffersink_get_samples(from_handle(sink), from_handle(frame), nbSamples);
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkMediaType)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_media_type(from_handle(sink));
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkFormat)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_format(from_handle(sink));
}

JNIEXPORT jlong JNICALL JNI_FN(buffersinkTimeBase)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_buffersink_get_time_base(from_handle(sink), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jlong JNICALL JNI_FN(buffersinkFrameRate)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_buffersink_get_frame_rate(from_handle(sink), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkWidth)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_width(from_handle(sink));
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkHeight)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_height(from_handle(sink));
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkSampleRate)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_sample_rate(from_handle(sink));
}

JNIEXPORT jint JNICALL JNI_FN(buffersinkChannels)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return fk_buffersink_get_channels(from_handle(sink));
}

JNIEXPORT jlong JNICALL JNI_FN(buffersinkSampleAspectRatio)(JNIEnv *env, jobject self,
                                                            jlong sink) {
    (void)env;
    (void)self;
    int num = 0;
    int den = 0;
    if (fk_buffersink_get_sample_aspect_ratio(from_handle(sink), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | (jlong)(uint32_t)den;
}

JNIEXPORT jlong JNICALL JNI_FN(buffersinkGetChLayout)(JNIEnv *env, jobject self, jlong sink) {
    (void)env;
    (void)self;
    return to_handle(fk_buffersink_get_ch_layout(from_handle(sink)));
}

JNIEXPORT jlong JNICALL JNI_FN(swsGetContext)(JNIEnv *env, jobject self, jint srcWidth,
                                               jint srcHeight, jint srcFormat, jint dstWidth,
                                               jint dstHeight, jint dstFormat, jint flags) {
    (void)env;
    (void)self;
    return to_handle(fk_sws_get_context(srcWidth, srcHeight, srcFormat, dstWidth, dstHeight,
                                        dstFormat, flags));
}

JNIEXPORT void JNICALL JNI_FN(swsFreeContext)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_sws_free_context(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(swsScaleFrame)(JNIEnv *env, jobject self, jlong ctx, jlong dst,
                                              jlong src) {
    (void)env;
    (void)self;
    return fk_sws_scale_frame(from_handle(ctx), from_handle(dst), from_handle(src));
}

/* ==================== libswresample ==================== */

JNIEXPORT jint JNICALL JNI_FN(swsScaleRaw)(JNIEnv *env, jobject self, jlong ctx, jlong dst,
                                           jlong src) {
    (void)env;
    (void)self;
    return fk_sws_scale(from_handle(ctx), from_handle(dst), from_handle(src));
}

JNIEXPORT jint JNICALL JNI_FN(swsFrameStart)(JNIEnv *env, jobject self, jlong ctx, jlong dst,
                                             jlong src) {
    (void)env;
    (void)self;
    return fk_sws_frame_start(from_handle(ctx), from_handle(dst), from_handle(src));
}

JNIEXPORT jint JNICALL JNI_FN(swsFrameSetup)(JNIEnv *env, jobject self, jlong ctx, jlong dst,
                                             jlong src) {
    (void)env;
    (void)self;
    return fk_sws_frame_setup(from_handle(ctx), from_handle(dst), from_handle(src));
}

JNIEXPORT void JNICALL JNI_FN(swsFrameEnd)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_sws_frame_end(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(swsSendSlice)(JNIEnv *env, jobject self, jlong ctx, jint start,
                                            jint height) {
    (void)env;
    (void)self;
    return fk_sws_send_slice(from_handle(ctx), start, height);
}

JNIEXPORT jint JNICALL JNI_FN(swsReceiveSlice)(JNIEnv *env, jobject self, jlong ctx, jint start,
                                               jint height) {
    (void)env;
    (void)self;
    return fk_sws_receive_slice(from_handle(ctx), start, height);
}

JNIEXPORT jint JNICALL JNI_FN(swsReceiveSliceAlignment)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_sws_receive_slice_alignment(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(swsIsSupportedInput)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_sws_is_supported_input(format);
}

JNIEXPORT jint JNICALL JNI_FN(swsIsSupportedOutput)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_sws_is_supported_output(format);
}

JNIEXPORT jint JNICALL JNI_FN(swsIsSupportedEndianness)(JNIEnv *env, jobject self, jint format) {
    (void)env;
    (void)self;
    return fk_sws_is_supported_endianness(format);
}

JNIEXPORT jint JNICALL JNI_FN(swsTestFormat)(JNIEnv *env, jobject self, jint format, jint output) {
    (void)env;
    (void)self;
    return fk_sws_test_format(format, output);
}

JNIEXPORT jint JNICALL JNI_FN(swsTestColorspace)(JNIEnv *env, jobject self, jint colorspace,
                                                  jint output) {
    (void)env;
    (void)self;
    return fk_sws_test_colorspace(colorspace, output);
}

JNIEXPORT jint JNICALL JNI_FN(swsTestPrimaries)(JNIEnv *env, jobject self, jint primaries,
                                                jint output) {
    (void)env;
    (void)self;
    return fk_sws_test_primaries(primaries, output);
}

JNIEXPORT jint JNICALL JNI_FN(swsTestTransfer)(JNIEnv *env, jobject self, jint transfer,
                                               jint output) {
    (void)env;
    (void)self;
    return fk_sws_test_transfer(transfer, output);
}

JNIEXPORT jint JNICALL JNI_FN(swsTestFrame)(JNIEnv *env, jobject self, jlong frame, jint output) {
    (void)env;
    (void)self;
    return fk_sws_test_frame(from_handle(frame), output);
}

JNIEXPORT jint JNICALL JNI_FN(swsGetColorspace)(JNIEnv *env, jobject self, jlong ctx,
                                                 jbyteArray out) {
    (void)self;
    if (!out) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, out);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_sws_get_colorspace(from_handle(ctx), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(swsSetColorspace)(JNIEnv *env, jobject self, jlong ctx,
                                                 jint srcRange, jint dstRange, jint brightness,
                                                 jint contrast, jint saturation) {
    (void)env;
    (void)self;
    return fk_sws_set_colorspace(from_handle(ctx), srcRange, dstRange, brightness,
                                 contrast, saturation);
}

JNIEXPORT jlong JNICALL JNI_FN(swrAllocSetOpts)(JNIEnv *env, jobject self, jint outSampleRate,
                                                 jint outFormat, jint outChannels,
                                                 jint inSampleRate, jint inFormat,
                                                 jint inChannels) {
    (void)env;
    (void)self;
    return to_handle(fk_swr_alloc_set_opts(outSampleRate, outFormat, outChannels, inSampleRate,
                                           inFormat, inChannels));
}

JNIEXPORT jint JNICALL JNI_FN(swrInit)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_swr_init(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(swrConvertFrame)(JNIEnv *env, jobject self, jlong ctx, jlong out,
                                                jlong in) {
    (void)env;
    (void)self;
    return fk_swr_convert_frame(from_handle(ctx), from_handle(out), from_handle(in));
}

JNIEXPORT jint JNICALL JNI_FN(swrOutSamples)(JNIEnv *env, jobject self, jlong ctx,
                                              jint inSamples) {
    (void)env;
    (void)self;
    return fk_swr_get_out_samples(from_handle(ctx), inSamples);
}

JNIEXPORT void JNICALL JNI_FN(swrFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_swr_free(from_handle(ctx));
}

/* ==================== libavdevice ==================== */

JNIEXPORT jlong JNICALL JNI_FN(swrAllocSetOpts2)(JNIEnv *env, jobject self, jlong outLayout,
                                                  jint outFormat, jint outSampleRate,
                                                  jlong inLayout, jint inFormat,
                                                  jint inSampleRate) {
    (void)env;
    (void)self;
    return to_handle(fk_swr_alloc_set_opts2(
        from_handle(outLayout), outFormat, outSampleRate,
        from_handle(inLayout), inFormat, inSampleRate));
}

JNIEXPORT jboolean JNICALL JNI_FN(swrIsInitialized)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    return fk_swr_is_initialized(from_handle(ctx)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL JNI_FN(swrClose)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env;
    (void)self;
    fk_swr_close(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(swrConvert)(JNIEnv *env, jobject self, jlong ctx, jlong outFrame,
                                          jint outCount, jlong inFrame, jint inCount) {
    (void)env;
    (void)self;
    return fk_swr_convert(from_handle(ctx), from_handle(outFrame), outCount,
                          from_handle(inFrame), inCount);
}

JNIEXPORT jlong JNICALL JNI_FN(swrGetDelay)(JNIEnv *env, jobject self, jlong ctx, jlong base) {
    (void)env;
    (void)self;
    return (jlong)fk_swr_get_delay(from_handle(ctx), base);
}

JNIEXPORT jint JNICALL JNI_FN(swrSetCompensation)(JNIEnv *env, jobject self, jlong ctx,
                                                   jint sampleDelta, jint compensationDistance) {
    (void)env;
    (void)self;
    return fk_swr_set_compensation(from_handle(ctx), sampleDelta, compensationDistance);
}

JNIEXPORT jint JNICALL JNI_FN(swrSetChannelMapping)(JNIEnv *env, jobject self, jlong ctx,
                                                     jbyteArray map, jint count) {
    (void)self;
    if (!map) return fk_error_eagain();
    jsize size = (*env)->GetArrayLength(env, map);
    jbyte *bytes = size > 0 ? (*env)->GetByteArrayElements(env, map, NULL) : NULL;
    if (size > 0 && !bytes) return fk_error_eagain();
    int result = fk_swr_set_channel_mapping(
        from_handle(ctx), (const uint8_t *)bytes, (int)size, count);
    if (bytes) (*env)->ReleaseByteArrayElements(env, map, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(swrDropOutput)(JNIEnv *env, jobject self, jlong ctx, jint count) {
    (void)env;
    (void)self;
    return fk_swr_drop_output(from_handle(ctx), count);
}

JNIEXPORT jint JNICALL JNI_FN(swrInjectSilence)(JNIEnv *env, jobject self, jlong ctx, jint count) {
    (void)env;
    (void)self;
    return fk_swr_inject_silence(from_handle(ctx), count);
}

JNIEXPORT jlong JNICALL JNI_FN(swrNextPts)(JNIEnv *env, jobject self, jlong ctx, jlong pts) {
    (void)env;
    (void)self;
    return (jlong)fk_swr_next_pts(from_handle(ctx), pts);
}

JNIEXPORT jint JNICALL JNI_FN(swrConfigFrame)(JNIEnv *env, jobject self, jlong ctx, jlong outFrame,
                                               jlong inFrame) {
    (void)env;
    (void)self;
    return fk_swr_config_frame(from_handle(ctx), from_handle(outFrame), from_handle(inFrame));
}

JNIEXPORT void JNICALL JNI_FN(deviceRegisterAll)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    fk_device_register_all();
}

JNIEXPORT jlong JNICALL JNI_FN(deviceListInputSources)(JNIEnv *env, jobject self, jlong device,
                                                       jstring deviceName, jlong dict) {
    (void)self;
    const char *chars = get_utf(env, deviceName);
    jlong result = to_handle(fk_device_list_input_sources(
        from_handle(device), chars, from_handle(dict)));
    release_utf(env, deviceName, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(deviceListOutputSinks)(JNIEnv *env, jobject self, jlong device,
                                                      jstring deviceName, jlong dict) {
    (void)self;
    const char *chars = get_utf(env, deviceName);
    jlong result = to_handle(fk_device_list_output_sinks(
        from_handle(device), chars, from_handle(dict)));
    release_utf(env, deviceName, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(deviceListDevices)(JNIEnv *env, jobject self, jlong formatCtx) {
    (void)env;
    (void)self;
    return to_handle(fk_device_list_devices(from_handle(formatCtx)));
}

JNIEXPORT void JNICALL JNI_FN(deviceListFree)(JNIEnv *env, jobject self, jlong list) {
    (void)env;
    (void)self;
    fk_device_list_free(from_handle(list));
}

JNIEXPORT jint JNICALL JNI_FN(deviceListCount)(JNIEnv *env, jobject self, jlong list) {
    (void)env;
    (void)self;
    return fk_device_list_count(from_handle(list));
}

JNIEXPORT jint JNICALL JNI_FN(deviceListDefault)(JNIEnv *env, jobject self, jlong list) {
    (void)env;
    (void)self;
    return fk_device_list_default(from_handle(list));
}

JNIEXPORT jstring JNICALL JNI_FN(deviceListName)(JNIEnv *env, jobject self, jlong list,
                                                  jint index) {
    (void)self;
    return new_string(env, fk_device_list_name(from_handle(list), index));
}

JNIEXPORT jstring JNICALL JNI_FN(deviceListDescription)(JNIEnv *env, jobject self, jlong list,
                                                         jint index) {
    (void)self;
    return new_string(env, fk_device_list_description(from_handle(list), index));
}

JNIEXPORT jint JNICALL JNI_FN(deviceListMediaTypeCount)(JNIEnv *env, jobject self, jlong list,
                                                         jint index) {
    (void)env;
    (void)self;
    return fk_device_list_media_type_count(from_handle(list), index);
}

JNIEXPORT jint JNICALL JNI_FN(deviceListMediaTypeAt)(JNIEnv *env, jobject self, jlong list,
                                                       jint index, jint mediaIndex) {
    (void)env;
    (void)self;
    return fk_device_list_media_type_at(from_handle(list), index, mediaIndex);
}

JNIEXPORT jint JNICALL JNI_FN(deviceAppToDevControlMessage)(JNIEnv *env, jobject self, jlong ctx,
                                                             jint type, jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_device_app_to_dev_control_message(
        from_handle(ctx), type, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(deviceDevToAppControlMessage)(JNIEnv *env, jobject self, jlong ctx,
                                                             jint type, jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_device_dev_to_app_control_message(
        from_handle(ctx), type, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(deviceConfiguration)(JNIEnv *env, jobject self) {
    (void)self;
    return new_string(env, fk_avdevice_configuration());
}

JNIEXPORT jstring JNICALL JNI_FN(deviceLicense)(JNIEnv *env, jobject self) {
    (void)self;
    return new_string(env, fk_avdevice_license());
}

/* ==================== P2: crypto, file, hardware ==================== */

JNIEXPORT jlong JNICALL JNI_FN(md5Alloc)(JNIEnv *env, jobject self) {
    (void)env; (void)self;
    return to_handle(fk_md5_alloc());
}

JNIEXPORT void JNICALL JNI_FN(md5Free)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_md5_free(from_handle(ctx));
}

JNIEXPORT void JNICALL JNI_FN(md5Init)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_md5_init(from_handle(ctx));
}

JNIEXPORT void JNICALL JNI_FN(md5Update)(JNIEnv *env, jobject self, jlong ctx,
                                         jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return;
    fk_md5_update(from_handle(ctx), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL JNI_FN(md5Final)(JNIEnv *env, jobject self, jlong ctx,
                                       jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    if (size < 16) return;
    jbyte *bytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!bytes) return;
    fk_md5_final(from_handle(ctx), (uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
}

JNIEXPORT jlong JNICALL JNI_FN(shaAlloc)(JNIEnv *env, jobject self) {
    (void)env; (void)self;
    return to_handle(fk_sha_alloc());
}

JNIEXPORT void JNICALL JNI_FN(shaFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_sha_free(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(shaInit)(JNIEnv *env, jobject self, jlong ctx, jint bits) {
    (void)env; (void)self;
    return fk_sha_init(from_handle(ctx), bits);
}

JNIEXPORT void JNICALL JNI_FN(shaUpdate)(JNIEnv *env, jobject self, jlong ctx,
                                         jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return;
    fk_sha_update(from_handle(ctx), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL JNI_FN(shaFinal)(JNIEnv *env, jobject self, jlong ctx,
                                       jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    if (size < 20) return;
    jbyte *bytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!bytes) return;
    fk_sha_final(from_handle(ctx), (uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
}

JNIEXPORT jlong JNICALL JNI_FN(sha512Alloc)(JNIEnv *env, jobject self) {
    (void)env; (void)self;
    return to_handle(fk_sha512_alloc());
}

JNIEXPORT void JNICALL JNI_FN(sha512Free)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_sha512_free(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(sha512Init)(JNIEnv *env, jobject self, jlong ctx, jint bits) {
    (void)env; (void)self;
    return fk_sha512_init(from_handle(ctx), bits);
}

JNIEXPORT void JNICALL JNI_FN(sha512Update)(JNIEnv *env, jobject self, jlong ctx,
                                            jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return;
    fk_sha512_update(from_handle(ctx), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL JNI_FN(sha512Final)(JNIEnv *env, jobject self, jlong ctx,
                                          jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    if (size < 28) return;
    jbyte *bytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!bytes) return;
    fk_sha512_final(from_handle(ctx), (uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
}

JNIEXPORT jlong JNICALL JNI_FN(hmacAlloc)(JNIEnv *env, jobject self, jint type) {
    (void)env; (void)self;
    return to_handle(fk_hmac_alloc(type));
}

JNIEXPORT void JNICALL JNI_FN(hmacFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_hmac_free(from_handle(ctx));
}

JNIEXPORT void JNICALL JNI_FN(hmacInit)(JNIEnv *env, jobject self, jlong ctx,
                                        jbyteArray key) {
    (void)self;
    jsize size = key ? (*env)->GetArrayLength(env, key) : 0;
    jbyte *bytes = key && size > 0 ? (*env)->GetByteArrayElements(env, key, NULL) : NULL;
    if (key && size > 0 && !bytes) return;
    fk_hmac_init(from_handle(ctx), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, key, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL JNI_FN(hmacUpdate)(JNIEnv *env, jobject self, jlong ctx,
                                          jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return;
    fk_hmac_update(from_handle(ctx), (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
}

JNIEXPORT jint JNICALL JNI_FN(hmacFinal)(JNIEnv *env, jobject self, jlong ctx,
                                        jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    if (!out || size <= 0) return fk_error_eagain();
    jbyte *bytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!bytes) return fk_error_eagain();
    int result = fk_hmac_final(from_handle(ctx), (uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(crcCalc)(JNIEnv *env, jobject self, jint id, jint crc,
                                       jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return 0;
    int result = fk_crc_calc(id, crc, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(crcCalcCustom)(JNIEnv *env, jobject self, jint le, jint bits,
                                             jint poly, jint crc, jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return 0;
    int result = fk_crc_calc_custom(le, bits, poly, crc, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(adler32Update)(JNIEnv *env, jobject self, jint adler,
                                             jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return 0;
    int result = fk_adler32_update(adler, (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(base64Encode)(JNIEnv *env, jobject self, jbyteArray data,
                                            jbyteArray out) {
    (void)self;
    jsize dataSize = data ? (*env)->GetArrayLength(env, data) : 0;
    jsize outSize = out ? (*env)->GetArrayLength(env, out) : 0;
    if (!out || outSize <= 0) return fk_error_eagain();
    jbyte *dataBytes = data && dataSize > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && dataSize > 0 && !dataBytes) return fk_error_eagain();
    jbyte *outBytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!outBytes) {
        if (dataBytes) (*env)->ReleaseByteArrayElements(env, data, dataBytes, JNI_ABORT);
        return fk_error_eagain();
    }
    int result = fk_base64_encode((const uint8_t *)dataBytes, dataSize,
                                  (uint8_t *)outBytes, outSize);
    if (dataBytes) (*env)->ReleaseByteArrayElements(env, data, dataBytes, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, out, outBytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(base64Decode)(JNIEnv *env, jobject self, jstring value,
                                            jbyteArray out) {
    (void)self;
    const char *chars = get_utf(env, value);
    jsize outSize = out ? (*env)->GetArrayLength(env, out) : 0;
    jbyte *outBytes = out && outSize > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (out && outSize > 0 && !outBytes) {
        release_utf(env, value, chars);
        return fk_error_eagain();
    }
    int result = fk_base64_decode(chars, (uint8_t *)outBytes, outSize);
    if (outBytes) (*env)->ReleaseByteArrayElements(env, out, outBytes, 0);
    release_utf(env, value, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(aesAlloc)(JNIEnv *env, jobject self) {
    (void)env; (void)self;
    return to_handle(fk_aes_alloc());
}

JNIEXPORT void JNICALL JNI_FN(aesFree)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    fk_aes_free(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(aesInit)(JNIEnv *env, jobject self, jlong ctx, jbyteArray key,
                                       jint keyBits, jboolean decrypt) {
    (void)self;
    jsize size = key ? (*env)->GetArrayLength(env, key) : 0;
    jbyte *bytes = key && size > 0 ? (*env)->GetByteArrayElements(env, key, NULL) : NULL;
    if (!key || !bytes) return fk_error_eagain();
    int result = fk_aes_init(from_handle(ctx), (const uint8_t *)bytes, keyBits,
                             decrypt ? 1 : 0);
    (*env)->ReleaseByteArrayElements(env, key, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(aesCrypt)(JNIEnv *env, jobject self, jlong ctx,
                                        jbyteArray data, jbyteArray iv) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return fk_error_eagain();
    jbyte *ivBytes = iv ? (*env)->GetByteArrayElements(env, iv, NULL) : NULL;
    if (iv && !ivBytes) {
        if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
        return fk_error_eagain();
    }
    int result = fk_aes_crypt(from_handle(ctx), (uint8_t *)bytes, size / 16,
                              (uint8_t *)ivBytes);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, 0);
    if (ivBytes) (*env)->ReleaseByteArrayElements(env, iv, ivBytes, 0);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(fileMap)(JNIEnv *env, jobject self, jstring path) {
    (void)self;
    const char *chars = get_utf(env, path);
    jlong result = to_handle(fk_file_map(chars));
    release_utf(env, path, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(fileMapSize)(JNIEnv *env, jobject self, jlong mapping) {
    (void)env; (void)self;
    return fk_file_map_size(from_handle(mapping));
}

JNIEXPORT jint JNICALL JNI_FN(fileMapCopy)(JNIEnv *env, jobject self, jlong mapping,
                                           jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    jbyte *bytes = out && size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (out && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_file_map_copy(from_handle(mapping), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT void JNICALL JNI_FN(fileMapClose)(JNIEnv *env, jobject self, jlong mapping) {
    (void)env; (void)self;
    fk_file_map_close(from_handle(mapping));
}

/* ==================== P2: hardware contexts ==================== */

JNIEXPORT jint JNICALL JNI_FN(hwdeviceFindType)(JNIEnv *env, jobject self, jstring name) {
    (void)self;
    const char *chars = get_utf(env, name);
    int result = fk_hwdevice_find_type(chars);
    release_utf(env, name, chars);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(hwdeviceTypeName)(JNIEnv *env, jobject self, jint type) {
    (void)self;
    return new_string(env, fk_hwdevice_type_name(type));
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceIterateTypes)(JNIEnv *env, jobject self, jint prev) {
    (void)env; (void)self;
    return fk_hwdevice_iterate_types(prev);
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceCtxAlloc)(JNIEnv *env, jobject self, jint type) {
    (void)env; (void)self;
    return to_handle(fk_hwdevice_ctx_alloc(type));
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceCtxInit)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    return fk_hwdevice_ctx_init(from_handle(ref));
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceCtxCreate)(JNIEnv *env, jobject self, jint type,
                                                  jstring device, jlong dict, jint flags) {
    (void)self;
    const char *chars = get_utf(env, device);
    jlong result = to_handle(fk_hwdevice_ctx_create(type, chars, from_handle(dict), flags));
    release_utf(env, device, chars);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceCtxCreateDerived)(JNIEnv *env, jobject self, jint type,
                                                         jlong src, jint flags) {
    (void)env; (void)self;
    return to_handle(fk_hwdevice_ctx_create_derived(type, from_handle(src), flags));
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceCtxCreateDerivedOpts)(JNIEnv *env, jobject self,
                                                             jint type, jlong src,
                                                             jlong dict, jint flags) {
    (void)env; (void)self;
    return to_handle(fk_hwdevice_ctx_create_derived_opts(
        type, from_handle(src), from_handle(dict), flags));
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceCtxRef)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    return to_handle(fk_hwdevice_ctx_ref(from_handle(ref)));
}

JNIEXPORT void JNICALL JNI_FN(hwdeviceCtxUnref)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    fk_hwdevice_ctx_unref(from_handle(ref));
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceCtxType)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    return fk_hwdevice_ctx_type(from_handle(ref));
}

JNIEXPORT jlong JNICALL JNI_FN(hwframeCtxAlloc)(JNIEnv *env, jobject self, jlong deviceRef) {
    (void)env; (void)self;
    return to_handle(fk_hwframe_ctx_alloc(from_handle(deviceRef)));
}

JNIEXPORT jint JNICALL JNI_FN(hwframeCtxInit)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    return fk_hwframe_ctx_init(from_handle(ref));
}

JNIEXPORT void JNICALL JNI_FN(hwframeCtxUnref)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    fk_hwframe_ctx_unref(from_handle(ref));
}

JNIEXPORT jint JNICALL JNI_FN(hwframeCtxGetInt)(JNIEnv *env, jobject self, jlong ref,
                                                jint field) {
    (void)env; (void)self;
    return fk_hwframe_ctx_get_int(from_handle(ref), field);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeCtxSetInt)(JNIEnv *env, jobject self, jlong ref,
                                                jint field, jint value) {
    (void)env; (void)self;
    return fk_hwframe_ctx_set_int(from_handle(ref), field, value);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeGetBuffer)(JNIEnv *env, jobject self, jlong ctx,
                                                 jlong frame, jint flags) {
    (void)env; (void)self;
    return fk_hwframe_get_buffer(from_handle(ctx), from_handle(frame), flags);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeGetTransferBuffer)(JNIEnv *env, jobject self, jlong ctx,
                                                        jlong frame) {
    (void)env; (void)self;
    return fk_hwframe_get_transfer_buffer(from_handle(ctx), from_handle(frame));
}

JNIEXPORT jint JNICALL JNI_FN(hwframeTransferData)(JNIEnv *env, jobject self, jlong dst,
                                                   jlong src, jint flags) {
    (void)env; (void)self;
    return fk_hwframe_transfer_data(from_handle(dst), from_handle(src), flags);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeMap)(JNIEnv *env, jobject self, jlong dst, jlong src,
                                          jint flags) {
    (void)env; (void)self;
    return fk_hwframe_map(from_handle(dst), from_handle(src), flags);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeTransferFormatCount)(JNIEnv *env, jobject self, jlong ctx,
                                                          jint direction) {
    (void)env; (void)self;
    return fk_hwframe_transfer_format_count(from_handle(ctx), direction);
}

JNIEXPORT jint JNICALL JNI_FN(hwframeTransferFormatAt)(JNIEnv *env, jobject self, jlong ctx,
                                                       jint direction, jint index) {
    (void)env; (void)self;
    return fk_hwframe_transfer_format_at(from_handle(ctx), direction, index);
}

JNIEXPORT jlong JNICALL JNI_FN(hwframeCtxCreateDerived)(JNIEnv *env, jobject self,
                                                        jint format, jlong derivedDevice,
                                                        jlong sourceFrames, jint flags) {
    (void)env; (void)self;
    return to_handle(fk_hwframe_ctx_create_derived(
        format, from_handle(derivedDevice), from_handle(sourceFrames), flags));
}

JNIEXPORT jlong JNICALL JNI_FN(hwdeviceConstraints)(JNIEnv *env, jobject self, jlong ref) {
    (void)env; (void)self;
    return to_handle(fk_hwdevice_constraints(from_handle(ref)));
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceConstraintsGetInt)(JNIEnv *env, jobject self,
                                                         jlong constraints, jint field) {
    (void)env; (void)self;
    return fk_hwdevice_constraints_get_int(from_handle(constraints), field);
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceConstraintsFormatCount)(JNIEnv *env, jobject self,
                                                              jlong constraints, jint which) {
    (void)env; (void)self;
    return fk_hwdevice_constraints_format_count(from_handle(constraints), which);
}

JNIEXPORT jint JNICALL JNI_FN(hwdeviceConstraintsFormatAt)(JNIEnv *env, jobject self,
                                                           jlong constraints, jint which,
                                                           jint index) {
    (void)env; (void)self;
    return fk_hwdevice_constraints_format_at(from_handle(constraints), which, index);
}

JNIEXPORT void JNICALL JNI_FN(hwdeviceConstraintsFree)(JNIEnv *env, jobject self,
                                                       jlong constraints) {
    (void)env; (void)self;
    fk_hwdevice_constraints_free(from_handle(constraints));
}

JNIEXPORT jint JNICALL JNI_FN(frameSetHwFramesCtx)(JNIEnv *env, jobject self, jlong frame,
                                                   jlong ref) {
    (void)env; (void)self;
    return fk_frame_set_hw_frames_ctx(from_handle(frame), from_handle(ref));
}

JNIEXPORT jlong JNICALL JNI_FN(frameGetHwFramesCtx)(JNIEnv *env, jobject self, jlong frame) {
    (void)env; (void)self;
    return to_handle(fk_frame_get_hw_frames_ctx(from_handle(frame)));
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetHwDeviceCtx)(JNIEnv *env, jobject self, jlong ctx,
                                                   jlong ref) {
    (void)env; (void)self;
    return fk_avctx_set_hw_device_ctx(from_handle(ctx), from_handle(ref));
}

JNIEXPORT jlong JNICALL JNI_FN(avctxGetHwDeviceCtx)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return to_handle(fk_avctx_get_hw_device_ctx(from_handle(ctx)));
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetHwFramesCtx)(JNIEnv *env, jobject self, jlong ctx,
                                                   jlong ref) {
    (void)env; (void)self;
    return fk_avctx_set_hw_frames_ctx(from_handle(ctx), from_handle(ref));
}

JNIEXPORT jlong JNICALL JNI_FN(avctxGetHwFramesCtx)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return to_handle(fk_avctx_get_hw_frames_ctx(from_handle(ctx)));
}

/* ==================== P2: subtitles ==================== */

JNIEXPORT jlong JNICALL JNI_FN(subtitleAlloc)(JNIEnv *env, jobject self) {
    (void)env; (void)self;
    return to_handle(fk_subtitle_alloc());
}

JNIEXPORT void JNICALL JNI_FN(subtitleFree)(JNIEnv *env, jobject self, jlong subtitle) {
    (void)env; (void)self;
    fk_subtitle_free(from_handle(subtitle));
}

JNIEXPORT void JNICALL JNI_FN(subtitleClear)(JNIEnv *env, jobject self, jlong subtitle) {
    (void)env; (void)self;
    fk_subtitle_clear(from_handle(subtitle));
}

JNIEXPORT jint JNICALL JNI_FN(subtitleDecode)(JNIEnv *env, jobject self, jlong avctx,
                                              jlong packet, jlong subtitle,
                                              jintArray got) {
    (void)self;
    int gotValue = 0;
    int result = fk_subtitle_decode(from_handle(avctx), from_handle(packet),
                                    from_handle(subtitle), &gotValue);
    if (got) {
        jint value = gotValue;
        (*env)->SetIntArrayRegion(env, got, 0, 1, &value);
    }
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(subtitleEncode)(JNIEnv *env, jobject self, jlong avctx,
                                              jlong subtitle, jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    if (!out || size <= 0) return fk_error_eagain();
    jbyte *bytes = (*env)->GetByteArrayElements(env, out, NULL);
    if (!bytes) return fk_error_eagain();
    int result = fk_subtitle_encode(from_handle(avctx), from_handle(subtitle),
                                    (uint8_t *)bytes, size);
    (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(subtitleGetInt)(JNIEnv *env, jobject self, jlong subtitle,
                                              jint field) {
    (void)env; (void)self;
    return fk_subtitle_get_int(from_handle(subtitle), field);
}

JNIEXPORT void JNICALL JNI_FN(subtitleSetInt)(JNIEnv *env, jobject self, jlong subtitle,
                                              jint field, jint value) {
    (void)env; (void)self;
    fk_subtitle_set_int(from_handle(subtitle), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(subtitleGetPts)(JNIEnv *env, jobject self, jlong subtitle) {
    (void)env; (void)self;
    return (jlong)fk_subtitle_get_pts(from_handle(subtitle));
}

JNIEXPORT void JNICALL JNI_FN(subtitleSetPts)(JNIEnv *env, jobject self, jlong subtitle,
                                              jlong pts) {
    (void)env; (void)self;
    fk_subtitle_set_pts(from_handle(subtitle), pts);
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectCount)(JNIEnv *env, jobject self, jlong subtitle) {
    (void)env; (void)self;
    return fk_subtitle_rect_count(from_handle(subtitle));
}

JNIEXPORT jstring JNICALL JNI_FN(subtitleRectText)(JNIEnv *env, jobject self, jlong subtitle,
                                                   jint index) {
    (void)self;
    return new_string(env, fk_subtitle_rect_text(from_handle(subtitle), index));
}

JNIEXPORT jstring JNICALL JNI_FN(subtitleRectAss)(JNIEnv *env, jobject self, jlong subtitle,
                                                  jint index) {
    (void)self;
    return new_string(env, fk_subtitle_rect_ass(from_handle(subtitle), index));
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectGetInt)(JNIEnv *env, jobject self, jlong subtitle,
                                                  jint index, jint field) {
    (void)env; (void)self;
    return fk_subtitle_rect_get_int(from_handle(subtitle), index, field);
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectLinesize)(JNIEnv *env, jobject self, jlong subtitle,
                                                    jint index, jint plane) {
    (void)env; (void)self;
    return fk_subtitle_rect_get_linesize(from_handle(subtitle), index, plane);
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectCopyData)(JNIEnv *env, jobject self, jlong subtitle,
                                                    jint index, jint plane, jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    jbyte *bytes = out && size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (out && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_subtitle_rect_copy_data(from_handle(subtitle), index, plane,
                                            (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(subtitleAddRect)(JNIEnv *env, jobject self, jlong subtitle,
                                               jint type, jint x, jint y, jint w, jint h) {
    (void)env; (void)self;
    return fk_subtitle_add_rect(from_handle(subtitle), type, x, y, w, h);
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectSetText)(JNIEnv *env, jobject self, jlong subtitle,
                                                   jint index, jstring text) {
    (void)self;
    const char *chars = get_utf(env, text);
    int result = fk_subtitle_rect_set_text(from_handle(subtitle), index, chars);
    release_utf(env, text, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(subtitleRectSetAss)(JNIEnv *env, jobject self, jlong subtitle,
                                                  jint index, jstring ass) {
    (void)self;
    const char *chars = get_utf(env, ass);
    int result = fk_subtitle_rect_set_ass(from_handle(subtitle), index, chars);
    release_utf(env, ass, chars);
    return result;
}

/* ==================== P2: programs, chapters, stream groups ==================== */

JNIEXPORT jint JNICALL JNI_FN(formatNbPrograms)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return fk_format_nb_programs(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatGetProgram)(JNIEnv *env, jobject self, jlong ctx,
                                                 jint index) {
    (void)env; (void)self;
    return to_handle(fk_format_get_program(from_handle(ctx), index));
}

JNIEXPORT jint JNICALL JNI_FN(formatNbChapters)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return fk_format_nb_chapters(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatGetChapter)(JNIEnv *env, jobject self, jlong ctx,
                                                 jint index) {
    (void)env; (void)self;
    return to_handle(fk_format_get_chapter(from_handle(ctx), index));
}

JNIEXPORT jint JNICALL JNI_FN(formatNbStreamGroups)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return fk_format_nb_stream_groups(from_handle(ctx));
}

JNIEXPORT jlong JNICALL JNI_FN(formatGetStreamGroup)(JNIEnv *env, jobject self, jlong ctx,
                                                     jint index) {
    (void)env; (void)self;
    return to_handle(fk_format_get_stream_group(from_handle(ctx), index));
}

JNIEXPORT jlong JNICALL JNI_FN(formatNewProgram)(JNIEnv *env, jobject self, jlong ctx,
                                                 jint id) {
    (void)env; (void)self;
    return to_handle(fk_format_new_program(from_handle(ctx), id));
}

JNIEXPORT jint JNICALL JNI_FN(formatProgramAddStreamIndex)(JNIEnv *env, jobject self,
                                                           jlong ctx, jint programId,
                                                           jint streamIndex) {
    (void)env; (void)self;
    return fk_format_program_add_stream_index(from_handle(ctx), programId, streamIndex);
}

JNIEXPORT jlong JNICALL JNI_FN(formatFindProgramFromStream)(JNIEnv *env, jobject self,
                                                            jlong ctx, jlong last,
                                                            jint streamIndex) {
    (void)env; (void)self;
    return to_handle(fk_format_find_program_from_stream(from_handle(ctx),
                                                        from_handle(last), streamIndex));
}

JNIEXPORT jint JNICALL JNI_FN(formatProgramCopy)(JNIEnv *env, jobject self, jlong dst,
                                                 jlong src, jint programId, jint flags) {
    (void)env; (void)self;
    return fk_format_program_copy(from_handle(dst), from_handle(src), programId, flags);
}

JNIEXPORT jlong JNICALL JNI_FN(formatStreamGroupCreate)(JNIEnv *env, jobject self, jlong ctx,
                                                        jint type, jlong dict) {
    (void)env; (void)self;
    return to_handle(fk_format_stream_group_create(from_handle(ctx), type,
                                                   from_handle(dict)));
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupAddStream)(JNIEnv *env, jobject self, jlong group,
                                                    jlong stream) {
    (void)env; (void)self;
    return fk_stream_group_add_stream(from_handle(group), from_handle(stream));
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupAddStreamGroup)(JNIEnv *env, jobject self,
                                                         jlong group, jlong child) {
    (void)env; (void)self;
    return fk_stream_group_add_stream_group(from_handle(group), from_handle(child));
}

JNIEXPORT jstring JNICALL JNI_FN(streamGroupName)(JNIEnv *env, jobject self, jint type) {
    (void)self;
    return new_string(env, fk_stream_group_name(type));
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupGetInt)(JNIEnv *env, jobject self, jlong group,
                                                 jint field) {
    (void)env; (void)self;
    return fk_stream_group_get_int(from_handle(group), field);
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupSetInt)(JNIEnv *env, jobject self, jlong group,
                                                 jint field, jint value) {
    (void)env; (void)self;
    return fk_stream_group_set_int(from_handle(group), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(streamGroupGetId)(JNIEnv *env, jobject self, jlong group) {
    (void)env; (void)self;
    return (jlong)fk_stream_group_get_id(from_handle(group));
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupSetId)(JNIEnv *env, jobject self, jlong group,
                                                jlong value) {
    (void)env; (void)self;
    return fk_stream_group_set_id(from_handle(group), value);
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupMetadataCount)(JNIEnv *env, jobject self,
                                                        jlong group) {
    (void)env; (void)self;
    return fk_stream_group_metadata_count(from_handle(group));
}

JNIEXPORT jstring JNICALL JNI_FN(streamGroupMetadataKeyAt)(JNIEnv *env, jobject self,
                                                           jlong group, jint index) {
    (void)self;
    return new_string(env, fk_stream_group_metadata_key_at(from_handle(group), index));
}

JNIEXPORT jstring JNICALL JNI_FN(streamGroupMetadataValueAt)(JNIEnv *env, jobject self,
                                                             jlong group, jint index) {
    (void)self;
    return new_string(env, fk_stream_group_metadata_value_at(from_handle(group), index));
}

JNIEXPORT jstring JNICALL JNI_FN(streamGroupMetadataGet)(JNIEnv *env, jobject self,
                                                         jlong group, jstring key) {
    (void)self;
    const char *chars = get_utf(env, key);
    jstring result = new_string(env, fk_stream_group_metadata_get(from_handle(group), chars));
    release_utf(env, key, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupMetadataSet)(JNIEnv *env, jobject self, jlong group,
                                                      jstring key, jstring value) {
    (void)self;
    const char *k = get_utf(env, key);
    const char *v = get_utf(env, value);
    int result = fk_stream_group_metadata_set(from_handle(group), k, v);
    release_utf(env, key, k);
    release_utf(env, value, v);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(streamGroupEntryType)(JNIEnv *env, jobject self, jlong group,
                                                    jint index) {
    (void)env; (void)self;
    return fk_stream_group_entry_type(from_handle(group), index);
}

JNIEXPORT jlong JNICALL JNI_FN(streamGroupEntryStream)(JNIEnv *env, jobject self, jlong group,
                                                       jint index) {
    (void)env; (void)self;
    return to_handle(fk_stream_group_entry_stream(from_handle(group), index));
}

JNIEXPORT jlong JNICALL JNI_FN(streamGroupEntryGroup)(JNIEnv *env, jobject self, jlong group,
                                                      jint index) {
    (void)env; (void)self;
    return to_handle(fk_stream_group_entry_group(from_handle(group), index));
}

JNIEXPORT jint JNICALL JNI_FN(programGetInt)(JNIEnv *env, jobject self, jlong program,
                                             jint field) {
    (void)env; (void)self;
    return fk_program_get_int(from_handle(program), field);
}

JNIEXPORT jint JNICALL JNI_FN(programSetInt)(JNIEnv *env, jobject self, jlong program,
                                             jint field, jint value) {
    (void)env; (void)self;
    return fk_program_set_int(from_handle(program), field, value);
}

JNIEXPORT jlong JNICALL JNI_FN(programGetInt64)(JNIEnv *env, jobject self, jlong program,
                                                jint field) {
    (void)env; (void)self;
    return (jlong)fk_program_get_int64(from_handle(program), field);
}

JNIEXPORT jint JNICALL JNI_FN(programStreamCount)(JNIEnv *env, jobject self, jlong program) {
    (void)env; (void)self;
    return fk_program_stream_count(from_handle(program));
}

JNIEXPORT jint JNICALL JNI_FN(programStreamIndexAt)(JNIEnv *env, jobject self, jlong program,
                                                    jint index) {
    (void)env; (void)self;
    return fk_program_stream_index_at(from_handle(program), index);
}

JNIEXPORT jint JNICALL JNI_FN(programMetadataCount)(JNIEnv *env, jobject self, jlong program) {
    (void)env; (void)self;
    return fk_program_metadata_count(from_handle(program));
}

JNIEXPORT jstring JNICALL JNI_FN(programMetadataKeyAt)(JNIEnv *env, jobject self,
                                                       jlong program, jint index) {
    (void)self;
    return new_string(env, fk_program_metadata_key_at(from_handle(program), index));
}

JNIEXPORT jstring JNICALL JNI_FN(programMetadataValueAt)(JNIEnv *env, jobject self,
                                                         jlong program, jint index) {
    (void)self;
    return new_string(env, fk_program_metadata_value_at(from_handle(program), index));
}

JNIEXPORT jstring JNICALL JNI_FN(programMetadataGet)(JNIEnv *env, jobject self, jlong program,
                                                     jstring key) {
    (void)self;
    const char *chars = get_utf(env, key);
    jstring result = new_string(env, fk_program_metadata_get(from_handle(program), chars));
    release_utf(env, key, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(programMetadataSet)(JNIEnv *env, jobject self, jlong program,
                                                  jstring key, jstring value) {
    (void)self;
    const char *k = get_utf(env, key);
    const char *v = get_utf(env, value);
    int result = fk_program_metadata_set(from_handle(program), k, v);
    release_utf(env, key, k);
    release_utf(env, value, v);
    return result;
}

JNIEXPORT jlong JNICALL JNI_FN(chapterGetId)(JNIEnv *env, jobject self, jlong chapter) {
    (void)env; (void)self;
    return (jlong)fk_chapter_get_id(from_handle(chapter));
}

JNIEXPORT jlong JNICALL JNI_FN(chapterTimeBase)(JNIEnv *env, jobject self, jlong chapter) {
    (void)env; (void)self;
    int num = 0, den = 0;
    if (fk_chapter_get_time_base(from_handle(chapter), &num, &den) < 0) return 0;
    return ((jlong)num << 32) | ((jlong)den & 0xFFFFFFFFL);
}

JNIEXPORT jlong JNICALL JNI_FN(chapterGetStart)(JNIEnv *env, jobject self, jlong chapter) {
    (void)env; (void)self;
    return (jlong)fk_chapter_get_start(from_handle(chapter));
}

JNIEXPORT jlong JNICALL JNI_FN(chapterGetEnd)(JNIEnv *env, jobject self, jlong chapter) {
    (void)env; (void)self;
    return (jlong)fk_chapter_get_end(from_handle(chapter));
}

JNIEXPORT jint JNICALL JNI_FN(chapterMetadataCount)(JNIEnv *env, jobject self, jlong chapter) {
    (void)env; (void)self;
    return fk_chapter_metadata_count(from_handle(chapter));
}

JNIEXPORT jstring JNICALL JNI_FN(chapterMetadataKeyAt)(JNIEnv *env, jobject self,
                                                       jlong chapter, jint index) {
    (void)self;
    return new_string(env, fk_chapter_metadata_key_at(from_handle(chapter), index));
}

JNIEXPORT jstring JNICALL JNI_FN(chapterMetadataValueAt)(JNIEnv *env, jobject self,
                                                         jlong chapter, jint index) {
    (void)self;
    return new_string(env, fk_chapter_metadata_value_at(from_handle(chapter), index));
}

JNIEXPORT jstring JNICALL JNI_FN(chapterMetadataGet)(JNIEnv *env, jobject self, jlong chapter,
                                                     jstring key) {
    (void)self;
    const char *chars = get_utf(env, key);
    jstring result = new_string(env, fk_chapter_metadata_get(from_handle(chapter), chars));
    release_utf(env, key, chars);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(chapterMetadataSet)(JNIEnv *env, jobject self, jlong chapter,
                                                  jstring key, jstring value) {
    (void)self;
    const char *k = get_utf(env, key);
    const char *v = get_utf(env, value);
    int result = fk_chapter_metadata_set(from_handle(chapter), k, v);
    release_utf(env, key, k);
    release_utf(env, value, v);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(avctxSetSubtitleHeader)(JNIEnv *env, jobject self, jlong ctx,
                                                      jbyteArray data) {
    (void)self;
    jsize size = data ? (*env)->GetArrayLength(env, data) : 0;
    jbyte *bytes = data && size > 0 ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (data && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avctx_set_subtitle_header(from_handle(ctx),
                                              (const uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(avctxSubtitleHeaderSize)(JNIEnv *env, jobject self, jlong ctx) {
    (void)env; (void)self;
    return fk_avctx_get_subtitle_header_size(from_handle(ctx));
}

JNIEXPORT jint JNICALL JNI_FN(avctxCopySubtitleHeader)(JNIEnv *env, jobject self, jlong ctx,
                                                       jbyteArray out) {
    (void)self;
    jsize size = out ? (*env)->GetArrayLength(env, out) : 0;
    jbyte *bytes = out && size > 0 ? (*env)->GetByteArrayElements(env, out, NULL) : NULL;
    if (out && size > 0 && !bytes) return fk_error_eagain();
    int result = fk_avctx_copy_subtitle_header(from_handle(ctx), (uint8_t *)bytes, size);
    if (bytes) (*env)->ReleaseByteArrayElements(env, out, bytes, 0);
    return result;
}
