/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 */

#include "ffmpeg_kmp.h"

#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#if defined(__linux__) && !defined(__ANDROID__)
#include <fcntl.h>
#include <stdarg.h>
#include <unistd.h>

/*
 * FFmpeg is compiled with _FILE_OFFSET_BITS=64, so glibc headers redirect
 * fcntl() to fcntl64(). Kotlin/Native's bundled glibc sysroot predates that
 * alias; provide the symbol here so the static link resolves it.
 */
int fcntl64(int fd, int cmd, ...) {
    va_list args;
    va_start(args, cmd);
    void *arg = va_arg(args, void *);
    va_end(args);
    return fcntl(fd, cmd, arg);
}
#endif

#include <libavcodec/avcodec.h>
#include <libavcodec/bsf.h>
#if defined(__ANDROID__)
#include <libavcodec/jni.h>
#endif
#include <libavdevice/avdevice.h>
#include <libavfilter/avfilter.h>
#include <libavfilter/buffersink.h>
#include <libavfilter/buffersrc.h>
#include <libavformat/avformat.h>
#include <libavutil/adler32.h>
#include <libavutil/aes.h>
#include <libavutil/base64.h>
#include <libavutil/buffer.h>
#include <libavutil/channel_layout.h>
#include <libavutil/crc.h>
#include <libavutil/dict.h>
#include <libavutil/opt.h>
#include <libavutil/error.h>
#include <libavutil/file.h>
#include <libavutil/frame.h>
#include <libavutil/hmac.h>
#include <libavutil/hwcontext.h>
#include <libavutil/imgutils.h>
#include <libavutil/log.h>
#include <libavutil/md5.h>
#include <libavutil/mem.h>
#include <libavutil/pixdesc.h>
#include <libavutil/samplefmt.h>
#include <libavutil/sha.h>
#include <libavutil/sha512.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>

typedef struct fk_dict {
    AVDictionary *value;
} fk_dict;

/* FK_CODEC_CONTEXT_FIELD_* */
enum {
    FK_CTX_WIDTH = 0,
    FK_CTX_HEIGHT = 1,
    FK_CTX_FORMAT = 2,
    FK_CTX_SAMPLE_RATE = 3,
    FK_CTX_CHANNELS = 4,
    FK_CTX_PROFILE = 5,
    FK_CTX_LEVEL = 6,
    FK_CTX_FRAME_SIZE = 7,
    FK_CTX_THREAD_COUNT = 8,
    FK_CTX_FLAGS = 9,
    FK_CTX_FLAGS2 = 10,
    FK_CTX_GOP_SIZE = 11,
    FK_CTX_MAX_B_FRAMES = 12,
    FK_CTX_SAMPLE_FORMAT = 13,
};

/* FK_CODEC_CONTEXT_INT64_FIELD_* */
enum {
    FK_CTX_BIT_RATE = 0,
};

/* FK_CODEC_CONTEXT_RATIONAL_FIELD_* */
enum {
    FK_CTX_TIME_BASE = 0,
    FK_CTX_FRAMERATE = 1,
    FK_CTX_SAMPLE_ASPECT_RATIO = 2,
};

/* FK_CODEC_PARAMETERS_FIELD_* */
enum {
    FK_PAR_WIDTH = 0,
    FK_PAR_HEIGHT = 1,
    FK_PAR_FORMAT = 2,
    FK_PAR_SAMPLE_RATE = 3,
    FK_PAR_CHANNELS = 4,
    FK_PAR_PROFILE = 5,
    FK_PAR_LEVEL = 6,
    FK_PAR_FRAME_SIZE = 7,
    FK_PAR_CODEC_ID = 8,
    FK_PAR_CODEC_TYPE = 9,
    FK_PAR_CODEC_TAG = 10,
};

/* FK_CODEC_PARAMETERS_INT64_FIELD_* */
enum {
    FK_PAR_BIT_RATE = 0,
};

/* FK_CODEC_PARAMETERS_RATIONAL_FIELD_* */
enum {
    FK_PAR_SAMPLE_ASPECT_RATIO = 0,
};

/* FK_PACKET_FIELD_* */
enum {
    FK_PKT_PTS = 0,
    FK_PKT_DTS = 1,
    FK_PKT_DURATION = 2,
    FK_PKT_STREAM_INDEX = 3,
    FK_PKT_FLAGS = 4,
};

static _Thread_local int fk_last_error_value = 0;

#if defined(__ANDROID__)
int fk_jni_set_java_vm(void *vm) {
    return av_jni_set_java_vm(vm, NULL);
}
#endif

static void fk_set_last_error(int error) { fk_last_error_value = error; }

static _Thread_local char *fk_string_buffer = NULL;

static const char *fk_keep_string(char *value) {
    av_free(fk_string_buffer);
    fk_string_buffer = value;
    return value;
}

static AVDictionary **fk_dict_options(void *dict) {
    return dict ? &((fk_dict *)dict)->value : NULL;
}

/* ==================== Versions ==================== */

const char *fk_version_info(void) { return av_version_info(); }
const char *fk_configuration(void) { return avutil_configuration(); }
const char *fk_license(void) { return avutil_license(); }

int fk_last_error(void) { return fk_last_error_value; }

unsigned fk_avutil_version(void) { return avutil_version(); }
unsigned fk_avcodec_version(void) { return avcodec_version(); }
unsigned fk_avformat_version(void) { return avformat_version(); }
unsigned fk_avfilter_version(void) { return avfilter_version(); }
unsigned fk_swscale_version(void) { return swscale_version(); }
unsigned fk_swresample_version(void) { return swresample_version(); }
unsigned fk_avdevice_version(void) { return avdevice_version(); }

/* ==================== libavutil ==================== */

int fk_log_level(void) { return av_log_get_level(); }
void fk_log_set_level(int level) { av_log_set_level(level); }
void fk_log_message(int level, const char *message) {
    av_log(NULL, level, "%s", message ? message : "");
}

int fk_error_eagain(void) { return AVERROR(EAGAIN); }
int fk_error_eof(void) { return AVERROR_EOF; }
int fk_error_eio(void) { return AVERROR(EIO); }

const char *fk_error_string(int error) {
    static _Thread_local char buffer[AV_ERROR_MAX_STRING_SIZE];
    if (av_strerror(error, buffer, sizeof(buffer)) < 0) {
        snprintf(buffer, sizeof(buffer), "Unknown error %d", error);
    }
    return buffer;
}

const char *fk_pix_fmt_name(int format) { return av_get_pix_fmt_name(format); }
int fk_pix_fmt_get(const char *name) { return name ? av_get_pix_fmt(name) : AV_PIX_FMT_NONE; }
const char *fk_sample_fmt_name(int format) { return av_get_sample_fmt_name(format); }
int fk_sample_fmt_get(const char *name) {
    return name ? av_get_sample_fmt(name) : AV_SAMPLE_FMT_NONE;
}
int fk_sample_fmt_bytes(int format) { return av_get_bytes_per_sample(format); }

void *fk_dict_create(void) {
    return av_mallocz(sizeof(fk_dict));
}

void fk_dict_free(void *dict) {
    fk_dict *d = dict;
    if (!d) return;
    av_dict_free(&d->value);
    av_free(d);
}

int fk_dict_set(void *dict, const char *key, const char *value) {
    if (!dict || !key) return AVERROR(EINVAL);
    return av_dict_set(fk_dict_options(dict), key, value, 0);
}

int fk_dict_set_int(void *dict, const char *key, fk_i64 value) {
    if (!dict || !key) return AVERROR(EINVAL);
    return av_dict_set_int(fk_dict_options(dict), key, value, 0);
}

const char *fk_dict_get(void *dict, const char *key) {
    if (!dict || !key) return NULL;
    AVDictionaryEntry *entry = av_dict_get(fk_dict_options(dict)[0], key, NULL, 0);
    return entry ? entry->value : NULL;
}

fk_i64 fk_dict_get_int(void *dict, const char *key, fk_i64 fallback) {
    const char *value = fk_dict_get(dict, key);
    if (!value || !*value) return fallback;
    char *end = NULL;
    long long parsed = strtoll(value, &end, 10);
    return end == value ? fallback : (int64_t)parsed;
}

int fk_dict_count(void *dict) {
    return dict ? av_dict_count(fk_dict_options(dict)[0]) : 0;
}

void *fk_frame_alloc(void) { return av_frame_alloc(); }

void fk_frame_free(void *frame) {
    AVFrame *f = frame;
    if (!f) return;
    av_frame_free(&f);
}

void fk_frame_unref(void *frame) {
    if (frame) av_frame_unref(frame);
}

int fk_frame_ref(void *dst, void *src) {
    if (!dst || !src) return AVERROR(EINVAL);
    return av_frame_ref(dst, src);
}

int fk_frame_get_buffer(void *frame, int align) {
    if (!frame) return AVERROR(EINVAL);
    return av_frame_get_buffer(frame, align);
}

int fk_frame_make_writable(void *frame) {
    if (!frame) return AVERROR(EINVAL);
    return av_frame_make_writable(frame);
}

int fk_frame_set_video(void *frame, int width, int height, int format) {
    AVFrame *f = frame;
    if (!f || width <= 0 || height <= 0) return AVERROR(EINVAL);
    f->width = width;
    f->height = height;
    f->format = format;
    return 0;
}

int fk_frame_set_audio(void *frame, int sample_rate, int format, int nb_samples, int channels) {
    AVFrame *f = frame;
    if (!f || sample_rate <= 0 || nb_samples < 0 || channels <= 0) return AVERROR(EINVAL);
    f->sample_rate = sample_rate;
    f->format = format;
    f->nb_samples = nb_samples;
    av_channel_layout_default(&f->ch_layout, channels);
    return 0;
}

int fk_frame_get_width(void *frame) { return frame ? ((AVFrame *)frame)->width : 0; }
int fk_frame_get_height(void *frame) { return frame ? ((AVFrame *)frame)->height : 0; }
int fk_frame_get_format(void *frame) { return frame ? ((AVFrame *)frame)->format : -1; }
fk_i64 fk_frame_get_pts(void *frame) { return frame ? ((AVFrame *)frame)->pts : 0; }
void fk_frame_set_pts(void *frame, fk_i64 pts) {
    if (frame) ((AVFrame *)frame)->pts = pts;
}
fk_i64 fk_frame_get_pkt_dts(void *frame) { return frame ? ((AVFrame *)frame)->pkt_dts : 0; }
fk_i64 fk_frame_get_duration(void *frame) { return frame ? ((AVFrame *)frame)->duration : 0; }
int fk_frame_get_nb_samples(void *frame) { return frame ? ((AVFrame *)frame)->nb_samples : 0; }
int fk_frame_get_sample_rate(void *frame) { return frame ? ((AVFrame *)frame)->sample_rate : 0; }
int fk_frame_get_channels(void *frame) {
    return frame ? ((AVFrame *)frame)->ch_layout.nb_channels : 0;
}
int fk_frame_is_key(void *frame) {
    return frame && (((AVFrame *)frame)->flags & AV_FRAME_FLAG_KEY);
}
int fk_frame_get_sample_aspect_ratio_num(void *frame) {
    return frame ? ((AVFrame *)frame)->sample_aspect_ratio.num : 0;
}
int fk_frame_get_sample_aspect_ratio_den(void *frame) {
    return frame ? ((AVFrame *)frame)->sample_aspect_ratio.den : 0;
}
void fk_frame_set_sample_aspect_ratio(void *frame, int num, int den) {
    if (!frame) return;
    ((AVFrame *)frame)->sample_aspect_ratio.num = num;
    ((AVFrame *)frame)->sample_aspect_ratio.den = den;
}

int fk_frame_get_linesize(void *frame, int plane) {
    if (!frame || plane < 0 || plane >= AV_NUM_DATA_POINTERS) return 0;
    return ((AVFrame *)frame)->linesize[plane];
}

static int fk_frame_is_audio(const AVFrame *f) {
    return f && f->nb_samples > 0 && f->width <= 0;
}

static int fk_frame_plane_limit(const AVFrame *f) {
    if (!f) return 0;
    if (fk_frame_is_audio(f)) {
        int channels = f->ch_layout.nb_channels;
        if (channels <= 0) return 0;
        return av_sample_fmt_is_planar(f->format) ? channels : 1;
    }
    return AV_NUM_DATA_POINTERS;
}

static uint8_t *fk_frame_plane_ptr(AVFrame *f, int plane) {
    if (!f || plane < 0 || plane >= fk_frame_plane_limit(f)) return NULL;
    if (f->extended_data) return f->extended_data[plane];
    if (plane >= AV_NUM_DATA_POINTERS) return NULL;
    return f->data[plane];
}

int fk_frame_get_plane_size(void *frame, int plane) {
    AVFrame *f = frame;
    if (!f || plane < 0 || plane >= fk_frame_plane_limit(f)) return 0;

    if (fk_frame_is_audio(f)) {
        int bytes = av_get_bytes_per_sample(f->format);
        int channels = f->ch_layout.nb_channels;
        if (bytes <= 0 || channels <= 0) return 0;
        if (av_sample_fmt_is_planar(f->format)) {
            return f->linesize[0] > 0 ? f->linesize[0] : f->nb_samples * bytes;
        }
        return f->linesize[0] > 0 ? f->linesize[0] : f->nb_samples * bytes * channels;
    }

    const AVPixFmtDescriptor *desc = av_pix_fmt_desc_get(f->format);
    if (!desc || f->width <= 0 || f->height <= 0) return 0;
    int height = f->height;
    if (plane == 1 || plane == 2) {
        height = AV_CEIL_RSHIFT(height, desc->log2_chroma_h);
    }
    if (f->linesize[plane] <= 0) return 0;
    return f->linesize[plane] * height;
}

int fk_frame_copy_plane(void *frame, int plane, uint8_t *out, int out_size) {
    AVFrame *f = frame;
    if (!f || out_size < 0 || (out_size > 0 && !out) ||
        plane < 0 || plane >= fk_frame_plane_limit(f)) {
        return AVERROR(EINVAL);
    }
    const uint8_t *src = fk_frame_plane_ptr(f, plane);
    if (!src) return 0;
    int size = fk_frame_get_plane_size(f, plane);
    if (size > out_size) size = out_size;
    if (size > 0) memcpy(out, src, (size_t)size);
    return size;
}

int fk_frame_write_plane(void *frame, int plane, const uint8_t *data, int data_size) {
    AVFrame *f = frame;
    if (!f || (data_size > 0 && !data) || data_size < 0 ||
        plane < 0 || plane >= fk_frame_plane_limit(f)) {
        return AVERROR(EINVAL);
    }
    uint8_t *dst = fk_frame_plane_ptr(f, plane);
    if (!dst) return data_size == 0 ? 0 : AVERROR(EINVAL);
    int size = fk_frame_get_plane_size(f, plane);
    if (data_size < size) size = data_size;
    if (size > 0) memcpy(dst, data, (size_t)size);
    return size;
}

/* ==================== AVBuffer, channel layouts, image/samples and options ==================== */

void *fk_buffer_alloc(int size) {
    if (size < 0) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *ref = av_buffer_alloc((size_t)size);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

void *fk_buffer_allocz(int size) {
    if (size < 0) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *ref = av_buffer_allocz((size_t)size);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

void *fk_buffer_ref(void *ref) {
    if (!ref) return NULL;
    AVBufferRef *result = av_buffer_ref(ref);
    if (!result) fk_set_last_error(AVERROR(ENOMEM));
    return result;
}

void fk_buffer_unref(void *ref) {
    AVBufferRef *r = ref;
    if (r) av_buffer_unref(&r);
}

int fk_buffer_is_writable(void *ref) {
    return ref && av_buffer_is_writable(ref);
}

void *fk_buffer_make_writable(void *ref) {
    if (!ref) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *r = ref;
    int ret = av_buffer_make_writable(&r);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return r;
}

int fk_buffer_get_size(void *ref) {
    return ref ? ((AVBufferRef *)ref)->size : 0;
}

int fk_buffer_copy_data(void *ref, uint8_t *out, int out_size) {
    AVBufferRef *r = ref;
    if (!r || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = r->size;
    if (size > out_size) size = out_size;
    if (size > 0 && r->data) memcpy(out, r->data, (size_t)size);
    return size;
}

int fk_buffer_write_data(void *ref, const uint8_t *data, int size) {
    AVBufferRef *r = ref;
    if (!r || size < 0 || !av_buffer_is_writable(r)) return AVERROR(EACCES);
    if (size == 0) return 0;
    if (!data) return AVERROR(EINVAL);
    if (size > r->size) size = r->size;
    if (size > 0 && r->data) memcpy(r->data, data, (size_t)size);
    return size;
}

void *fk_channel_layout_create(void) {
    AVChannelLayout *layout = av_mallocz(sizeof(*layout));
    if (!layout) fk_set_last_error(AVERROR(ENOMEM));
    return layout;
}

void fk_channel_layout_free(void *layout) {
    AVChannelLayout *l = layout;
    if (!l) return;
    av_channel_layout_uninit(l);
    av_free(l);
}

int fk_channel_layout_default(void *layout, int channels) {
    AVChannelLayout *l = layout;
    if (!l || channels <= 0) return AVERROR(EINVAL);
    av_channel_layout_uninit(l);
    av_channel_layout_default(l, channels);
    return 0;
}

int fk_channel_layout_from_string(void *layout, const char *value) {
    AVChannelLayout *l = layout;
    if (!l || !value) return AVERROR(EINVAL);
    av_channel_layout_uninit(l);
    int ret = av_channel_layout_from_string(l, value);
    if (ret < 0) {
        av_channel_layout_uninit(l);
        fk_set_last_error(ret);
    }
    return ret;
}

int fk_channel_layout_copy(void *dst, void *src) {
    if (!dst || !src) return AVERROR(EINVAL);
    return av_channel_layout_copy(dst, src);
}

void *fk_channel_layout_clone(void *src) {
    if (!src) return NULL;
    AVChannelLayout *copy = av_mallocz(sizeof(*copy));
    if (!copy) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    int ret = av_channel_layout_copy(copy, src);
    if (ret < 0) {
        av_channel_layout_uninit(copy);
        av_free(copy);
        fk_set_last_error(ret);
        return NULL;
    }
    return copy;
}

int fk_channel_layout_compare(void *a, void *b) {
    if (!a || !b) return AVERROR(EINVAL);
    return av_channel_layout_compare(a, b);
}

int fk_channel_layout_get_channels(void *layout) {
    return layout ? ((AVChannelLayout *)layout)->nb_channels : 0;
}

int fk_channel_layout_is_valid(void *layout) {
    return layout ? av_channel_layout_check(layout) : 0;
}

const char *fk_channel_layout_describe(void *layout) {
    if (!layout) return NULL;
    char *buffer = av_malloc(4096);
    if (!buffer) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    int ret = av_channel_layout_describe(layout, buffer, 4096);
    if (ret < 0) {
        av_free(buffer);
        fk_set_last_error(ret);
        return NULL;
    }
    return fk_keep_string(buffer);
}

int fk_channel_layout_channel_at(void *layout, int index) {
    if (!layout || index < 0) return AVERROR(EINVAL);
    return (int)av_channel_layout_channel_from_index(layout, (unsigned)index);
}

int fk_channel_layout_index_of_channel(void *layout, int channel) {
    if (!layout) return AVERROR(EINVAL);
    return av_channel_layout_index_from_channel(layout, (enum AVChannel)channel);
}

int fk_image_get_buffer_size(int format, int width, int height, int align) {
    return av_image_get_buffer_size((enum AVPixelFormat)format, width, height, align);
}

int fk_image_check_size(int width, int height) {
    return av_image_check_size((unsigned)width, (unsigned)height, 0, NULL);
}

int fk_image_get_linesize(int format, int width, int plane) {
    int linesizes[4] = {0, 0, 0, 0};
    if (plane < 0 || plane >= 4) return AVERROR(EINVAL);
    int ret = av_image_fill_linesizes(linesizes, (enum AVPixelFormat)format, width);
    if (ret < 0) return ret;
    return linesizes[plane];
}

int fk_image_get_bits_per_pixel(int format) {
    const AVPixFmtDescriptor *desc = av_pix_fmt_desc_get((enum AVPixelFormat)format);
    return desc ? av_get_bits_per_pixel(desc) : -1;
}

int fk_samples_get_buffer_size(int channels, int nb_samples, int format, int align) {
    int linesize = 0;
    return av_samples_get_buffer_size(&linesize, channels, nb_samples,
                                      (enum AVSampleFormat)format, align);
}

int fk_sample_fmt_is_planar(int format) {
    return av_sample_fmt_is_planar((enum AVSampleFormat)format);
}

int fk_get_packed_sample_fmt(int format) {
    return (int)av_get_packed_sample_fmt((enum AVSampleFormat)format);
}

int fk_get_planar_sample_fmt(int format) {
    return (int)av_get_planar_sample_fmt((enum AVSampleFormat)format);
}

int fk_opt_set(void *obj, const char *name, const char *value) {
    if (!obj || !name) return AVERROR(EINVAL);
    return av_opt_set(obj, name, value, AV_OPT_SEARCH_CHILDREN);
}

const char *fk_opt_get(void *obj, const char *name) {
    if (!obj || !name) return NULL;
    uint8_t *value = NULL;
    int ret = av_opt_get(obj, name, AV_OPT_SEARCH_CHILDREN, &value);
    if (ret < 0) {
        av_free(value);
        fk_set_last_error(ret);
        return NULL;
    }
    return fk_keep_string((char *)value);
}

int fk_opt_set_int(void *obj, const char *name, fk_i64 value) {
    if (!obj || !name) return AVERROR(EINVAL);
    return av_opt_set_int(obj, name, (int64_t)value, AV_OPT_SEARCH_CHILDREN);
}

fk_i64 fk_opt_get_int(void *obj, const char *name, fk_i64 fallback) {
    if (!obj || !name) return fallback;
    int64_t value = 0;
    int ret = av_opt_get_int(obj, name, AV_OPT_SEARCH_CHILDREN, &value);
    if (ret < 0) return fallback;
    return (fk_i64)value;
}

int fk_opt_set_double(void *obj, const char *name, double value) {
    if (!obj || !name) return AVERROR(EINVAL);
    return av_opt_set_double(obj, name, value, AV_OPT_SEARCH_CHILDREN);
}

double fk_opt_get_double(void *obj, const char *name, double fallback) {
    if (!obj || !name) return fallback;
    double value = 0.0;
    int ret = av_opt_get_double(obj, name, AV_OPT_SEARCH_CHILDREN, &value);
    if (ret < 0) return fallback;
    return value;
}

void fk_opt_set_defaults(void *obj) {
    if (obj) av_opt_set_defaults(obj);
}

void fk_opt_free(void *obj) {
    if (obj) av_opt_free(obj);
}

/* ==================== libavcodec ==================== */

int fk_avctx_get_int(void *ctx, int field) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_CTX_WIDTH: return c->width;
        case FK_CTX_HEIGHT: return c->height;
        case FK_CTX_FORMAT: return c->pix_fmt;
        case FK_CTX_SAMPLE_FORMAT: return c->sample_fmt;
        case FK_CTX_SAMPLE_RATE: return c->sample_rate;
        case FK_CTX_CHANNELS: return c->ch_layout.nb_channels;
        case FK_CTX_PROFILE: return c->profile;
        case FK_CTX_LEVEL: return c->level;
        case FK_CTX_FRAME_SIZE: return c->frame_size;
        case FK_CTX_THREAD_COUNT: return c->thread_count;
        case FK_CTX_FLAGS: return c->flags;
        case FK_CTX_FLAGS2: return c->flags2;
        case FK_CTX_GOP_SIZE: return c->gop_size;
        case FK_CTX_MAX_B_FRAMES: return c->max_b_frames;
        default: return AVERROR(EINVAL);
    }
}

int fk_avctx_set_int(void *ctx, int field, int value) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_CTX_WIDTH: c->width = value; return 0;
        case FK_CTX_HEIGHT: c->height = value; return 0;
        case FK_CTX_FORMAT: c->pix_fmt = (enum AVPixelFormat)value; return 0;
        case FK_CTX_SAMPLE_FORMAT: c->sample_fmt = (enum AVSampleFormat)value; return 0;
        case FK_CTX_SAMPLE_RATE: c->sample_rate = value; return 0;
        case FK_CTX_CHANNELS:
            av_channel_layout_default(&c->ch_layout, value);
            return 0;
        case FK_CTX_PROFILE: c->profile = value; return 0;
        case FK_CTX_LEVEL: c->level = value; return 0;
        case FK_CTX_FRAME_SIZE: c->frame_size = value; return 0;
        case FK_CTX_THREAD_COUNT: c->thread_count = value; return 0;
        case FK_CTX_FLAGS: c->flags = value; return 0;
        case FK_CTX_FLAGS2: c->flags2 = value; return 0;
        case FK_CTX_GOP_SIZE: c->gop_size = value; return 0;
        case FK_CTX_MAX_B_FRAMES: c->max_b_frames = value; return 0;
        default: return AVERROR(EINVAL);
    }
}

fk_i64 fk_avctx_get_int64(void *ctx, int field) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_CTX_BIT_RATE: return c->bit_rate;
        default: return AVERROR(EINVAL);
    }
}

int fk_avctx_set_int64(void *ctx, int field, fk_i64 value) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_CTX_BIT_RATE: c->bit_rate = value; return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_avctx_get_rational(void *ctx, int field, int *num, int *den) {
    AVCodecContext *c = ctx;
    if (!c || !num || !den) return AVERROR(EINVAL);
    AVRational value;
    switch (field) {
        case FK_CTX_TIME_BASE: value = c->time_base; break;
        case FK_CTX_FRAMERATE: value = c->framerate; break;
        case FK_CTX_SAMPLE_ASPECT_RATIO: value = c->sample_aspect_ratio; break;
        default: return AVERROR(EINVAL);
    }
    *num = value.num;
    *den = value.den;
    return 0;
}

int fk_avctx_set_rational(void *ctx, int field, int num, int den) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_CTX_TIME_BASE: c->time_base = (AVRational){num, den}; return 0;
        case FK_CTX_FRAMERATE: c->framerate = (AVRational){num, den}; return 0;
        case FK_CTX_SAMPLE_ASPECT_RATIO: c->sample_aspect_ratio = (AVRational){num, den}; return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_avctx_set_extradata(void *ctx, const uint8_t *data, int size) {
    AVCodecContext *c = ctx;
    if (!c || size < 0) return AVERROR(EINVAL);
    av_freep(&c->extradata);
    c->extradata_size = 0;
    if (!data || size == 0) return 0;
    c->extradata = av_mallocz((size_t)size + AV_INPUT_BUFFER_PADDING_SIZE);
    if (!c->extradata) return AVERROR(ENOMEM);
    memcpy(c->extradata, data, (size_t)size);
    c->extradata_size = size;
    return 0;
}

int fk_avctx_get_extradata_size(void *ctx) {
    return ctx ? ((AVCodecContext *)ctx)->extradata_size : 0;
}

int fk_avctx_copy_extradata(void *ctx, uint8_t *out, int out_size) {
    AVCodecContext *c = ctx;
    if (!c || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = c->extradata_size;
    if (size > out_size) size = out_size;
    if (size > 0 && c->extradata) memcpy(out, c->extradata, (size_t)size);
    return size;
}

void *fk_find_decoder_by_name(const char *name) {
    return name ? (void *)avcodec_find_decoder_by_name(name) : NULL;
}
void *fk_find_encoder_by_name(const char *name) {
    return name ? (void *)avcodec_find_encoder_by_name(name) : NULL;
}
void *fk_find_decoder(int id) { return (void *)avcodec_find_decoder((enum AVCodecID)id); }
void *fk_find_encoder(int id) { return (void *)avcodec_find_encoder((enum AVCodecID)id); }
const char *fk_codec_get_name(void *codec) {
    return codec ? ((AVCodec *)codec)->name : NULL;
}
int fk_codec_get_id(void *codec) { return codec ? ((AVCodec *)codec)->id : AV_CODEC_ID_NONE; }
int fk_codec_get_type(void *codec) { return codec ? ((AVCodec *)codec)->type : AVMEDIA_TYPE_UNKNOWN; }
int fk_codec_is_decoder(void *codec) { return codec ? av_codec_is_decoder(codec) : 0; }
int fk_codec_is_encoder(void *codec) { return codec ? av_codec_is_encoder(codec) : 0; }
int fk_codec_id_from_name(const char *name) {
    if (!name) return AV_CODEC_ID_NONE;
    const AVCodecDescriptor *desc = avcodec_descriptor_get_by_name(name);
    return desc ? desc->id : AV_CODEC_ID_NONE;
}

void *fk_avctx_alloc(void *codec) {
    return avcodec_alloc_context3(codec);
}

void fk_avctx_free(void *ctx) {
    AVCodecContext *c = ctx;
    if (!c) return;
    avcodec_free_context(&c);
}

int fk_avctx_open2(void *ctx, void *codec, void *dict) {
    if (!ctx) return AVERROR(EINVAL);
    return avcodec_open2(ctx, codec, fk_dict_options(dict));
}

int fk_avctx_send_packet(void *ctx, void *packet) {
    if (!ctx) return AVERROR(EINVAL);
    return avcodec_send_packet(ctx, packet);
}

int fk_avctx_receive_frame(void *ctx, void *frame) {
    if (!ctx || !frame) return AVERROR(EINVAL);
    return avcodec_receive_frame(ctx, frame);
}

int fk_avctx_send_frame(void *ctx, void *frame) {
    if (!ctx) return AVERROR(EINVAL);
    return avcodec_send_frame(ctx, frame);
}

int fk_avctx_receive_packet(void *ctx, void *packet) {
    if (!ctx || !packet) return AVERROR(EINVAL);
    return avcodec_receive_packet(ctx, packet);
}

void fk_avctx_flush(void *ctx) {
    if (ctx) avcodec_flush_buffers(ctx);
}

void *fk_packet_alloc(void) { return av_packet_alloc(); }

void fk_packet_free(void *packet) {
    AVPacket *p = packet;
    if (!p) return;
    av_packet_free(&p);
}

void fk_packet_unref(void *packet) {
    if (packet) av_packet_unref(packet);
}

int fk_packet_alloc_data(void *packet, int size) {
    if (!packet || size < 0) return AVERROR(EINVAL);
    return av_new_packet(packet, size);
}

int fk_packet_set_data(void *packet, const uint8_t *data, int size) {
    AVPacket *p = packet;
    if (!p || size < 0 || (size > 0 && !data)) return AVERROR(EINVAL);
    av_packet_unref(p);
    int ret = av_new_packet(p, size);
    if (ret < 0) return ret;
    if (size > 0) memcpy(p->data, data, (size_t)size);
    return 0;
}

int fk_packet_get_size(void *packet) { return packet ? ((AVPacket *)packet)->size : 0; }

int fk_packet_copy_data(void *packet, uint8_t *out, int out_size) {
    AVPacket *p = packet;
    if (!p || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = p->size;
    if (size > out_size) size = out_size;
    if (size > 0 && p->data) memcpy(out, p->data, (size_t)size);
    return size;
}

fk_i64 fk_packet_get_int64(void *packet, int field) {
    AVPacket *p = packet;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PKT_PTS: return p->pts;
        case FK_PKT_DTS: return p->dts;
        case FK_PKT_DURATION: return p->duration;
        case FK_PKT_STREAM_INDEX: return p->stream_index;
        case FK_PKT_FLAGS: return p->flags;
        default: return AVERROR(EINVAL);
    }
}

void fk_packet_set_int64(void *packet, int field, fk_i64 value) {
    AVPacket *p = packet;
    if (!p) return;
    switch (field) {
        case FK_PKT_PTS: p->pts = value; break;
        case FK_PKT_DTS: p->dts = value; break;
        case FK_PKT_DURATION: p->duration = value; break;
        case FK_PKT_STREAM_INDEX: p->stream_index = (int)value; break;
        case FK_PKT_FLAGS: p->flags = (int)value; break;
        default: break;
    }
}

void fk_packet_rescale_ts(void *packet, int src_num, int src_den, int dst_num, int dst_den) {
    if (!packet) return;
    av_packet_rescale_ts(packet, (AVRational){src_num, src_den}, (AVRational){dst_num, dst_den});
}

int fk_packet_ref(void *dst, void *src) {
    if (!dst || !src || dst == src) return AVERROR(EINVAL);
    av_packet_unref(dst);
    return av_packet_ref(dst, src);
}

int fk_packet_copy_props(void *dst, void *src) {
    if (!dst || !src) return AVERROR(EINVAL);
    if (dst == src) return 0;
    av_packet_free_side_data(dst);
    av_buffer_unref(&((AVPacket *)dst)->opaque_ref);
    return av_packet_copy_props(dst, src);
}

void fk_packet_move_ref(void *dst, void *src) {
    if (!dst || !src || dst == src) return;
    av_packet_unref(dst);
    av_packet_move_ref(dst, src);
}

void *fk_packet_clone(void *src) {
    if (!src) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVPacket *cloned = av_packet_clone(src);
    if (!cloned) fk_set_last_error(AVERROR(ENOMEM));
    return cloned;
}

int fk_packet_make_refcounted(void *packet) {
    if (!packet) return AVERROR(EINVAL);
    return av_packet_make_refcounted(packet);
}

int fk_packet_make_writable(void *packet) {
    if (!packet) return AVERROR(EINVAL);
    return av_packet_make_writable(packet);
}

int fk_packet_set_side_data(void *packet, int type, const uint8_t *data, int size) {
    AVPacket *p = packet;
    if (!p || size < 0 || (size > 0 && !data)) return AVERROR(EINVAL);
    uint8_t *dst = av_packet_new_side_data(p, (enum AVPacketSideDataType)type, (size_t)size);
    if (!dst) return AVERROR(ENOMEM);
    if (size > 0) memcpy(dst, data, (size_t)size);
    return 0;
}

int fk_packet_get_side_data_size(void *packet, int type) {
    if (!packet) return AVERROR(EINVAL);
    size_t size = 0;
    const uint8_t *data = av_packet_get_side_data(
        packet, (enum AVPacketSideDataType)type, &size);
    if (!data) return AVERROR(ENOENT);
    return (int)size;
}

int fk_packet_copy_side_data(void *packet, int type, uint8_t *out, int out_size) {
    if (!packet || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    size_t size = 0;
    const uint8_t *data = av_packet_get_side_data(packet, (enum AVPacketSideDataType)type, &size);
    if (!data) return 0;
    if (size > (size_t)out_size) size = (size_t)out_size;
    if (size > 0) memcpy(out, data, size);
    return (int)size;
}

int fk_packet_remove_side_data(void *packet, int type) {
    AVPacket *p = packet;
    if (!p) return AVERROR(EINVAL);
    size_t size = 0;
    if (!av_packet_get_side_data(p, (enum AVPacketSideDataType)type, &size)) {
        return AVERROR(ENOENT);
    }
    av_packet_side_data_remove(p->side_data, &p->side_data_elems,
                               (enum AVPacketSideDataType)type);
    return 0;
}

const char *fk_packet_side_data_name(int type) {
    return av_packet_side_data_name((enum AVPacketSideDataType)type);
}

fk_i64 fk_packet_get_pos(void *packet) {
    return packet ? ((AVPacket *)packet)->pos : 0;
}

void fk_packet_set_pos(void *packet, fk_i64 pos) {
    if (packet) ((AVPacket *)packet)->pos = pos;
}

void *fk_codecpar_alloc(void) { return avcodec_parameters_alloc(); }

void fk_codecpar_free(void *par) {
    AVCodecParameters *p = par;
    if (!p) return;
    avcodec_parameters_free(&p);
}

int fk_codecpar_from_context(void *par, void *ctx) {
    if (!par || !ctx) return AVERROR(EINVAL);
    return avcodec_parameters_from_context(par, ctx);
}

int fk_codecpar_to_context(void *ctx, void *par) {
    if (!ctx || !par) return AVERROR(EINVAL);
    return avcodec_parameters_to_context(ctx, par);
}

int fk_codecpar_copy(void *dst, void *src) {
    if (!dst || !src) return AVERROR(EINVAL);
    return avcodec_parameters_copy(dst, src);
}

int fk_codecpar_get_int(void *par, int field) {
    AVCodecParameters *p = par;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_WIDTH: return p->width;
        case FK_PAR_HEIGHT: return p->height;
        case FK_PAR_FORMAT: return p->format;
        case FK_PAR_SAMPLE_RATE: return p->sample_rate;
        case FK_PAR_CHANNELS: return p->ch_layout.nb_channels;
        case FK_PAR_PROFILE: return p->profile;
        case FK_PAR_LEVEL: return p->level;
        case FK_PAR_FRAME_SIZE: return p->frame_size;
        case FK_PAR_CODEC_ID: return p->codec_id;
        case FK_PAR_CODEC_TYPE: return p->codec_type;
        case FK_PAR_CODEC_TAG: return (int)p->codec_tag;
        default: return AVERROR(EINVAL);
    }
}

int fk_codecpar_set_int(void *par, int field, int value) {
    AVCodecParameters *p = par;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_WIDTH: p->width = value; return 0;
        case FK_PAR_HEIGHT: p->height = value; return 0;
        case FK_PAR_FORMAT: p->format = value; return 0;
        case FK_PAR_SAMPLE_RATE: p->sample_rate = value; return 0;
        case FK_PAR_CHANNELS:
            av_channel_layout_default(&p->ch_layout, value);
            return 0;
        case FK_PAR_PROFILE: p->profile = value; return 0;
        case FK_PAR_LEVEL: p->level = value; return 0;
        case FK_PAR_FRAME_SIZE: p->frame_size = value; return 0;
        case FK_PAR_CODEC_ID: p->codec_id = (enum AVCodecID)value; return 0;
        case FK_PAR_CODEC_TYPE: p->codec_type = (enum AVMediaType)value; return 0;
        case FK_PAR_CODEC_TAG: p->codec_tag = (uint32_t)value; return 0;
        default: return AVERROR(EINVAL);
    }
}

fk_i64 fk_codecpar_get_int64(void *par, int field) {
    AVCodecParameters *p = par;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_BIT_RATE: return p->bit_rate;
        default: return AVERROR(EINVAL);
    }
}

int fk_codecpar_set_int64(void *par, int field, fk_i64 value) {
    AVCodecParameters *p = par;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_BIT_RATE: p->bit_rate = value; return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_codecpar_get_rational(void *par, int field, int *num, int *den) {
    AVCodecParameters *p = par;
    if (!p || !num || !den) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_SAMPLE_ASPECT_RATIO:
            *num = p->sample_aspect_ratio.num;
            *den = p->sample_aspect_ratio.den;
            return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_codecpar_set_rational(void *par, int field, int num, int den) {
    AVCodecParameters *p = par;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PAR_SAMPLE_ASPECT_RATIO:
            p->sample_aspect_ratio = (AVRational){num, den};
            return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_codecpar_set_extradata(void *par, const uint8_t *data, int size) {
    AVCodecParameters *p = par;
    if (!p || size < 0) return AVERROR(EINVAL);
    av_freep(&p->extradata);
    p->extradata_size = 0;
    if (!data || size == 0) return 0;
    p->extradata = av_mallocz((size_t)size + AV_INPUT_BUFFER_PADDING_SIZE);
    if (!p->extradata) return AVERROR(ENOMEM);
    memcpy(p->extradata, data, (size_t)size);
    p->extradata_size = size;
    return 0;
}

int fk_codecpar_get_extradata_size(void *par) {
    return par ? ((AVCodecParameters *)par)->extradata_size : 0;
}

int fk_codecpar_copy_extradata(void *par, uint8_t *out, int out_size) {
    AVCodecParameters *p = par;
    if (!p || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = p->extradata_size;
    if (size > out_size) size = out_size;
    if (size > 0 && p->extradata) memcpy(out, p->extradata, (size_t)size);
    return size;
}

void *fk_bsf_find_by_name(const char *name) {
    return name ? (void *)av_bsf_get_by_name(name) : NULL;
}

const char *fk_bsf_get_name(void *filter) {
    return filter ? ((AVBitStreamFilter *)filter)->name : NULL;
}

void *fk_bsf_alloc(void *filter) {
    if (!filter) return NULL;
    AVBSFContext *ctx = NULL;
    int ret = av_bsf_alloc(filter, &ctx);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return ctx;
}

void fk_bsf_free(void *ctx) {
    AVBSFContext *c = ctx;
    if (c) av_bsf_free(&c);
}

int fk_bsf_init(void *ctx) {
    return ctx ? av_bsf_init(ctx) : AVERROR(EINVAL);
}

int fk_bsf_send_packet(void *ctx, void *packet) {
    return ctx ? av_bsf_send_packet(ctx, packet) : AVERROR(EINVAL);
}

int fk_bsf_receive_packet(void *ctx, void *packet) {
    return (ctx && packet) ? av_bsf_receive_packet(ctx, packet) : AVERROR(EINVAL);
}

void fk_bsf_flush(void *ctx) {
    if (ctx) av_bsf_flush(ctx);
}

int fk_bsf_set_codec_parameters(void *ctx, void *par) {
    AVBSFContext *c = ctx;
    if (!c || !par || !c->par_in) return AVERROR(EINVAL);
    return avcodec_parameters_copy(c->par_in, par);
}

void *fk_bsf_get_codec_parameters(void *ctx, int output) {
    AVBSFContext *c = ctx;
    if (!c) return NULL;
    return output ? c->par_out : c->par_in;
}

void *fk_parser_init(int codec_id) {
    void *parser = av_parser_init(codec_id);
    if (!parser) fk_set_last_error(AVERROR(EINVAL));
    return parser;
}

void fk_parser_close(void *parser) {
    if (parser) av_parser_close(parser);
}

int fk_parser_parse(void *parser, void *avctx, const uint8_t *data, int data_size,
                    uint8_t *out, int out_size, int *consumed) {
    if (consumed) *consumed = 0;
    if (!parser || !avctx || data_size < 0 || out_size < 0 || (data_size > 0 && !data)) {
        return AVERROR(EINVAL);
    }
    uint8_t *input = NULL;
    if (data_size > 0) {
        input = av_mallocz((size_t)data_size + AV_INPUT_BUFFER_PADDING_SIZE);
        if (!input) return AVERROR(ENOMEM);
        memcpy(input, data, (size_t)data_size);
    }
    uint8_t *outbuf = NULL;
    int outbuf_size = 0;
    int ret = av_parser_parse2(parser, avctx, &outbuf, &outbuf_size,
                               input, data_size, AV_NOPTS_VALUE, AV_NOPTS_VALUE, 0);
    if (ret >= 0 && consumed) *consumed = ret;
    if (ret < 0) {
        av_free(input);
        return ret;
    }
    if (outbuf_size < 0 || outbuf_size > out_size) {
        av_free(input);
        return AVERROR(ENOSPC);
    }
    if (outbuf_size > 0) {
        if (!out || !outbuf) {
            av_free(input);
            return AVERROR(EINVAL);
        }
        /* Some parsers return a pointer directly into the input buffer. */
        memcpy(out, outbuf, (size_t)outbuf_size);
    }
    av_free(input);
    return outbuf_size;
}

/* ==================== libavformat ==================== */

#define FK_AVIO_OPS_MAGIC UINT64_C(0x464B41564F505331)

typedef struct fk_avio_ops {
    uint64_t magic;
    void *opaque;
    fk_avio_read_cb read_cb;
    fk_avio_write_cb write_cb;
    fk_avio_seek_cb seek_cb;
    int active_callbacks;
} fk_avio_ops;

static int fk_avio_read_trampoline(void *opaque, uint8_t *buf, int buf_size) {
    fk_avio_ops *ops = opaque;
    if (!ops || !ops->read_cb) return AVERROR(EINVAL);
    __atomic_add_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    int ret = ops->read_cb(ops->opaque, buf, buf_size);
    __atomic_sub_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    return ret;
}

static int fk_avio_write_trampoline(void *opaque, const uint8_t *buf, int buf_size) {
    fk_avio_ops *ops = opaque;
    if (!ops || !ops->write_cb) return AVERROR(EINVAL);
    __atomic_add_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    int ret = ops->write_cb(ops->opaque, buf, buf_size);
    __atomic_sub_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    if (ret >= 0 && ret != buf_size) return AVERROR(EIO);
    return ret;
}

static int64_t fk_avio_seek_trampoline(void *opaque, int64_t offset, int whence) {
    fk_avio_ops *ops = opaque;
    if (!ops || !ops->seek_cb) return AVERROR(ENOSYS);
    __atomic_add_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    int64_t ret = (int64_t)ops->seek_cb(ops->opaque, (fk_i64)offset, whence);
    __atomic_sub_fetch(&ops->active_callbacks, 1, __ATOMIC_SEQ_CST);
    return ret;
}

static fk_avio_ops *fk_avio_custom_ops(void *avio) {
    AVIOContext *ctx = avio;
    if (!ctx || !ctx->opaque) return NULL;
    if (ctx->read_packet != fk_avio_read_trampoline &&
        ctx->write_packet != fk_avio_write_trampoline &&
        ctx->seek != fk_avio_seek_trampoline) {
        return NULL;
    }
    fk_avio_ops *ops = ctx->opaque;
    return ops->magic == FK_AVIO_OPS_MAGIC ? ops : NULL;
}

void *fk_avio_alloc(int buffer_size, int write_flag, void *opaque,
                    fk_avio_read_cb read_cb, fk_avio_write_cb write_cb,
                    fk_avio_seek_cb seek_cb) {
    if (buffer_size <= 0) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    fk_avio_ops *ops = av_mallocz(sizeof(*ops));
    if (!ops) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    ops->magic = FK_AVIO_OPS_MAGIC;
    ops->opaque = opaque;
    ops->read_cb = read_cb;
    ops->write_cb = write_cb;
    ops->seek_cb = seek_cb;

    unsigned char *buffer = av_malloc((size_t)buffer_size);
    if (!buffer) {
        av_free(ops);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    AVIOContext *ctx = avio_alloc_context(
        buffer,
        buffer_size,
        write_flag ? 1 : 0,
        ops,
        read_cb ? fk_avio_read_trampoline : NULL,
        write_cb ? fk_avio_write_trampoline : NULL,
        seek_cb ? fk_avio_seek_trampoline : NULL);
    if (!ctx) {
        av_free(buffer);
        av_free(ops);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    return ctx;
}

int fk_avio_free(void *avio) {
    AVIOContext *ctx = avio;
    if (!ctx) return 0;
    fk_avio_ops *ops = fk_avio_custom_ops(ctx);
    if (!ops) {
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    if (__atomic_load_n(&ops->active_callbacks, __ATOMIC_SEQ_CST) > 0) {
        fk_set_last_error(AVERROR(EAGAIN));
        return AVERROR(EAGAIN);
    }
    avio_flush(ctx);
    if (__atomic_load_n(&ops->active_callbacks, __ATOMIC_SEQ_CST) > 0) {
        fk_set_last_error(AVERROR(EAGAIN));
        return AVERROR(EAGAIN);
    }
    unsigned char *buffer = ctx->buffer;
    avio_context_free(&ctx);
    av_free(buffer);
    av_free(ops);
    return 0;
}

void fk_avio_flush(void *avio) {
    if (avio) avio_flush(avio);
}

void *fk_avio_get_opaque(void *avio) {
    fk_avio_ops *ops = fk_avio_custom_ops(avio);
    return ops ? ops->opaque : NULL;
}

void *fk_avio_open(const char *url, int flags, void *dict) {
    if (!url) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVIOContext *ctx = NULL;
    int ret = avio_open2(&ctx, url, flags, NULL, fk_dict_options(dict));
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return ctx;
}

void fk_avio_close(void *avio) {
    AVIOContext *ctx = avio;
    if (ctx) avio_closep(&ctx);
}

int fk_avio_read(void *avio, uint8_t *out, int size) {
    AVIOContext *ctx = avio;
    if (!ctx || ctx->write_flag || size < 0 || (size > 0 && !out)) {
        return AVERROR(EINVAL);
    }
    if (size == 0) return 0;
    return avio_read(ctx, out, size);
}

int fk_avio_write(void *avio, const uint8_t *data, int size) {
    AVIOContext *ctx = avio;
    if (!ctx || !ctx->write_flag || size < 0 || (size > 0 && !data)) {
        return AVERROR(EINVAL);
    }
    if (size > 0) avio_write(ctx, data, size);
    return ctx->error;
}

fk_i64 fk_avio_seek(void *avio, fk_i64 offset, int whence) {
    if (!avio) return AVERROR(EINVAL);
    return (fk_i64)avio_seek(avio, (int64_t)offset, whence);
}

fk_i64 fk_avio_tell(void *avio) {
    if (!avio) return AVERROR(EINVAL);
    return (fk_i64)avio_tell(avio);
}

fk_i64 fk_avio_size(void *avio) {
    if (!avio) return AVERROR(EINVAL);
    return (fk_i64)avio_size(avio);
}

int fk_avio_feof(void *avio) {
    return avio ? avio_feof(avio) : 0;
}

int fk_avio_error(void *avio) {
    return avio ? ((AVIOContext *)avio)->error : AVERROR(EINVAL);
}

typedef struct fk_dyn_buf {
    uint8_t *data;
    int size;
} fk_dyn_buf;

void *fk_avio_open_dyn_buf(void) {
    AVIOContext *ctx = NULL;
    int ret = avio_open_dyn_buf(&ctx);
    if (ret < 0 || !ctx) {
        fk_set_last_error(ret < 0 ? ret : AVERROR(ENOMEM));
        return NULL;
    }
    return ctx;
}

void *fk_avio_close_dyn_buf(void *avio) {
    if (!avio) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    uint8_t *data = NULL;
    int size = avio_close_dyn_buf(avio, &data);
    if (size < 0) {
        av_free(data);
        fk_set_last_error(size);
        return NULL;
    }
    fk_dyn_buf *result = av_mallocz(sizeof(*result));
    if (!result) {
        av_free(data);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    result->data = data;
    result->size = size;
    return result;
}

int fk_avio_dyn_buf_size(void *result) {
    return result ? ((fk_dyn_buf *)result)->size : 0;
}

int fk_avio_dyn_buf_copy(void *result, uint8_t *out, int out_size) {
    fk_dyn_buf *buf = result;
    if (!buf || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = buf->size < out_size ? buf->size : out_size;
    if (size > 0 && buf->data) memcpy(out, buf->data, (size_t)size);
    return size;
}

void fk_avio_dyn_buf_free(void *result) {
    fk_dyn_buf *buf = result;
    if (!buf) return;
    av_free(buf->data);
    av_free(buf);
}

int fk_format_network_init(void) {
    return avformat_network_init();
}

void fk_format_network_deinit(void) {
    avformat_network_deinit();
}

int fk_format_seek_file(void *ctx, int stream_index, fk_i64 min_ts, fk_i64 ts,
                        fk_i64 max_ts, int flags) {
    if (!ctx) return AVERROR(EINVAL);
    return avformat_seek_file(ctx, stream_index, (int64_t)min_ts, (int64_t)ts,
                              (int64_t)max_ts, flags);
}

int fk_output_write_frame(void *ctx, void *packet) {
    return ctx ? av_write_frame(ctx, packet) : AVERROR(EINVAL);
}

int fk_format_find_best_stream(void *ctx, int type, int wanted_stream, int related_stream) {
    if (!ctx) return AVERROR(EINVAL);
    return av_find_best_stream(ctx, (enum AVMediaType)type, wanted_stream,
                               related_stream, NULL, 0);
}

int fk_format_flush(void *ctx) {
    if (!ctx) return AVERROR(EINVAL);
    avformat_flush(ctx);
    return 0;
}

static const AVDictionaryEntry *fk_dict_entry_at(AVDictionary *dict, int index) {
    if (!dict || index < 0) return NULL;
    const AVDictionaryEntry *entry = NULL;
    for (int i = 0; i <= index; i++) {
        entry = av_dict_iterate(dict, entry);
        if (!entry) return NULL;
    }
    return entry;
}

int fk_format_metadata_count(void *ctx) {
    return ctx ? av_dict_count(((AVFormatContext *)ctx)->metadata) : 0;
}

const char *fk_format_metadata_key_at(void *ctx, int index) {
    if (!ctx) return NULL;
    const AVDictionaryEntry *entry = fk_dict_entry_at(((AVFormatContext *)ctx)->metadata, index);
    return entry ? entry->key : NULL;
}

const char *fk_format_metadata_value_at(void *ctx, int index) {
    if (!ctx) return NULL;
    const AVDictionaryEntry *entry = fk_dict_entry_at(((AVFormatContext *)ctx)->metadata, index);
    return entry ? entry->value : NULL;
}

const char *fk_format_metadata_get(void *ctx, const char *key) {
    if (!ctx || !key) return NULL;
    AVDictionaryEntry *entry = av_dict_get(((AVFormatContext *)ctx)->metadata, key, NULL, 0);
    return entry ? entry->value : NULL;
}

int fk_format_metadata_set(void *ctx, const char *key, const char *value) {
    if (!ctx || !key) return AVERROR(EINVAL);
    return av_dict_set(&((AVFormatContext *)ctx)->metadata, key, value, 0);
}

int fk_stream_metadata_count(void *stream) {
    return stream ? av_dict_count(((AVStream *)stream)->metadata) : 0;
}

const char *fk_stream_metadata_key_at(void *stream, int index) {
    if (!stream) return NULL;
    const AVDictionaryEntry *entry = fk_dict_entry_at(((AVStream *)stream)->metadata, index);
    return entry ? entry->key : NULL;
}

const char *fk_stream_metadata_value_at(void *stream, int index) {
    if (!stream) return NULL;
    const AVDictionaryEntry *entry = fk_dict_entry_at(((AVStream *)stream)->metadata, index);
    return entry ? entry->value : NULL;
}

const char *fk_stream_metadata_get(void *stream, const char *key) {
    if (!stream || !key) return NULL;
    AVDictionaryEntry *entry = av_dict_get(((AVStream *)stream)->metadata, key, NULL, 0);
    return entry ? entry->value : NULL;
}

int fk_stream_metadata_set(void *stream, const char *key, const char *value) {
    if (!stream || !key) return AVERROR(EINVAL);
    return av_dict_set(&((AVStream *)stream)->metadata, key, value, 0);
}

void *fk_format_find_input_format(const char *name) {
    return name ? (void *)av_find_input_format(name) : NULL;
}

void *fk_format_find_output_format(const char *name) {
    return name ? (void *)av_guess_format(name, NULL, NULL) : NULL;
}

const char *fk_input_format_get_name(void *format) {
    return format ? ((AVInputFormat *)format)->name : NULL;
}

const char *fk_output_format_get_name(void *format) {
    return format ? ((AVOutputFormat *)format)->name : NULL;
}

void *fk_input_open(const char *url, void *dict) {
    return fk_input_open_format(url, NULL, dict);
}

void *fk_input_open_format(const char *url, const char *format_name, void *dict) {
    if (!url) return NULL;
    const AVInputFormat *format = format_name ? av_find_input_format(format_name) : NULL;
    if (format_name && !format) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVFormatContext *ctx = NULL;
    AVDictionary **options = fk_dict_options(dict);
    int ret = avformat_open_input(&ctx, url, format, options);
    if (ret < 0) {
        fk_set_last_error(ret);
        avformat_close_input(&ctx);
        return NULL;
    }
    return ctx;
}

void *fk_input_open_avio(void *avio, const char *format_name, void *dict) {
    if (!avio || ((AVIOContext *)avio)->write_flag) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    const AVInputFormat *format = format_name ? av_find_input_format(format_name) : NULL;
    if (format_name && !format) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVFormatContext *ctx = avformat_alloc_context();
    if (!ctx) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    ctx->pb = avio;
    ctx->flags |= AVFMT_FLAG_CUSTOM_IO;
    AVDictionary **options = fk_dict_options(dict);
    int ret = avformat_open_input(&ctx, NULL, format, options);
    if (ret < 0) {
        fk_set_last_error(ret);
        avformat_close_input(&ctx);
        return NULL;
    }
    return ctx;
}

int fk_input_find_stream_info(void *ctx, void *dict) {
    if (!ctx) return AVERROR(EINVAL);
    return avformat_find_stream_info(ctx, fk_dict_options(dict));
}

void fk_input_close(void *ctx) {
    AVFormatContext *c = ctx;
    if (!c) return;
    avformat_close_input(&c);
}

int fk_input_read_frame(void *ctx, void *packet) {
    if (!ctx || !packet) return AVERROR(EINVAL);
    return av_read_frame(ctx, packet);
}

int fk_input_seek(void *ctx, int stream_index, fk_i64 timestamp, int flags) {
    if (!ctx) return AVERROR(EINVAL);
    return av_seek_frame(ctx, stream_index, timestamp, flags);
}

int fk_format_get_nb_streams(void *ctx) {
    return ctx ? (int)((AVFormatContext *)ctx)->nb_streams : 0;
}

void *fk_format_get_stream(void *ctx, int index) {
    AVFormatContext *c = ctx;
    if (!c || index < 0 || (unsigned)index >= c->nb_streams) return NULL;
    return c->streams[index];
}

fk_i64 fk_format_get_start_time(void *ctx) {
    return ctx ? ((AVFormatContext *)ctx)->start_time : 0;
}

fk_i64 fk_format_get_duration(void *ctx) {
    return ctx ? ((AVFormatContext *)ctx)->duration : 0;
}

const char *fk_format_get_format_name(void *ctx) {
    AVFormatContext *c = ctx;
    if (!c) return NULL;
    if (c->iformat) return c->iformat->name;
    if (c->oformat) return c->oformat->name;
    return NULL;
}

void *fk_output_open(const char *format_name, const char *filename) {
    AVFormatContext *ctx = NULL;
    int ret = avformat_alloc_output_context2(&ctx, NULL, format_name, filename);
    if (ret < 0 || !ctx) {
        fk_set_last_error(ret < 0 ? ret : AVERROR(EINVAL));
        return NULL;
    }
    if (!(ctx->oformat->flags & AVFMT_NOFILE)) {
        ret = avio_open(&ctx->pb, filename, AVIO_FLAG_WRITE);
        if (ret < 0) {
            fk_set_last_error(ret);
            avformat_free_context(ctx);
            return NULL;
        }
    }
    return ctx;
}

void *fk_output_open_avio(const char *format_name, void *avio) {
    if (!format_name || !avio || !((AVIOContext *)avio)->write_flag) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVFormatContext *ctx = NULL;
    int ret = avformat_alloc_output_context2(&ctx, NULL, format_name, NULL);
    if (ret < 0 || !ctx) {
        fk_set_last_error(ret < 0 ? ret : AVERROR(EINVAL));
        return NULL;
    }
    ctx->pb = avio;
    ctx->flags |= AVFMT_FLAG_CUSTOM_IO;
    return ctx;
}

int fk_output_write_header(void *ctx, void *dict) {
    if (!ctx) return AVERROR(EINVAL);
    return avformat_write_header(ctx, fk_dict_options(dict));
}

int fk_output_write_packet(void *ctx, void *packet) {
    if (!ctx) return AVERROR(EINVAL);
    return av_interleaved_write_frame(ctx, packet);
}

int fk_output_write_trailer(void *ctx) {
    return ctx ? av_write_trailer(ctx) : AVERROR(EINVAL);
}

void fk_output_close(void *ctx) {
    AVFormatContext *c = ctx;
    if (!c) return;
    if (c->pb && !(c->flags & AVFMT_FLAG_CUSTOM_IO)) avio_closep(&c->pb);
    avformat_free_context(c);
}

void *fk_format_new_stream(void *ctx, void *codec) {
    if (!ctx) return NULL;
    return avformat_new_stream(ctx, codec);
}

int fk_stream_get_index(void *stream) {
    return stream ? ((AVStream *)stream)->index : -1;
}

int fk_stream_get_time_base(void *stream, int *num, int *den) {
    AVStream *s = stream;
    if (!s || !num || !den) return AVERROR(EINVAL);
    *num = s->time_base.num;
    *den = s->time_base.den;
    return 0;
}

int fk_stream_set_time_base(void *stream, int num, int den) {
    if (!stream) return AVERROR(EINVAL);
    ((AVStream *)stream)->time_base = (AVRational){num, den};
    return 0;
}

fk_i64 fk_stream_get_duration(void *stream) {
    return stream ? ((AVStream *)stream)->duration : 0;
}

int fk_stream_get_avg_frame_rate(void *stream, int *num, int *den) {
    AVStream *s = stream;
    if (!s || !num || !den) return AVERROR(EINVAL);
    *num = s->avg_frame_rate.num;
    *den = s->avg_frame_rate.den;
    return 0;
}

void *fk_stream_get_codecpar(void *stream) {
    return stream ? ((AVStream *)stream)->codecpar : NULL;
}

int fk_stream_set_codecpar(void *stream, void *par) {
    if (!stream || !par) return AVERROR(EINVAL);
    return avcodec_parameters_copy(((AVStream *)stream)->codecpar, par);
}

/* ==================== libavfilter ==================== */

void *fk_filter_find_by_name(const char *name) {
    return name ? (void *)avfilter_get_by_name(name) : NULL;
}

const char *fk_filter_get_name(void *filter) {
    return filter ? ((AVFilter *)filter)->name : NULL;
}

const char *fk_filter_get_description(void *filter) {
    return filter ? ((AVFilter *)filter)->description : NULL;
}

int fk_filter_count(void) {
    void *opaque = NULL;
    int count = 0;
    while (av_filter_iterate(&opaque)) count++;
    return count;
}

static const AVFilter *fk_filter_at(int index) {
    if (index < 0) return NULL;
    void *opaque = NULL;
    for (int i = 0; i <= index; i++) {
        const AVFilter *filter = av_filter_iterate(&opaque);
        if (!filter) return NULL;
        if (i == index) return filter;
    }
    return NULL;
}

const char *fk_filter_name_at(int index) {
    const AVFilter *filter = fk_filter_at(index);
    return filter ? filter->name : NULL;
}

const char *fk_filter_description_at(int index) {
    const AVFilter *filter = fk_filter_at(index);
    return filter ? filter->description : NULL;
}

void *fk_graph_alloc(void) {
    AVFilterGraph *graph = avfilter_graph_alloc();
    if (!graph) fk_set_last_error(AVERROR(ENOMEM));
    return graph;
}

void fk_graph_free(void *graph) {
    AVFilterGraph *g = graph;
    if (!g) return;
    avfilter_graph_free(&g);
}

void *fk_graph_create_filter(void *graph, const char *name, const char *instance_name,
                             const char *args) {
    if (!graph || !name) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    const AVFilter *filter = avfilter_get_by_name(name);
    if (!filter) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVFilterContext *ctx = NULL;
    int ret = avfilter_graph_create_filter(&ctx, filter, instance_name, args, NULL, graph);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return ctx;
}

int fk_graph_link(void *src, int src_pad, void *dst, int dst_pad) {
    if (!src || !dst) return AVERROR(EINVAL);
    return avfilter_link(src, (unsigned)src_pad, dst, (unsigned)dst_pad);
}

int fk_graph_config(void *graph) {
    return graph ? avfilter_graph_config(graph, NULL) : AVERROR(EINVAL);
}

int fk_graph_parse(void *graph, const char *filters) {
    if (!graph || !filters) return AVERROR(EINVAL);
    return avfilter_graph_parse_ptr(graph, filters, NULL, NULL, NULL);
}

void *fk_graph_get_filter(void *graph, const char *name) {
    if (!graph || !name) return NULL;
    return avfilter_graph_get_filter(graph, name);
}

const char *fk_graph_dump(void *graph) {
    if (!graph) return NULL;
    char *dump = avfilter_graph_dump(graph, NULL);
    if (!dump) return NULL;
    return fk_keep_string(dump);
}

void *fk_graph_segment_parse(void *graph, const char *filters) {
    if (!graph || !filters) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVFilterGraphSegment *segment = NULL;
    int ret = avfilter_graph_segment_parse(graph, filters, 0, &segment);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return segment;
}

int fk_graph_segment_create_filters(void *segment) {
    return segment ? avfilter_graph_segment_create_filters(segment, 0) : AVERROR(EINVAL);
}

int fk_graph_segment_apply_opts(void *segment) {
    return segment ? avfilter_graph_segment_apply_opts(segment, 0) : AVERROR(EINVAL);
}

int fk_graph_segment_init(void *segment) {
    return segment ? avfilter_graph_segment_init(segment, 0) : AVERROR(EINVAL);
}

int fk_graph_segment_link(void *segment) {
    if (!segment) return AVERROR(EINVAL);
    AVFilterInOut *inputs = NULL;
    AVFilterInOut *outputs = NULL;
    int ret = avfilter_graph_segment_link(segment, 0, &inputs, &outputs);
    avfilter_inout_free(&inputs);
    avfilter_inout_free(&outputs);
    return ret;
}

int fk_graph_segment_apply(void *segment) {
    if (!segment) return AVERROR(EINVAL);
    AVFilterInOut *inputs = NULL;
    AVFilterInOut *outputs = NULL;
    int ret = avfilter_graph_segment_apply(segment, 0, &inputs, &outputs);
    avfilter_inout_free(&inputs);
    avfilter_inout_free(&outputs);
    return ret;
}

void fk_graph_segment_free(void *segment) {
    AVFilterGraphSegment *s = segment;
    if (s) avfilter_graph_segment_free(&s);
}

int fk_buffersrc_add_frame(void *src, void *frame) {
    if (!src) return AVERROR(EINVAL);
    return av_buffersrc_add_frame_flags(src, frame, AV_BUFFERSRC_FLAG_KEEP_REF);
}

int fk_buffersrc_add_frame_flags(void *src, void *frame, int flags) {
    return src ? av_buffersrc_add_frame_flags(src, frame, flags) : AVERROR(EINVAL);
}

int fk_buffersink_get_frame(void *sink, void *frame) {
    if (!sink || !frame) return AVERROR(EINVAL);
    return av_buffersink_get_frame(sink, frame);
}

int fk_buffersink_get_frame_flags(void *sink, void *frame, int flags) {
    if (!sink || !frame) return AVERROR(EINVAL);
    return av_buffersink_get_frame_flags(sink, frame, flags);
}

int fk_buffersink_get_samples(void *sink, void *frame, int nb_samples) {
    if (!sink || !frame) return AVERROR(EINVAL);
    return av_buffersink_get_samples(sink, frame, nb_samples);
}

int fk_buffersink_get_media_type(void *sink) {
    return sink ? (int)av_buffersink_get_type(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_format(void *sink) {
    return sink ? av_buffersink_get_format(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_time_base(void *sink, int *num, int *den) {
    if (!sink || !num || !den) return AVERROR(EINVAL);
    AVRational value = av_buffersink_get_time_base(sink);
    *num = value.num;
    *den = value.den;
    return 0;
}

int fk_buffersink_get_frame_rate(void *sink, int *num, int *den) {
    if (!sink || !num || !den) return AVERROR(EINVAL);
    AVRational value = av_buffersink_get_frame_rate(sink);
    *num = value.num;
    *den = value.den;
    return 0;
}

int fk_buffersink_get_width(void *sink) {
    return sink ? av_buffersink_get_w(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_height(void *sink) {
    return sink ? av_buffersink_get_h(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_sample_rate(void *sink) {
    return sink ? av_buffersink_get_sample_rate(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_channels(void *sink) {
    return sink ? av_buffersink_get_channels(sink) : AVERROR(EINVAL);
}

int fk_buffersink_get_sample_aspect_ratio(void *sink, int *num, int *den) {
    if (!sink || !num || !den) return AVERROR(EINVAL);
    AVRational value = av_buffersink_get_sample_aspect_ratio(sink);
    *num = value.num;
    *den = value.den;
    return 0;
}

void *fk_buffersink_get_ch_layout(void *sink) {
    if (!sink) return NULL;
    AVChannelLayout *layout = av_mallocz(sizeof(*layout));
    if (!layout) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    int ret = av_buffersink_get_ch_layout(sink, layout);
    if (ret < 0) {
        av_channel_layout_uninit(layout);
        av_free(layout);
        fk_set_last_error(ret);
        return NULL;
    }
    return layout;
}

/* ==================== libswscale ==================== */

void *fk_sws_get_context(int src_width, int src_height, int src_format,
                         int dst_width, int dst_height, int dst_format, int flags) {
    SwsContext *ctx = sws_getContext(src_width, src_height, (enum AVPixelFormat)src_format,
                                     dst_width, dst_height, (enum AVPixelFormat)dst_format,
                                     flags, NULL, NULL, NULL);
    if (!ctx) fk_set_last_error(AVERROR(EINVAL));
    return ctx;
}

void fk_sws_free_context(void *ctx) {
    if (ctx) sws_freeContext(ctx);
}

int fk_sws_scale_frame(void *ctx, void *dst, void *src) {
    if (!ctx || !dst || !src) return AVERROR(EINVAL);
    return sws_scale_frame(ctx, dst, src);
}

int fk_sws_scale(void *ctx, void *dst, void *src) {
    SwsContext *c = ctx;
    AVFrame *d = dst;
    AVFrame *s = src;
    if (!c || !d || !s) return AVERROR(EINVAL);
    return sws_scale(c, (const uint8_t *const *)s->data, s->linesize, 0, s->height,
                     d->data, d->linesize);
}

int fk_sws_frame_start(void *ctx, void *dst, void *src) {
    if (!ctx || !dst || !src) return AVERROR(EINVAL);
    return sws_frame_start(ctx, dst, src);
}

int fk_sws_frame_setup(void *ctx, void *dst, void *src) {
    if (!ctx || !dst || !src) return AVERROR(EINVAL);
    return sws_frame_setup(ctx, dst, src);
}

void fk_sws_frame_end(void *ctx) {
    if (ctx) sws_frame_end(ctx);
}

int fk_sws_send_slice(void *ctx, int start, int height) {
    if (!ctx || start < 0 || height < 0) return AVERROR(EINVAL);
    return sws_send_slice(ctx, (unsigned)start, (unsigned)height);
}

int fk_sws_receive_slice(void *ctx, int start, int height) {
    if (!ctx || start < 0 || height < 0) return AVERROR(EINVAL);
    return sws_receive_slice(ctx, (unsigned)start, (unsigned)height);
}

int fk_sws_receive_slice_alignment(void *ctx) {
    return ctx ? (int)sws_receive_slice_alignment(ctx) : 0;
}

int fk_sws_is_supported_input(int format) {
    return sws_isSupportedInput((enum AVPixelFormat)format);
}

int fk_sws_is_supported_output(int format) {
    return sws_isSupportedOutput((enum AVPixelFormat)format);
}

int fk_sws_is_supported_endianness(int format) {
    return sws_isSupportedEndiannessConversion((enum AVPixelFormat)format);
}

int fk_sws_test_format(int format, int output) {
    return sws_test_format((enum AVPixelFormat)format, output);
}

int fk_sws_test_colorspace(int colorspace, int output) {
    return sws_test_colorspace((enum AVColorSpace)colorspace, output);
}

int fk_sws_test_primaries(int primaries, int output) {
    return sws_test_primaries((enum AVColorPrimaries)primaries, output);
}

int fk_sws_test_transfer(int transfer, int output) {
    return sws_test_transfer((enum AVColorTransferCharacteristic)transfer, output);
}

int fk_sws_test_frame(void *frame, int output) {
    return frame ? sws_test_frame(frame, output) : 0;
}

static void fk_write_i32_le(uint8_t *out, int value) {
    out[0] = (uint8_t)(value & 0xFF);
    out[1] = (uint8_t)((value >> 8) & 0xFF);
    out[2] = (uint8_t)((value >> 16) & 0xFF);
    out[3] = (uint8_t)((value >> 24) & 0xFF);
}

int fk_sws_get_colorspace(void *ctx, uint8_t *out, int out_size) {
    SwsContext *c = ctx;
    if (!c || !out || out_size < 20) return AVERROR(EINVAL);
    int *inv_table = NULL;
    int *table = NULL;
    int src_range = 0, dst_range = 0, brightness = 0, contrast = 0, saturation = 0;
    int ret = sws_getColorspaceDetails(c, &inv_table, &src_range, &table, &dst_range,
                                       &brightness, &contrast, &saturation);
    if (ret < 0) return ret;
    fk_write_i32_le(out + 0, src_range);
    fk_write_i32_le(out + 4, dst_range);
    fk_write_i32_le(out + 8, brightness);
    fk_write_i32_le(out + 12, contrast);
    fk_write_i32_le(out + 16, saturation);
    return 0;
}

int fk_sws_set_colorspace(void *ctx, int src_range, int dst_range, int brightness,
                          int contrast, int saturation) {
    SwsContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    int *inv_table = NULL;
    int *out_table = NULL;
    int old_src = 0, old_dst = 0, old_brightness = 0, old_contrast = 0, old_saturation = 0;
    if (sws_getColorspaceDetails(c, &inv_table, &old_src, &out_table, &old_dst,
                                 &old_brightness, &old_contrast, &old_saturation) < 0) {
        inv_table = NULL;
        out_table = NULL;
    }
    const int *fallback = sws_getCoefficients(SWS_CS_DEFAULT);
    const int *in_table = inv_table ? inv_table : fallback;
    const int *to_table = out_table ? out_table : fallback;
    return sws_setColorspaceDetails(c, in_table, src_range, to_table, dst_range,
                                    brightness, contrast, saturation);
}

/* ==================== libswresample ==================== */

/* Opaque handle: SwrContext plus the channel mapping it borrows. */
typedef struct fk_swr {
    SwrContext *ctx;
    int *channel_map;
} fk_swr;

static SwrContext *fk_swr_get(void *handle) {
    return handle ? ((fk_swr *)handle)->ctx : NULL;
}

static void *fk_swr_wrap(SwrContext *ctx) {
    if (!ctx) return NULL;
    fk_swr *handle = av_mallocz(sizeof(*handle));
    if (!handle) {
        swr_free(&ctx);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    handle->ctx = ctx;
    return handle;
}

void *fk_swr_alloc_set_opts(int out_sample_rate, int out_format, int out_channels,
                            int in_sample_rate, int in_format, int in_channels) {
    if (out_channels <= 0 || in_channels <= 0) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVChannelLayout out_layout;
    AVChannelLayout in_layout;
    av_channel_layout_default(&out_layout, out_channels);
    av_channel_layout_default(&in_layout, in_channels);
    SwrContext *ctx = NULL;
    int ret = swr_alloc_set_opts2(&ctx, &out_layout, (enum AVSampleFormat)out_format,
                                  out_sample_rate, &in_layout,
                                  (enum AVSampleFormat)in_format, in_sample_rate, 0, NULL);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return fk_swr_wrap(ctx);
}

void *fk_swr_alloc_set_opts2(void *out_layout, int out_format, int out_rate,
                             void *in_layout, int in_format, int in_rate) {
    if (!out_layout || !in_layout) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    SwrContext *ctx = NULL;
    int ret = swr_alloc_set_opts2(&ctx, out_layout, (enum AVSampleFormat)out_format,
                                  out_rate, in_layout,
                                  (enum AVSampleFormat)in_format, in_rate, 0, NULL);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    return fk_swr_wrap(ctx);
}

int fk_swr_init(void *ctx) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_init(s) : AVERROR(EINVAL);
}

int fk_swr_is_initialized(void *ctx) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_is_initialized(s) : 0;
}

void fk_swr_close(void *ctx) {
    SwrContext *s = fk_swr_get(ctx);
    if (s) swr_close(s);
}

int fk_swr_convert(void *ctx, void *out, int out_count, void *in, int in_count) {
    SwrContext *s = fk_swr_get(ctx);
    if (!s || !out || out_count < 0 || in_count < 0) return AVERROR(EINVAL);
    AVFrame *out_frame = out;
    AVFrame *in_frame = in;
    uint8_t **out_data = out_frame->extended_data
                             ? out_frame->extended_data
                             : out_frame->data;
    const uint8_t *const *in_data = NULL;
    if (in_frame) {
        in_data = (const uint8_t *const *)(in_frame->extended_data
                                               ? in_frame->extended_data
                                               : in_frame->data);
    }
    return swr_convert(s, out_data, out_count, in_data, in_count);
}

int fk_swr_convert_frame(void *ctx, void *out, void *in) {
    SwrContext *s = fk_swr_get(ctx);
    if (!s || !out) return AVERROR(EINVAL);
    return swr_convert_frame(s, out, in);
}

int fk_swr_get_out_samples(void *ctx, int in_samples) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_get_out_samples(s, in_samples) : AVERROR(EINVAL);
}

fk_i64 fk_swr_get_delay(void *ctx, fk_i64 base) {
    SwrContext *s = fk_swr_get(ctx);
    if (!s) return 0;
    return (fk_i64)swr_get_delay(s, (int64_t)base);
}

int fk_swr_set_compensation(void *ctx, int sample_delta, int compensation_distance) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_set_compensation(s, sample_delta, compensation_distance)
             : AVERROR(EINVAL);
}

int fk_swr_set_channel_mapping(void *handle, const uint8_t *map_bytes,
                               int map_bytes_size, int count) {
    fk_swr *h = handle;
    if (!h || !h->ctx || !map_bytes || count <= 0 || map_bytes_size < 0 ||
        count > INT_MAX / 4 || (size_t)count * 4 > (size_t)map_bytes_size) {
        return AVERROR(EINVAL);
    }
    AVChannelLayout input_layout;
    memset(&input_layout, 0, sizeof(input_layout));
    int ret = av_opt_get_chlayout(h->ctx, "ichl", 0, &input_layout);
    if (ret < 0) return ret;
    int channels = input_layout.nb_channels;
    av_channel_layout_uninit(&input_layout);
    if (channels <= 0 || count != channels) return AVERROR(EINVAL);

    int *map = av_malloc_array((size_t)count, sizeof(int));
    if (!map) return AVERROR(ENOMEM);
    for (int i = 0; i < count; i++) {
        size_t offset = (size_t)i * 4;
        int32_t value = (int32_t)(
            (uint32_t)map_bytes[offset] |
            ((uint32_t)map_bytes[offset + 1] << 8) |
            ((uint32_t)map_bytes[offset + 2] << 16) |
            ((uint32_t)map_bytes[offset + 3] << 24));
        if (value < -1 || value >= channels) {
            av_free(map);
            return AVERROR(EINVAL);
        }
        map[i] = value;
    }
    /* swr_set_channel_mapping only retains the pointer. */
    ret = swr_set_channel_mapping(h->ctx, map);
    if (ret < 0) {
        av_free(map);
        return ret;
    }
    av_free(h->channel_map);
    h->channel_map = map;
    return 0;
}

int fk_swr_drop_output(void *ctx, int count) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_drop_output(s, count) : AVERROR(EINVAL);
}

int fk_swr_inject_silence(void *ctx, int count) {
    SwrContext *s = fk_swr_get(ctx);
    return s ? swr_inject_silence(s, count) : AVERROR(EINVAL);
}

fk_i64 fk_swr_next_pts(void *ctx, fk_i64 pts) {
    SwrContext *s = fk_swr_get(ctx);
    if (!s) return 0;
    return (fk_i64)swr_next_pts(s, (int64_t)pts);
}

int fk_swr_config_frame(void *ctx, void *out, void *in) {
    SwrContext *s = fk_swr_get(ctx);
    if (!s) return AVERROR(EINVAL);
    return swr_config_frame(s, out, in);
}

void fk_swr_free(void *handle) {
    fk_swr *h = handle;
    if (!h) return;
    SwrContext *c = h->ctx;
    if (c) swr_free(&c);
    av_free(h->channel_map);
    av_free(h);
}

/* ==================== libavdevice ==================== */

typedef struct fk_device_list {
    AVDeviceInfoList *value;
} fk_device_list;

static void *fk_device_wrap_list(AVDeviceInfoList *list, int ret) {
    if (ret < 0 || !list) {
        if (list) avdevice_free_list_devices(&list);
        fk_set_last_error(ret < 0 ? ret : AVERROR(ENOMEM));
        return NULL;
    }
    fk_device_list *wrapper = av_mallocz(sizeof(*wrapper));
    if (!wrapper) {
        avdevice_free_list_devices(&list);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    wrapper->value = list;
    return wrapper;
}

void fk_device_register_all(void) { avdevice_register_all(); }

void *fk_device_list_input_sources(void *device, const char *device_name, void *dict) {
    AVDeviceInfoList *list = NULL;
    AVDictionary *options = dict ? *fk_dict_options(dict) : NULL;
    int ret = avdevice_list_input_sources(device, device_name, options, &list);
    return fk_device_wrap_list(list, ret);
}

void *fk_device_list_output_sinks(void *device, const char *device_name, void *dict) {
    AVDeviceInfoList *list = NULL;
    AVDictionary *options = dict ? *fk_dict_options(dict) : NULL;
    int ret = avdevice_list_output_sinks(device, device_name, options, &list);
    return fk_device_wrap_list(list, ret);
}

void *fk_device_list_devices(void *format_ctx) {
    if (!format_ctx) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVDeviceInfoList *list = NULL;
    int ret = avdevice_list_devices(format_ctx, &list);
    return fk_device_wrap_list(list, ret);
}

void fk_device_list_free(void *list) {
    fk_device_list *wrapper = list;
    if (!wrapper) return;
    if (wrapper->value) avdevice_free_list_devices(&wrapper->value);
    av_free(wrapper);
}

int fk_device_list_count(void *list) {
    fk_device_list *wrapper = list;
    return (wrapper && wrapper->value) ? wrapper->value->nb_devices : 0;
}

int fk_device_list_default(void *list) {
    fk_device_list *wrapper = list;
    return (wrapper && wrapper->value) ? wrapper->value->default_device : -1;
}

static AVDeviceInfo *fk_device_at(void *list, int index) {
    fk_device_list *wrapper = list;
    if (!wrapper || !wrapper->value || index < 0 || index >= wrapper->value->nb_devices) {
        return NULL;
    }
    return wrapper->value->devices[index];
}

const char *fk_device_list_name(void *list, int index) {
    AVDeviceInfo *info = fk_device_at(list, index);
    return info ? info->device_name : NULL;
}

const char *fk_device_list_description(void *list, int index) {
    AVDeviceInfo *info = fk_device_at(list, index);
    return info ? info->device_description : NULL;
}

int fk_device_list_media_type_count(void *list, int index) {
    AVDeviceInfo *info = fk_device_at(list, index);
    return info ? info->nb_media_types : 0;
}

int fk_device_list_media_type_at(void *list, int index, int media_index) {
    AVDeviceInfo *info = fk_device_at(list, index);
    if (!info || media_index < 0 || media_index >= info->nb_media_types || !info->media_types) {
        return -1;
    }
    return (int)info->media_types[media_index];
}

int fk_device_app_to_dev_control_message(void *ctx, int type, const uint8_t *data, int data_size) {
    if (!ctx || data_size < 0 || (data_size > 0 && !data)) return AVERROR(EINVAL);
    return avdevice_app_to_dev_control_message(ctx, (enum AVAppToDevMessageType)type,
                                               (void *)data, (size_t)data_size);
}

int fk_device_dev_to_app_control_message(void *ctx, int type, const uint8_t *data, int data_size) {
    if (!ctx || data_size < 0 || (data_size > 0 && !data)) return AVERROR(EINVAL);
    return avdevice_dev_to_app_control_message(ctx, (enum AVDevToAppMessageType)type,
                                               (void *)data, (size_t)data_size);
}

const char *fk_avdevice_configuration(void) { return avdevice_configuration(); }
const char *fk_avdevice_license(void) { return avdevice_license(); }

/* ==================== P2: libavutil hash, encoding, file ==================== */

void *fk_md5_alloc(void) {
    struct AVMD5 *ctx = av_md5_alloc();
    if (!ctx) fk_set_last_error(AVERROR(ENOMEM));
    return ctx;
}

void fk_md5_free(void *ctx) { av_free(ctx); }

void fk_md5_init(void *ctx) {
    if (ctx) av_md5_init(ctx);
}

void fk_md5_update(void *ctx, const uint8_t *data, int size) {
    if (!ctx || size < 0 || (size > 0 && !data)) return;
    av_md5_update(ctx, data, (size_t)size);
}

int fk_md5_final(void *ctx, uint8_t *out, int out_size) {
    if (!ctx || !out || out_size < 16) return AVERROR(EINVAL);
    av_md5_final(ctx, out);
    return 16;
}

typedef struct fk_sha_ctx {
    struct AVSHA *ctx;
    int bits;
} fk_sha_ctx;

typedef struct fk_sha512_ctx {
    struct AVSHA512 *ctx;
    int bits;
} fk_sha512_ctx;

void *fk_sha_alloc(void) {
    fk_sha_ctx *wrapper = av_mallocz(sizeof(*wrapper));
    if (!wrapper) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    wrapper->ctx = av_sha_alloc();
    if (!wrapper->ctx) {
        av_free(wrapper);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    return wrapper;
}

void fk_sha_free(void *ctx) {
    fk_sha_ctx *wrapper = ctx;
    if (!wrapper) return;
    av_free(wrapper->ctx);
    av_free(wrapper);
}

int fk_sha_init(void *ctx, int bits) {
    fk_sha_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx) return AVERROR(EINVAL);
    int ret = av_sha_init(wrapper->ctx, bits);
    if (ret < 0) {
        wrapper->bits = 0;
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    wrapper->bits = bits;
    return 0;
}

void fk_sha_update(void *ctx, const uint8_t *data, int size) {
    fk_sha_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx || size < 0 || (size > 0 && !data)) return;
    av_sha_update(wrapper->ctx, data, (size_t)size);
}

int fk_sha_final(void *ctx, uint8_t *out, int out_size) {
    fk_sha_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx || !out || wrapper->bits <= 0 ||
        out_size < wrapper->bits / 8) {
        return AVERROR(EINVAL);
    }
    av_sha_final(wrapper->ctx, out);
    return wrapper->bits / 8;
}

void *fk_sha512_alloc(void) {
    fk_sha512_ctx *wrapper = av_mallocz(sizeof(*wrapper));
    if (!wrapper) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    wrapper->ctx = av_sha512_alloc();
    if (!wrapper->ctx) {
        av_free(wrapper);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    return wrapper;
}

void fk_sha512_free(void *ctx) {
    fk_sha512_ctx *wrapper = ctx;
    if (!wrapper) return;
    av_free(wrapper->ctx);
    av_free(wrapper);
}

int fk_sha512_init(void *ctx, int bits) {
    fk_sha512_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx) return AVERROR(EINVAL);
    int ret = av_sha512_init(wrapper->ctx, bits);
    if (ret < 0) {
        wrapper->bits = 0;
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    wrapper->bits = bits;
    return 0;
}

void fk_sha512_update(void *ctx, const uint8_t *data, int size) {
    fk_sha512_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx || size < 0 || (size > 0 && !data)) return;
    av_sha512_update(wrapper->ctx, data, (size_t)size);
}

int fk_sha512_final(void *ctx, uint8_t *out, int out_size) {
    fk_sha512_ctx *wrapper = ctx;
    if (!wrapper || !wrapper->ctx || !out || wrapper->bits <= 0 ||
        out_size < wrapper->bits / 8) {
        return AVERROR(EINVAL);
    }
    av_sha512_final(wrapper->ctx, out);
    return wrapper->bits / 8;
}

void *fk_hmac_alloc(int type) {
    AVHMAC *ctx = av_hmac_alloc((enum AVHMACType)type);
    if (!ctx) fk_set_last_error(AVERROR(EINVAL));
    return ctx;
}

void fk_hmac_free(void *ctx) {
    if (ctx) av_hmac_free(ctx);
}

void fk_hmac_init(void *ctx, const uint8_t *key, int key_size) {
    if (!ctx || key_size < 0 || (key_size > 0 && !key)) return;
    av_hmac_init(ctx, key, (unsigned int)key_size);
}

void fk_hmac_update(void *ctx, const uint8_t *data, int size) {
    if (!ctx || size < 0 || (size > 0 && !data)) return;
    av_hmac_update(ctx, data, (unsigned int)size);
}

int fk_hmac_final(void *ctx, uint8_t *out, int out_size) {
    if (!ctx || !out || out_size <= 0) return AVERROR(EINVAL);
    return av_hmac_final(ctx, out, (unsigned int)out_size);
}

int fk_crc_calc(int id, int crc, const uint8_t *data, int size) {
    if (id < 0 || id >= AV_CRC_MAX || size < 0 || (size > 0 && !data)) {
        fk_set_last_error(AVERROR(EINVAL));
        return 0;
    }
    const AVCRC *table = av_crc_get_table((AVCRCId)id);
    if (!table) {
        fk_set_last_error(AVERROR(EINVAL));
        return 0;
    }
    return (int)av_crc(table, (uint32_t)crc, data, (size_t)size);
}

int fk_crc_calc_custom(int le, int bits, int poly, int crc,
                       const uint8_t *data, int size) {
    if (bits <= 0 || bits > 32 || size < 0 || (size > 0 && !data)) {
        fk_set_last_error(AVERROR(EINVAL));
        return 0;
    }
    AVCRC table[1024];
    int ret = av_crc_init(table, le, bits, (uint32_t)poly, (int)sizeof(table));
    if (ret < 0) {
        fk_set_last_error(ret);
        return 0;
    }
    return (int)av_crc(table, (uint32_t)crc, data, (size_t)size);
}

int fk_adler32_update(int adler, const uint8_t *data, int size) {
    if (size < 0 || (size > 0 && !data)) {
        fk_set_last_error(AVERROR(EINVAL));
        return 0;
    }
    return (int)av_adler32_update((AVAdler)adler, data, (size_t)size);
}

int fk_base64_encode(const uint8_t *data, int size, uint8_t *out, int out_size) {
    if (size < 0 || !out || out_size <= 0 || (size > 0 && !data)) {
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    static const uint8_t empty = 0;
    char *result = av_base64_encode((char *)out, out_size, size > 0 ? data : &empty,
                                    (int)size);
    if (!result) {
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    return (int)strlen(result);
}

int fk_base64_decode(const char *in, uint8_t *out, int out_size) {
    if (!in || out_size < 0 || (out_size > 0 && !out)) {
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    uint8_t dummy = 0;
    return av_base64_decode(out_size > 0 ? out : &dummy, in, out_size);
}

void *fk_aes_alloc(void) {
    struct AVAES *ctx = av_aes_alloc();
    if (!ctx) fk_set_last_error(AVERROR(ENOMEM));
    return ctx;
}

void fk_aes_free(void *ctx) { av_free(ctx); }

int fk_aes_init(void *ctx, const uint8_t *key, int key_bits, int decrypt) {
    if (!ctx || !key) return AVERROR(EINVAL);
    int ret = av_aes_init(ctx, key, key_bits, decrypt);
    if (ret < 0) {
        fk_set_last_error(AVERROR(EINVAL));
        return AVERROR(EINVAL);
    }
    return 0;
}

int fk_aes_crypt(void *ctx, uint8_t *data, int blocks, uint8_t *iv) {
    if (!ctx || blocks < 0 || (blocks > 0 && !data)) return AVERROR(EINVAL);
    if (blocks == 0) return 0;
    av_aes_crypt(ctx, data, data, blocks, iv, 0);
    return 0;
}

typedef struct fk_file_mapping {
    uint8_t *data;
    size_t size;
} fk_file_mapping;

void *fk_file_map(const char *path) {
    if (!path) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    uint8_t *data = NULL;
    size_t size = 0;
    int ret = av_file_map(path, &data, &size, 0, NULL);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    if (size > (size_t)INT_MAX) {
        if (data) av_file_unmap(data, size);
        fk_set_last_error(AVERROR(EOVERFLOW));
        return NULL;
    }
    fk_file_mapping *mapping = av_mallocz(sizeof(*mapping));
    if (!mapping) {
        if (data) av_file_unmap(data, size);
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    mapping->data = data;
    mapping->size = size;
    return mapping;
}

int fk_file_map_size(void *mapping) {
    fk_file_mapping *m = mapping;
    if (!m) return 0;
    return m->size > (size_t)INT_MAX ? INT_MAX : (int)m->size;
}

int fk_file_map_copy(void *mapping, uint8_t *out, int size) {
    fk_file_mapping *m = mapping;
    if (!m || size < 0 || (size > 0 && !out)) return AVERROR(EINVAL);
    int copy = (int)m->size;
    if (copy > size) copy = size;
    if (copy > 0) {
        if (!m->data || !out) return AVERROR(EINVAL);
        memcpy(out, m->data, (size_t)copy);
    }
    return copy;
}

void fk_file_map_close(void *mapping) {
    fk_file_mapping *m = mapping;
    if (!m) return;
    if (m->data) av_file_unmap(m->data, m->size);
    av_free(m);
}

/* ==================== P2: libavutil hardware contexts ==================== */

int fk_hwdevice_find_type(const char *name) {
    if (!name) {
        fk_set_last_error(AVERROR(EINVAL));
        return AV_HWDEVICE_TYPE_NONE;
    }
    return (int)av_hwdevice_find_type_by_name(name);
}

const char *fk_hwdevice_type_name(int type) {
    return av_hwdevice_get_type_name((enum AVHWDeviceType)type);
}

int fk_hwdevice_iterate_types(int prev) {
    return (int)av_hwdevice_iterate_types((enum AVHWDeviceType)prev);
}

void *fk_hwdevice_ctx_alloc(int type) {
    AVBufferRef *ref = av_hwdevice_ctx_alloc((enum AVHWDeviceType)type);
    if (!ref) fk_set_last_error(AVERROR(ENOSYS));
    return ref;
}

int fk_hwdevice_ctx_init(void *ref) {
    return ref ? av_hwdevice_ctx_init(ref) : AVERROR(EINVAL);
}

void *fk_hwdevice_ctx_create(int type, const char *device, void *dict, int flags) {
    AVBufferRef *out = NULL;
    AVDictionary *options = dict ? *fk_dict_options(dict) : NULL;
    int ret = av_hwdevice_ctx_create(&out, (enum AVHWDeviceType)type, device,
                                     options, flags);
    if (ret < 0) {
        fk_set_last_error(ret);
        if (out) av_buffer_unref(&out);
        return NULL;
    }
    return out;
}

void *fk_hwdevice_ctx_create_derived(int type, void *src, int flags) {
    if (!src) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *out = NULL;
    int ret = av_hwdevice_ctx_create_derived(&out, (enum AVHWDeviceType)type,
                                             (AVBufferRef *)src, flags);
    if (ret < 0) {
        fk_set_last_error(ret);
        if (out) av_buffer_unref(&out);
        return NULL;
    }
    return out;
}

void *fk_hwdevice_ctx_create_derived_opts(int type, void *src, void *dict, int flags) {
    if (!src) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *out = NULL;
    AVDictionary *options = dict ? *fk_dict_options(dict) : NULL;
    int ret = av_hwdevice_ctx_create_derived_opts(
        &out, (enum AVHWDeviceType)type, (AVBufferRef *)src, options, flags);
    if (ret < 0) {
        fk_set_last_error(ret);
        if (out) av_buffer_unref(&out);
        return NULL;
    }
    return out;
}

void *fk_hwdevice_ctx_ref(void *ref) {
    if (!ref) return NULL;
    AVBufferRef *result = av_buffer_ref((AVBufferRef *)ref);
    if (!result) fk_set_last_error(AVERROR(ENOMEM));
    return result;
}

void fk_hwdevice_ctx_unref(void *ref) {
    if (ref) {
        AVBufferRef *r = ref;
        av_buffer_unref(&r);
    }
}

int fk_hwdevice_ctx_type(void *ref) {
    AVBufferRef *r = ref;
    if (!r || !r->data) return AV_HWDEVICE_TYPE_NONE;
    return (int)((AVHWDeviceContext *)r->data)->type;
}

void *fk_hwframe_ctx_alloc(void *device_ref) {
    if (!device_ref) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *ref = av_hwframe_ctx_alloc((AVBufferRef *)device_ref);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

int fk_hwframe_ctx_init(void *ref) {
    return ref ? av_hwframe_ctx_init((AVBufferRef *)ref) : AVERROR(EINVAL);
}

void fk_hwframe_ctx_unref(void *ref) {
    if (ref) {
        AVBufferRef *r = ref;
        av_buffer_unref(&r);
    }
}

enum {
    FK_HWFRAME_FORMAT = 0,
    FK_HWFRAME_SW_FORMAT = 1,
    FK_HWFRAME_WIDTH = 2,
    FK_HWFRAME_HEIGHT = 3,
    FK_HWFRAME_INITIAL_POOL_SIZE = 4,
    FK_HWFRAME_DEVICE_TYPE = 5,
};

static AVHWFramesContext *fk_hwframe_ctx_data(void *ref) {
    AVBufferRef *r = ref;
    if (!r || !r->data) return NULL;
    return (AVHWFramesContext *)r->data;
}

int fk_hwframe_ctx_get_int(void *ref, int field) {
    AVHWFramesContext *ctx = fk_hwframe_ctx_data(ref);
    if (!ctx) return AVERROR(EINVAL);
    switch (field) {
        case FK_HWFRAME_FORMAT: return ctx->format;
        case FK_HWFRAME_SW_FORMAT: return ctx->sw_format;
        case FK_HWFRAME_WIDTH: return ctx->width;
        case FK_HWFRAME_HEIGHT: return ctx->height;
        case FK_HWFRAME_INITIAL_POOL_SIZE: return ctx->initial_pool_size;
        case FK_HWFRAME_DEVICE_TYPE:
            if (!ctx->device_ref || !ctx->device_ref->data)
                return AV_HWDEVICE_TYPE_NONE;
            return (int)((AVHWDeviceContext *)ctx->device_ref->data)->type;
        default: return AVERROR(EINVAL);
    }
}

int fk_hwframe_ctx_set_int(void *ref, int field, int value) {
    AVHWFramesContext *ctx = fk_hwframe_ctx_data(ref);
    if (!ctx) return AVERROR(EINVAL);
    switch (field) {
        case FK_HWFRAME_FORMAT: ctx->format = (enum AVPixelFormat)value; return 0;
        case FK_HWFRAME_SW_FORMAT: ctx->sw_format = (enum AVPixelFormat)value; return 0;
        case FK_HWFRAME_WIDTH: ctx->width = value; return 0;
        case FK_HWFRAME_HEIGHT: ctx->height = value; return 0;
        case FK_HWFRAME_INITIAL_POOL_SIZE: ctx->initial_pool_size = value; return 0;
        default: return AVERROR(EINVAL);
    }
}

int fk_hwframe_get_buffer(void *ctx, void *frame, int flags) {
    if (!ctx || !frame) return AVERROR(EINVAL);
    return av_hwframe_get_buffer((AVBufferRef *)ctx, (AVFrame *)frame, flags);
}

int fk_hwframe_get_transfer_buffer(void *ctx, void *frame) {
    if (!ctx || !frame) return AVERROR(EINVAL);
    return av_hwframe_get_transfer_buffer((AVBufferRef *)ctx, (AVFrame *)frame);
}

int fk_hwframe_transfer_data(void *dst, void *src, int flags) {
    if (!dst || !src) return AVERROR(EINVAL);
    return av_hwframe_transfer_data((AVFrame *)dst, (const AVFrame *)src, flags);
}

int fk_hwframe_map(void *dst, void *src, int flags) {
    if (!dst || !src) return AVERROR(EINVAL);
    return av_hwframe_map((AVFrame *)dst, (const AVFrame *)src, flags);
}

static enum AVPixelFormat *fk_hwframe_transfer_formats(void *ctx, int direction, int *count) {
    if (count) *count = 0;
    if (!ctx) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    enum AVPixelFormat *formats = NULL;
    int ret = av_hwframe_transfer_get_formats((AVBufferRef *)ctx,
                                              (enum AVHWFrameTransferDirection)direction,
                                              &formats, 0);
    if (ret < 0) {
        fk_set_last_error(ret);
        return NULL;
    }
    if (!formats) {
        fk_set_last_error(AVERROR(ENOMEM));
        return NULL;
    }
    int n = 0;
    while (formats[n] != AV_PIX_FMT_NONE) n++;
    if (count) *count = n;
    return formats;
}

int fk_hwframe_transfer_format_count(void *ctx, int direction) {
    int count = 0;
    enum AVPixelFormat *formats = fk_hwframe_transfer_formats(ctx, direction, &count);
    if (!formats) return count;
    av_free(formats);
    return count;
}

int fk_hwframe_transfer_format_at(void *ctx, int direction, int index) {
    int count = 0;
    enum AVPixelFormat *formats = fk_hwframe_transfer_formats(ctx, direction, &count);
    if (!formats) return AV_PIX_FMT_NONE;
    int result = (index >= 0 && index < count) ? (int)formats[index] : AV_PIX_FMT_NONE;
    av_free(formats);
    return result;
}

void *fk_hwframe_ctx_create_derived(int format, void *derived_device,
                                    void *source_frames, int flags) {
    if (!derived_device || !source_frames) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVBufferRef *out = NULL;
    int ret = av_hwframe_ctx_create_derived(&out, (enum AVPixelFormat)format,
                                            (AVBufferRef *)derived_device,
                                            (AVBufferRef *)source_frames, flags);
    if (ret < 0) {
        fk_set_last_error(ret);
        if (out) av_buffer_unref(&out);
        return NULL;
    }
    return out;
}

void *fk_hwdevice_constraints(void *ref) {
    if (!ref) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    return av_hwdevice_get_hwframe_constraints((AVBufferRef *)ref, NULL);
}

enum {
    FK_HWCONSTRAINTS_MIN_WIDTH = 0,
    FK_HWCONSTRAINTS_MIN_HEIGHT = 1,
    FK_HWCONSTRAINTS_MAX_WIDTH = 2,
    FK_HWCONSTRAINTS_MAX_HEIGHT = 3,
};

int fk_hwdevice_constraints_get_int(void *constraints, int field) {
    AVHWFramesConstraints *c = constraints;
    if (!c) return AVERROR(EINVAL);
    switch (field) {
        case FK_HWCONSTRAINTS_MIN_WIDTH: return c->min_width;
        case FK_HWCONSTRAINTS_MIN_HEIGHT: return c->min_height;
        case FK_HWCONSTRAINTS_MAX_WIDTH: return c->max_width;
        case FK_HWCONSTRAINTS_MAX_HEIGHT: return c->max_height;
        default: return AVERROR(EINVAL);
    }
}

static const enum AVPixelFormat *fk_constraints_formats(void *constraints, int which) {
    AVHWFramesConstraints *c = constraints;
    if (!c) return NULL;
    return which == 0 ? c->valid_hw_formats : c->valid_sw_formats;
}

int fk_hwdevice_constraints_format_count(void *constraints, int which) {
    const enum AVPixelFormat *formats = fk_constraints_formats(constraints, which);
    if (!formats) return 0;
    int count = 0;
    while (formats[count] != AV_PIX_FMT_NONE) count++;
    return count;
}

int fk_hwdevice_constraints_format_at(void *constraints, int which, int index) {
    const enum AVPixelFormat *formats = fk_constraints_formats(constraints, which);
    if (!formats || index < 0) return AV_PIX_FMT_NONE;
    int count = 0;
    while (formats[count] != AV_PIX_FMT_NONE) {
        if (count == index) return (int)formats[count];
        count++;
    }
    return AV_PIX_FMT_NONE;
}

void fk_hwdevice_constraints_free(void *constraints) {
    if (!constraints) return;
    AVHWFramesConstraints *c = constraints;
    av_hwframe_constraints_free(&c);
}

int fk_frame_set_hw_frames_ctx(void *frame, void *ref) {
    AVFrame *f = frame;
    if (!f) return AVERROR(EINVAL);
    AVBufferRef *new_ref = ref ? av_buffer_ref((AVBufferRef *)ref) : NULL;
    if (ref && !new_ref) return AVERROR(ENOMEM);
    av_buffer_unref(&f->hw_frames_ctx);
    f->hw_frames_ctx = new_ref;
    return 0;
}

void *fk_frame_get_hw_frames_ctx(void *frame) {
    AVFrame *f = frame;
    if (!f || !f->hw_frames_ctx) return NULL;
    AVBufferRef *ref = av_buffer_ref(f->hw_frames_ctx);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

int fk_avctx_set_hw_device_ctx(void *ctx, void *ref) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    AVBufferRef *new_ref = ref ? av_buffer_ref((AVBufferRef *)ref) : NULL;
    if (ref && !new_ref) return AVERROR(ENOMEM);
    av_buffer_unref(&c->hw_device_ctx);
    c->hw_device_ctx = new_ref;
    return 0;
}

void *fk_avctx_get_hw_device_ctx(void *ctx) {
    AVCodecContext *c = ctx;
    if (!c || !c->hw_device_ctx) return NULL;
    AVBufferRef *ref = av_buffer_ref(c->hw_device_ctx);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

int fk_avctx_set_hw_frames_ctx(void *ctx, void *ref) {
    AVCodecContext *c = ctx;
    if (!c) return AVERROR(EINVAL);
    AVBufferRef *new_ref = ref ? av_buffer_ref((AVBufferRef *)ref) : NULL;
    if (ref && !new_ref) return AVERROR(ENOMEM);
    av_buffer_unref(&c->hw_frames_ctx);
    c->hw_frames_ctx = new_ref;
    return 0;
}

void *fk_avctx_get_hw_frames_ctx(void *ctx) {
    AVCodecContext *c = ctx;
    if (!c || !c->hw_frames_ctx) return NULL;
    AVBufferRef *ref = av_buffer_ref(c->hw_frames_ctx);
    if (!ref) fk_set_last_error(AVERROR(ENOMEM));
    return ref;
}

/* ==================== P2: libavcodec subtitles ==================== */

typedef struct fk_subtitle {
    AVSubtitle value;
} fk_subtitle;

static AVSubtitleRect *fk_subtitle_rect_at(void *subtitle, int index) {
    fk_subtitle *s = subtitle;
    if (!s || index < 0 || (unsigned int)index >= s->value.num_rects ||
        !s->value.rects) {
        return NULL;
    }
    return s->value.rects[index];
}

void *fk_subtitle_alloc(void) {
    fk_subtitle *s = av_mallocz(sizeof(*s));
    if (!s) fk_set_last_error(AVERROR(ENOMEM));
    return s;
}

void fk_subtitle_free(void *subtitle) {
    fk_subtitle *s = subtitle;
    if (!s) return;
    avsubtitle_free(&s->value);
    av_free(s);
}

void fk_subtitle_clear(void *subtitle) {
    fk_subtitle *s = subtitle;
    if (!s) return;
    avsubtitle_free(&s->value);
    memset(&s->value, 0, sizeof(s->value));
}

int fk_subtitle_decode(void *avctx, void *packet, void *subtitle, int *got) {
    fk_subtitle *s = subtitle;
    if (!avctx || !s || !got) return AVERROR(EINVAL);
    AVPacket empty;
    memset(&empty, 0, sizeof(empty));
    AVPacket *pkt = packet ? (AVPacket *)packet : &empty;
    *got = 0;
    return avcodec_decode_subtitle2((AVCodecContext *)avctx, &s->value, got, pkt);
}

int fk_subtitle_encode(void *avctx, void *subtitle, uint8_t *out, int out_size) {
    fk_subtitle *s = subtitle;
    if (!avctx || !s || !out || out_size <= 0) return AVERROR(EINVAL);
    return avcodec_encode_subtitle((AVCodecContext *)avctx, out, out_size, &s->value);
}

enum {
    FK_SUBTITLE_FORMAT = 0,
    FK_SUBTITLE_START_DISPLAY_TIME = 1,
    FK_SUBTITLE_END_DISPLAY_TIME = 2,
};

int fk_subtitle_get_int(void *subtitle, int field) {
    fk_subtitle *s = subtitle;
    if (!s) return 0;
    switch (field) {
        case FK_SUBTITLE_FORMAT: return s->value.format;
        case FK_SUBTITLE_START_DISPLAY_TIME: return (int)s->value.start_display_time;
        case FK_SUBTITLE_END_DISPLAY_TIME: return (int)s->value.end_display_time;
        default: return 0;
    }
}

void fk_subtitle_set_int(void *subtitle, int field, int value) {
    fk_subtitle *s = subtitle;
    if (!s) return;
    switch (field) {
        case FK_SUBTITLE_FORMAT: s->value.format = (uint16_t)value; break;
        case FK_SUBTITLE_START_DISPLAY_TIME: s->value.start_display_time = (uint32_t)value; break;
        case FK_SUBTITLE_END_DISPLAY_TIME: s->value.end_display_time = (uint32_t)value; break;
        default: break;
    }
}

fk_i64 fk_subtitle_get_pts(void *subtitle) {
    fk_subtitle *s = subtitle;
    return s ? (fk_i64)s->value.pts : 0;
}

void fk_subtitle_set_pts(void *subtitle, fk_i64 pts) {
    fk_subtitle *s = subtitle;
    if (s) s->value.pts = (int64_t)pts;
}

int fk_subtitle_rect_count(void *subtitle) {
    fk_subtitle *s = subtitle;
    return s ? (int)s->value.num_rects : 0;
}

const char *fk_subtitle_rect_text(void *subtitle, int index) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    return r ? r->text : NULL;
}

const char *fk_subtitle_rect_ass(void *subtitle, int index) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    return r ? r->ass : NULL;
}

enum {
    FK_SUBTITLE_RECT_TYPE = 0,
    FK_SUBTITLE_RECT_FLAGS = 1,
    FK_SUBTITLE_RECT_X = 2,
    FK_SUBTITLE_RECT_Y = 3,
    FK_SUBTITLE_RECT_W = 4,
    FK_SUBTITLE_RECT_H = 5,
    FK_SUBTITLE_RECT_NB_COLORS = 6,
};

int fk_subtitle_rect_get_int(void *subtitle, int index, int field) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    if (!r) return 0;
    switch (field) {
        case FK_SUBTITLE_RECT_TYPE: return (int)r->type;
        case FK_SUBTITLE_RECT_FLAGS: return r->flags;
        case FK_SUBTITLE_RECT_X: return r->x;
        case FK_SUBTITLE_RECT_Y: return r->y;
        case FK_SUBTITLE_RECT_W: return r->w;
        case FK_SUBTITLE_RECT_H: return r->h;
        case FK_SUBTITLE_RECT_NB_COLORS: return r->nb_colors;
        default: return 0;
    }
}

int fk_subtitle_rect_get_linesize(void *subtitle, int index, int plane) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    if (!r || plane < 0 || plane >= 4) return 0;
    return r->linesize[plane];
}

int fk_subtitle_rect_copy_data(void *subtitle, int index, int plane,
                               uint8_t *out, int out_size) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    if (!r || plane < 0 || plane >= 4 || out_size < 0 ||
        (out_size > 0 && !out)) {
        return AVERROR(EINVAL);
    }
    if (!r->data[plane] || r->linesize[plane] <= 0 || r->h <= 0) return 0;
    size_t max = (size_t)r->linesize[plane] * (size_t)r->h;
    size_t copy = (size_t)out_size;
    if (copy > max) copy = max;
    if (copy > 0) memcpy(out, r->data[plane], copy);
    return (int)copy;
}

int fk_subtitle_add_rect(void *subtitle, int type, int x, int y, int w, int h) {
    fk_subtitle *s = subtitle;
    if (!s || s->value.num_rects == UINT_MAX) return AVERROR(EINVAL);
    unsigned int count = s->value.num_rects;
    AVSubtitleRect **rects = av_realloc_array(s->value.rects, count + 1,
                                              sizeof(*rects));
    if (!rects) return AVERROR(ENOMEM);
    s->value.rects = rects;
    AVSubtitleRect *rect = av_mallocz(sizeof(*rect));
    if (!rect) return AVERROR(ENOMEM);
    rect->type = (enum AVSubtitleType)type;
    rect->x = x;
    rect->y = y;
    rect->w = w;
    rect->h = h;
    s->value.rects[count] = rect;
    s->value.num_rects = count + 1;
    return (int)count;
}

static int fk_subtitle_rect_set_string(void *subtitle, int index, const char *value,
                                       int ass) {
    AVSubtitleRect *r = fk_subtitle_rect_at(subtitle, index);
    if (!r) return AVERROR(EINVAL);
    char *copy = value ? av_strdup(value) : NULL;
    if (value && !copy) return AVERROR(ENOMEM);
    char **target = ass ? &r->ass : &r->text;
    av_free(*target);
    *target = copy;
    return 0;
}

int fk_subtitle_rect_set_text(void *subtitle, int index, const char *text) {
    return fk_subtitle_rect_set_string(subtitle, index, text, 0);
}

int fk_subtitle_rect_set_ass(void *subtitle, int index, const char *ass) {
    return fk_subtitle_rect_set_string(subtitle, index, ass, 1);
}

int fk_avctx_set_subtitle_header(void *ctx, const uint8_t *data, int size) {
    AVCodecContext *c = ctx;
    if (!c || size < 0 || (size > 0 && !data)) return AVERROR(EINVAL);
    av_freep(&c->subtitle_header);
    c->subtitle_header_size = 0;
    if (size == 0) return 0;
    c->subtitle_header = av_mallocz((size_t)size + 1);
    if (!c->subtitle_header) return AVERROR(ENOMEM);
    memcpy(c->subtitle_header, data, (size_t)size);
    c->subtitle_header_size = size;
    return 0;
}

int fk_avctx_get_subtitle_header_size(void *ctx) {
    AVCodecContext *c = ctx;
    return c ? c->subtitle_header_size : 0;
}

int fk_avctx_copy_subtitle_header(void *ctx, uint8_t *out, int out_size) {
    AVCodecContext *c = ctx;
    if (!c || out_size < 0 || (out_size > 0 && !out)) return AVERROR(EINVAL);
    int size = c->subtitle_header_size;
    if (size > out_size) size = out_size;
    if (size > 0 && c->subtitle_header) memcpy(out, c->subtitle_header, (size_t)size);
    return size;
}

/* ==================== P2: libavformat programs, chapters, stream groups ==================== */

static int fk_metadata_count_impl(const AVDictionary *dict) {
    return av_dict_count(dict);
}

static const char *fk_metadata_key_at_impl(const AVDictionary *dict, int index) {
    const AVDictionaryEntry *entry = fk_dict_entry_at((AVDictionary *)dict, index);
    return entry ? entry->key : NULL;
}

static const char *fk_metadata_value_at_impl(const AVDictionary *dict, int index) {
    const AVDictionaryEntry *entry = fk_dict_entry_at((AVDictionary *)dict, index);
    return entry ? entry->value : NULL;
}

static const char *fk_metadata_get_impl(const AVDictionary *dict, const char *key) {
    if (!dict || !key) return NULL;
    const AVDictionaryEntry *entry = av_dict_get(dict, key, NULL, 0);
    return entry ? entry->value : NULL;
}

static int fk_metadata_set_impl(AVDictionary **dict, const char *key,
                                const char *value) {
    if (!dict || !key) return AVERROR(EINVAL);
    return av_dict_set(dict, key, value, 0);
}

int fk_format_nb_programs(void *ctx) {
    AVFormatContext *s = ctx;
    return s ? (s->nb_programs > (unsigned int)INT_MAX ? INT_MAX
                                                       : (int)s->nb_programs) : 0;
}

void *fk_format_get_program(void *ctx, int index) {
    AVFormatContext *s = ctx;
    if (!s || index < 0 || (unsigned int)index >= s->nb_programs || !s->programs) {
        return NULL;
    }
    return s->programs[index];
}

int fk_format_nb_chapters(void *ctx) {
    AVFormatContext *s = ctx;
    return s ? (s->nb_chapters > (unsigned int)INT_MAX ? INT_MAX
                                                       : (int)s->nb_chapters) : 0;
}

void *fk_format_get_chapter(void *ctx, int index) {
    AVFormatContext *s = ctx;
    if (!s || index < 0 || (unsigned int)index >= s->nb_chapters || !s->chapters) {
        return NULL;
    }
    return s->chapters[index];
}

int fk_format_nb_stream_groups(void *ctx) {
    AVFormatContext *s = ctx;
    return s ? (s->nb_stream_groups > (unsigned int)INT_MAX ? INT_MAX
                                                            : (int)s->nb_stream_groups) : 0;
}

void *fk_format_get_stream_group(void *ctx, int index) {
    AVFormatContext *s = ctx;
    if (!s || index < 0 || (unsigned int)index >= s->nb_stream_groups ||
        !s->stream_groups) {
        return NULL;
    }
    return s->stream_groups[index];
}

void *fk_format_new_program(void *ctx, int id) {
    AVFormatContext *s = ctx;
    if (!s) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVProgram *program = av_new_program(s, id);
    if (!program) fk_set_last_error(AVERROR(ENOMEM));
    return program;
}

int fk_format_program_add_stream_index(void *ctx, int program_id, int stream_index) {
    AVFormatContext *s = ctx;
    if (!s || stream_index < 0) return AVERROR(EINVAL);
    return av_program_add_stream_index2(s, program_id, (unsigned int)stream_index);
}

void *fk_format_find_program_from_stream(void *ctx, void *last, int stream_index) {
    AVFormatContext *s = ctx;
    if (!s || stream_index < 0) return NULL;
    return av_find_program_from_stream(s, last, stream_index);
}

int fk_format_program_copy(void *dst, void *src, int program_id, int flags) {
    if (!dst || !src) return AVERROR(EINVAL);
    return av_program_copy(dst, src, program_id, flags);
}

void *fk_format_stream_group_create(void *ctx, int type, void *dict) {
    AVFormatContext *s = ctx;
    if (!s) {
        fk_set_last_error(AVERROR(EINVAL));
        return NULL;
    }
    AVDictionary **options = dict ? fk_dict_options(dict) : NULL;
    AVStreamGroup *group = avformat_stream_group_create(
        s, (enum AVStreamGroupParamsType)type, options);
    if (!group) fk_set_last_error(AVERROR(ENOMEM));
    return group;
}

int fk_stream_group_add_stream(void *group, void *stream) {
    if (!group || !stream) return AVERROR(EINVAL);
    return avformat_stream_group_add_stream((AVStreamGroup *)group,
                                            (AVStream *)stream);
}

int fk_stream_group_add_stream_group(void *group, void *child) {
    if (!group || !child) return AVERROR(EINVAL);
    return avformat_stream_group_add_stream_group((AVStreamGroup *)group,
                                                  (AVStreamGroup *)child);
}

const char *fk_stream_group_name(int type) {
    return avformat_stream_group_name((enum AVStreamGroupParamsType)type);
}

enum {
    FK_STREAM_GROUP_INDEX = 0,
    FK_STREAM_GROUP_TYPE = 1,
    FK_STREAM_GROUP_DISPOSITION = 2,
    FK_STREAM_GROUP_NB_ENTRIES = 3,
};

int fk_stream_group_get_int(void *group, int field) {
    AVStreamGroup *g = group;
    if (!g) return AVERROR(EINVAL);
    switch (field) {
        case FK_STREAM_GROUP_INDEX: return (int)g->index;
        case FK_STREAM_GROUP_TYPE: return (int)g->type;
        case FK_STREAM_GROUP_DISPOSITION: return g->disposition;
        case FK_STREAM_GROUP_NB_ENTRIES: return (int)g->nb_entries;
        default: return AVERROR(EINVAL);
    }
}

int fk_stream_group_set_int(void *group, int field, int value) {
    AVStreamGroup *g = group;
    if (!g) return AVERROR(EINVAL);
    switch (field) {
        case FK_STREAM_GROUP_DISPOSITION: g->disposition = value; return 0;
        default: return AVERROR(EINVAL);
    }
}

fk_i64 fk_stream_group_get_id(void *group) {
    AVStreamGroup *g = group;
    return g ? (fk_i64)g->id : 0;
}

int fk_stream_group_set_id(void *group, fk_i64 value) {
    AVStreamGroup *g = group;
    if (!g) return AVERROR(EINVAL);
    g->id = (int64_t)value;
    return 0;
}

int fk_stream_group_metadata_count(void *group) {
    AVStreamGroup *g = group;
    return g ? fk_metadata_count_impl(g->metadata) : 0;
}

const char *fk_stream_group_metadata_key_at(void *group, int index) {
    AVStreamGroup *g = group;
    return g ? fk_metadata_key_at_impl(g->metadata, index) : NULL;
}

const char *fk_stream_group_metadata_value_at(void *group, int index) {
    AVStreamGroup *g = group;
    return g ? fk_metadata_value_at_impl(g->metadata, index) : NULL;
}

const char *fk_stream_group_metadata_get(void *group, const char *key) {
    AVStreamGroup *g = group;
    return g ? fk_metadata_get_impl(g->metadata, key) : NULL;
}

int fk_stream_group_metadata_set(void *group, const char *key, const char *value) {
    AVStreamGroup *g = group;
    return g ? fk_metadata_set_impl(&g->metadata, key, value) : AVERROR(EINVAL);
}

int fk_stream_group_entry_type(void *group, int index) {
    AVStreamGroup *g = group;
    if (!g || index < 0 || (unsigned int)index >= g->nb_entries || !g->entries) {
        return -1;
    }
    return (int)g->entries[index]->type;
}

void *fk_stream_group_entry_stream(void *group, int index) {
    AVStreamGroup *g = group;
    if (!g || index < 0 || (unsigned int)index >= g->nb_entries ||
        !g->entries || g->entries[index]->type != AV_STREAM_GROUP_ENTRY_STREAM) {
        return NULL;
    }
    return g->entries[index]->stream;
}

void *fk_stream_group_entry_group(void *group, int index) {
    AVStreamGroup *g = group;
    if (!g || index < 0 || (unsigned int)index >= g->nb_entries ||
        !g->entries || g->entries[index]->type != AV_STREAM_GROUP_ENTRY_STREAM_GROUP) {
        return NULL;
    }
    return g->entries[index]->stream_group;
}

enum {
    FK_PROGRAM_ID = 0,
    FK_PROGRAM_FLAGS = 1,
    FK_PROGRAM_DISCARD = 2,
    FK_PROGRAM_PROGRAM_NUM = 3,
    FK_PROGRAM_PMT_PID = 4,
    FK_PROGRAM_PCR_PID = 5,
    FK_PROGRAM_PMT_VERSION = 6,
    FK_PROGRAM_PTS_WRAP_BEHAVIOR = 7,
};

enum {
    FK_PROGRAM_START_TIME = 0,
    FK_PROGRAM_END_TIME = 1,
    FK_PROGRAM_PTS_WRAP_REFERENCE = 2,
};

int fk_program_get_int(void *program, int field) {
    AVProgram *p = program;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PROGRAM_ID: return p->id;
        case FK_PROGRAM_FLAGS: return p->flags;
        case FK_PROGRAM_DISCARD: return (int)p->discard;
        case FK_PROGRAM_PROGRAM_NUM: return p->program_num;
        case FK_PROGRAM_PMT_PID: return p->pmt_pid;
        case FK_PROGRAM_PCR_PID: return p->pcr_pid;
        case FK_PROGRAM_PMT_VERSION: return p->pmt_version;
        case FK_PROGRAM_PTS_WRAP_BEHAVIOR: return p->pts_wrap_behavior;
        default: return AVERROR(EINVAL);
    }
}

int fk_program_set_int(void *program, int field, int value) {
    AVProgram *p = program;
    if (!p) return AVERROR(EINVAL);
    switch (field) {
        case FK_PROGRAM_ID: p->id = value; return 0;
        case FK_PROGRAM_FLAGS: p->flags = value; return 0;
        case FK_PROGRAM_DISCARD: p->discard = (enum AVDiscard)value; return 0;
        default: return AVERROR(EINVAL);
    }
}

fk_i64 fk_program_get_int64(void *program, int field) {
    AVProgram *p = program;
    if (!p) return 0;
    switch (field) {
        case FK_PROGRAM_START_TIME: return (fk_i64)p->start_time;
        case FK_PROGRAM_END_TIME: return (fk_i64)p->end_time;
        case FK_PROGRAM_PTS_WRAP_REFERENCE: return (fk_i64)p->pts_wrap_reference;
        default: return 0;
    }
}

int fk_program_stream_count(void *program) {
    AVProgram *p = program;
    return p ? (p->nb_stream_indexes > (unsigned int)INT_MAX ? INT_MAX
                                                            : (int)p->nb_stream_indexes) : 0;
}

int fk_program_stream_index_at(void *program, int index) {
    AVProgram *p = program;
    if (!p || index < 0 || (unsigned int)index >= p->nb_stream_indexes ||
        !p->stream_index) {
        return -1;
    }
    return (int)p->stream_index[index];
}

int fk_program_metadata_count(void *program) {
    AVProgram *p = program;
    return p ? fk_metadata_count_impl(p->metadata) : 0;
}

const char *fk_program_metadata_key_at(void *program, int index) {
    AVProgram *p = program;
    return p ? fk_metadata_key_at_impl(p->metadata, index) : NULL;
}

const char *fk_program_metadata_value_at(void *program, int index) {
    AVProgram *p = program;
    return p ? fk_metadata_value_at_impl(p->metadata, index) : NULL;
}

const char *fk_program_metadata_get(void *program, const char *key) {
    AVProgram *p = program;
    return p ? fk_metadata_get_impl(p->metadata, key) : NULL;
}

int fk_program_metadata_set(void *program, const char *key, const char *value) {
    AVProgram *p = program;
    return p ? fk_metadata_set_impl(&p->metadata, key, value) : AVERROR(EINVAL);
}

fk_i64 fk_chapter_get_id(void *chapter) {
    AVChapter *c = chapter;
    return c ? (fk_i64)c->id : 0;
}

int fk_chapter_get_time_base(void *chapter, int *num, int *den) {
    AVChapter *c = chapter;
    if (!c || !num || !den) return AVERROR(EINVAL);
    *num = c->time_base.num;
    *den = c->time_base.den;
    return 0;
}

fk_i64 fk_chapter_get_start(void *chapter) {
    AVChapter *c = chapter;
    return c ? (fk_i64)c->start : 0;
}

fk_i64 fk_chapter_get_end(void *chapter) {
    AVChapter *c = chapter;
    return c ? (fk_i64)c->end : 0;
}

int fk_chapter_metadata_count(void *chapter) {
    AVChapter *c = chapter;
    return c ? fk_metadata_count_impl(c->metadata) : 0;
}

const char *fk_chapter_metadata_key_at(void *chapter, int index) {
    AVChapter *c = chapter;
    return c ? fk_metadata_key_at_impl(c->metadata, index) : NULL;
}

const char *fk_chapter_metadata_value_at(void *chapter, int index) {
    AVChapter *c = chapter;
    return c ? fk_metadata_value_at_impl(c->metadata, index) : NULL;
}

const char *fk_chapter_metadata_get(void *chapter, const char *key) {
    AVChapter *c = chapter;
    return c ? fk_metadata_get_impl(c->metadata, key) : NULL;
}

int fk_chapter_metadata_set(void *chapter, const char *key, const char *value) {
    AVChapter *c = chapter;
    return c ? fk_metadata_set_impl(&c->metadata, key, value) : AVERROR(EINVAL);
}
