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

/*
 * Stable C ABI between FFmpeg and the Kotlin Multiplatform bindings.
 *
 * FFmpeg's public structs are not ABI-stable across releases and several APIs
 * use pointer-to-pointer out parameters that cinterop and JNI cannot express
 * ergonomically. Every object is therefore an opaque pointer owned by this
 * shim; accessors expose the handful of fields the Kotlin API needs. Handles
 * are plain pointers: on JVM they travel in a jlong, on Kotlin/Native they are
 * converted back through interpretCPointer().
 *
 * Strings returned by the shim are either static (version, format names) or a
 * per-thread buffer (error strings), and are copied by the caller's language
 * binding before the next call.
 */
#ifndef FFMPEG_KMP_H
#define FFMPEG_KMP_H

#include <stdint.h>

/*
 * 64-bit values cross the WebAssembly boundary as doubles: JavaScript has no
 * native 64-bit integer argument type, and timestamps/bitrates stay far below
 * 2^53. Native and JNI builds keep the exact int64_t representation.
 */
#ifdef __EMSCRIPTEN__
typedef double fk_i64;
#else
typedef int64_t fk_i64;
#endif

#ifdef __cplusplus
extern "C" {
#endif

/* ==================== Versions and build information ==================== */

const char *fk_version_info(void);
const char *fk_configuration(void);
const char *fk_license(void);

/* Error code of the last call that can fail without returning one. */
int fk_last_error(void);

unsigned fk_avutil_version(void);
unsigned fk_avcodec_version(void);
unsigned fk_avformat_version(void);
unsigned fk_avfilter_version(void);
unsigned fk_swscale_version(void);
unsigned fk_swresample_version(void);
unsigned fk_avdevice_version(void);

/* ==================== libavutil ==================== */

int fk_log_level(void);
void fk_log_set_level(int level);
void fk_log_message(int level, const char *message);

int fk_error_eagain(void);
int fk_error_eof(void);
int fk_error_eio(void);
const char *fk_error_string(int error);

const char *fk_pix_fmt_name(int format);
int fk_pix_fmt_get(const char *name);
const char *fk_sample_fmt_name(int format);
int fk_sample_fmt_get(const char *name);
int fk_sample_fmt_bytes(int format);

void *fk_dict_create(void);
void fk_dict_free(void *dict);
int fk_dict_set(void *dict, const char *key, const char *value);
int fk_dict_set_int(void *dict, const char *key, fk_i64 value);
const char *fk_dict_get(void *dict, const char *key);
fk_i64 fk_dict_get_int(void *dict, const char *key, fk_i64 fallback);
int fk_dict_count(void *dict);

void *fk_frame_alloc(void);
void fk_frame_free(void *frame);
void fk_frame_unref(void *frame);
int fk_frame_ref(void *dst, void *src);
int fk_frame_get_buffer(void *frame, int align);
int fk_frame_make_writable(void *frame);

int fk_frame_set_video(void *frame, int width, int height, int format);
int fk_frame_set_audio(void *frame, int sample_rate, int format, int nb_samples, int channels);

int fk_frame_get_width(void *frame);
int fk_frame_get_height(void *frame);
int fk_frame_get_format(void *frame);
fk_i64 fk_frame_get_pts(void *frame);
void fk_frame_set_pts(void *frame, fk_i64 pts);
fk_i64 fk_frame_get_pkt_dts(void *frame);
fk_i64 fk_frame_get_duration(void *frame);
int fk_frame_get_nb_samples(void *frame);
int fk_frame_get_sample_rate(void *frame);
int fk_frame_get_channels(void *frame);
int fk_frame_is_key(void *frame);
int fk_frame_get_sample_aspect_ratio_num(void *frame);
int fk_frame_get_sample_aspect_ratio_den(void *frame);
void fk_frame_set_sample_aspect_ratio(void *frame, int num, int den);
int fk_frame_get_linesize(void *frame, int plane);
int fk_frame_get_plane_size(void *frame, int plane);
int fk_frame_copy_plane(void *frame, int plane, uint8_t *out, int out_size);
int fk_frame_write_plane(void *frame, int plane, const uint8_t *data, int data_size);

void *fk_buffer_alloc(int size);
void *fk_buffer_allocz(int size);
void *fk_buffer_ref(void *ref);
void fk_buffer_unref(void *ref);
int fk_buffer_is_writable(void *ref);
void *fk_buffer_make_writable(void *ref);
int fk_buffer_get_size(void *ref);
int fk_buffer_copy_data(void *ref, uint8_t *out, int out_size);
int fk_buffer_write_data(void *ref, const uint8_t *data, int size);

void *fk_channel_layout_create(void);
void fk_channel_layout_free(void *layout);
int fk_channel_layout_default(void *layout, int channels);
int fk_channel_layout_from_string(void *layout, const char *value);
int fk_channel_layout_copy(void *dst, void *src);
void *fk_channel_layout_clone(void *src);
int fk_channel_layout_compare(void *a, void *b);
int fk_channel_layout_get_channels(void *layout);
int fk_channel_layout_is_valid(void *layout);
const char *fk_channel_layout_describe(void *layout);
int fk_channel_layout_channel_at(void *layout, int index);
int fk_channel_layout_index_of_channel(void *layout, int channel);

int fk_image_get_buffer_size(int format, int width, int height, int align);
int fk_image_check_size(int width, int height);
int fk_image_get_linesize(int format, int width, int plane);
int fk_image_get_bits_per_pixel(int format);
int fk_samples_get_buffer_size(int channels, int nb_samples, int format, int align);
int fk_sample_fmt_is_planar(int format);
int fk_get_packed_sample_fmt(int format);
int fk_get_planar_sample_fmt(int format);

int fk_opt_set(void *obj, const char *name, const char *value);
const char *fk_opt_get(void *obj, const char *name);
int fk_opt_set_int(void *obj, const char *name, fk_i64 value);
fk_i64 fk_opt_get_int(void *obj, const char *name, fk_i64 fallback);
int fk_opt_set_double(void *obj, const char *name, double value);
double fk_opt_get_double(void *obj, const char *name, double fallback);
void fk_opt_set_defaults(void *obj);
void fk_opt_free(void *obj);

/* ==================== libavcodec ==================== */

/* FK_CODEC_CONTEXT_FIELD_* in the Kotlin API. */
int fk_avctx_get_int(void *ctx, int field);
int fk_avctx_set_int(void *ctx, int field, int value);
fk_i64 fk_avctx_get_int64(void *ctx, int field);
int fk_avctx_set_int64(void *ctx, int field, fk_i64 value);
int fk_avctx_get_rational(void *ctx, int field, int *num, int *den);
int fk_avctx_set_rational(void *ctx, int field, int num, int den);
int fk_avctx_set_extradata(void *ctx, const uint8_t *data, int size);
int fk_avctx_get_extradata_size(void *ctx);
int fk_avctx_copy_extradata(void *ctx, uint8_t *out, int out_size);

void *fk_find_decoder_by_name(const char *name);
void *fk_find_encoder_by_name(const char *name);
void *fk_find_decoder(int id);
void *fk_find_encoder(int id);
const char *fk_codec_get_name(void *codec);
int fk_codec_get_id(void *codec);
int fk_codec_get_type(void *codec);
int fk_codec_is_decoder(void *codec);
int fk_codec_is_encoder(void *codec);
int fk_codec_id_from_name(const char *name);

void *fk_avctx_alloc(void *codec);
void fk_avctx_free(void *ctx);
int fk_avctx_open2(void *ctx, void *codec, void *dict);
int fk_avctx_send_packet(void *ctx, void *packet);
int fk_avctx_receive_frame(void *ctx, void *frame);
int fk_avctx_send_frame(void *ctx, void *frame);
int fk_avctx_receive_packet(void *ctx, void *packet);
void fk_avctx_flush(void *ctx);

void *fk_packet_alloc(void);
void fk_packet_free(void *packet);
void fk_packet_unref(void *packet);
int fk_packet_alloc_data(void *packet, int size);
int fk_packet_set_data(void *packet, const uint8_t *data, int size);
int fk_packet_get_size(void *packet);
int fk_packet_copy_data(void *packet, uint8_t *out, int out_size);
fk_i64 fk_packet_get_int64(void *packet, int field);
void fk_packet_set_int64(void *packet, int field, fk_i64 value);
void fk_packet_rescale_ts(void *packet, int src_num, int src_den, int dst_num, int dst_den);

void *fk_codecpar_alloc(void);
void fk_codecpar_free(void *par);
int fk_codecpar_from_context(void *par, void *ctx);
int fk_codecpar_to_context(void *ctx, void *par);
int fk_codecpar_copy(void *dst, void *src);

/* FK_CODEC_PARAMETERS_FIELD_* in the Kotlin API. */
int fk_codecpar_get_int(void *par, int field);
int fk_codecpar_set_int(void *par, int field, int value);
fk_i64 fk_codecpar_get_int64(void *par, int field);
int fk_codecpar_set_int64(void *par, int field, fk_i64 value);
int fk_codecpar_get_rational(void *par, int field, int *num, int *den);
int fk_codecpar_set_rational(void *par, int field, int num, int den);
int fk_codecpar_set_extradata(void *par, const uint8_t *data, int size);
int fk_codecpar_get_extradata_size(void *par);
int fk_codecpar_copy_extradata(void *par, uint8_t *out, int out_size);

void *fk_bsf_find_by_name(const char *name);
const char *fk_bsf_get_name(void *filter);
void *fk_bsf_alloc(void *filter);
void fk_bsf_free(void *ctx);
int fk_bsf_init(void *ctx);
int fk_bsf_send_packet(void *ctx, void *packet);
int fk_bsf_receive_packet(void *ctx, void *packet);
void fk_bsf_flush(void *ctx);
int fk_bsf_set_codec_parameters(void *ctx, void *par);
void *fk_bsf_get_codec_parameters(void *ctx, int output);

void *fk_parser_init(int codec_id);
void fk_parser_close(void *parser);
int fk_parser_parse(void *parser, void *avctx, const uint8_t *data, int data_size,
                    uint8_t *out, int out_size, int *consumed);

int fk_packet_ref(void *dst, void *src);
int fk_packet_copy_props(void *dst, void *src);
void fk_packet_move_ref(void *dst, void *src);
void *fk_packet_clone(void *src);
int fk_packet_make_refcounted(void *packet);
int fk_packet_make_writable(void *packet);
int fk_packet_set_side_data(void *packet, int type, const uint8_t *data, int size);
int fk_packet_get_side_data_size(void *packet, int type);
int fk_packet_copy_side_data(void *packet, int type, uint8_t *out, int out_size);
int fk_packet_remove_side_data(void *packet, int type);
const char *fk_packet_side_data_name(int type);
fk_i64 fk_packet_get_pos(void *packet);
void fk_packet_set_pos(void *packet, fk_i64 pos);

/* ==================== libavformat ==================== */

typedef int (*fk_avio_read_cb)(void *opaque, uint8_t *buf, int buf_size);
typedef int (*fk_avio_write_cb)(void *opaque, const uint8_t *buf, int buf_size);
typedef fk_i64 (*fk_avio_seek_cb)(void *opaque, fk_i64 offset, int whence);

void *fk_avio_alloc(int buffer_size, int write_flag, void *opaque,
                    fk_avio_read_cb read_cb, fk_avio_write_cb write_cb,
                    fk_avio_seek_cb seek_cb);
int fk_avio_free(void *avio);
void fk_avio_flush(void *avio);
void *fk_avio_get_opaque(void *avio);

void *fk_avio_open(const char *url, int flags, void *dict);
void fk_avio_close(void *avio);
int fk_avio_read(void *avio, uint8_t *out, int size);
int fk_avio_write(void *avio, const uint8_t *data, int size);
fk_i64 fk_avio_seek(void *avio, fk_i64 offset, int whence);
fk_i64 fk_avio_tell(void *avio);
fk_i64 fk_avio_size(void *avio);
int fk_avio_feof(void *avio);
int fk_avio_error(void *avio);
void *fk_avio_open_dyn_buf(void);
void *fk_avio_close_dyn_buf(void *avio);
int fk_avio_dyn_buf_size(void *result);
int fk_avio_dyn_buf_copy(void *result, uint8_t *out, int out_size);
void fk_avio_dyn_buf_free(void *result);

int fk_format_network_init(void);
void fk_format_network_deinit(void);
int fk_format_seek_file(void *ctx, int stream_index, fk_i64 min_ts, fk_i64 ts,
                        fk_i64 max_ts, int flags);
int fk_output_write_frame(void *ctx, void *packet);
int fk_format_find_best_stream(void *ctx, int type, int wanted_stream, int related_stream);
int fk_format_flush(void *ctx);
int fk_format_metadata_count(void *ctx);
const char *fk_format_metadata_key_at(void *ctx, int index);
const char *fk_format_metadata_value_at(void *ctx, int index);
const char *fk_format_metadata_get(void *ctx, const char *key);
int fk_format_metadata_set(void *ctx, const char *key, const char *value);
int fk_stream_metadata_count(void *stream);
const char *fk_stream_metadata_key_at(void *stream, int index);
const char *fk_stream_metadata_value_at(void *stream, int index);
const char *fk_stream_metadata_get(void *stream, const char *key);
int fk_stream_metadata_set(void *stream, const char *key, const char *value);

void *fk_format_find_input_format(const char *name);
void *fk_format_find_output_format(const char *name);
const char *fk_input_format_get_name(void *format);
const char *fk_output_format_get_name(void *format);

void *fk_input_open(const char *url, void *dict);
void *fk_input_open_format(const char *url, const char *format_name, void *dict);
void *fk_input_open_avio(void *avio, const char *format_name, void *dict);
int fk_input_find_stream_info(void *ctx, void *dict);
void fk_input_close(void *ctx);
int fk_input_read_frame(void *ctx, void *packet);
int fk_input_seek(void *ctx, int stream_index, fk_i64 timestamp, int flags);

int fk_format_get_nb_streams(void *ctx);
void *fk_format_get_stream(void *ctx, int index);
fk_i64 fk_format_get_start_time(void *ctx);
fk_i64 fk_format_get_duration(void *ctx);
const char *fk_format_get_format_name(void *ctx);

void *fk_output_open(const char *format_name, const char *filename);
void *fk_output_open_avio(const char *format_name, void *avio);
int fk_output_write_header(void *ctx, void *dict);
int fk_output_write_packet(void *ctx, void *packet);
int fk_output_write_trailer(void *ctx);
void fk_output_close(void *ctx);

void *fk_format_new_stream(void *ctx, void *codec);
int fk_stream_get_index(void *stream);
int fk_stream_get_time_base(void *stream, int *num, int *den);
int fk_stream_set_time_base(void *stream, int num, int den);
fk_i64 fk_stream_get_duration(void *stream);
int fk_stream_get_avg_frame_rate(void *stream, int *num, int *den);
void *fk_stream_get_codecpar(void *stream);
int fk_stream_set_codecpar(void *stream, void *par);

/* ==================== libavfilter ==================== */

void *fk_filter_find_by_name(const char *name);
const char *fk_filter_get_name(void *filter);
const char *fk_filter_get_description(void *filter);
int fk_filter_count(void);
const char *fk_filter_name_at(int index);
const char *fk_filter_description_at(int index);

void *fk_graph_alloc(void);
void fk_graph_free(void *graph);
void *fk_graph_create_filter(void *graph, const char *name, const char *instance_name,
                             const char *args);
int fk_graph_link(void *src, int src_pad, void *dst, int dst_pad);
int fk_graph_config(void *graph);
int fk_graph_parse(void *graph, const char *filters);
void *fk_graph_get_filter(void *graph, const char *name);
const char *fk_graph_dump(void *graph);
void *fk_graph_segment_parse(void *graph, const char *filters);
int fk_graph_segment_create_filters(void *segment);
int fk_graph_segment_apply_opts(void *segment);
int fk_graph_segment_init(void *segment);
int fk_graph_segment_link(void *segment);
int fk_graph_segment_apply(void *segment);
void fk_graph_segment_free(void *segment);
int fk_buffersrc_add_frame(void *src, void *frame);
int fk_buffersrc_add_frame_flags(void *src, void *frame, int flags);
int fk_buffersink_get_frame(void *sink, void *frame);
int fk_buffersink_get_frame_flags(void *sink, void *frame, int flags);
int fk_buffersink_get_media_type(void *sink);
int fk_buffersink_get_format(void *sink);
int fk_buffersink_get_time_base(void *sink, int *num, int *den);
int fk_buffersink_get_frame_rate(void *sink, int *num, int *den);
int fk_buffersink_get_width(void *sink);
int fk_buffersink_get_height(void *sink);
int fk_buffersink_get_sample_rate(void *sink);
int fk_buffersink_get_channels(void *sink);
int fk_buffersink_get_samples(void *sink, void *frame, int nb_samples);
int fk_buffersink_get_sample_aspect_ratio(void *sink, int *num, int *den);
void *fk_buffersink_get_ch_layout(void *sink);

/* ==================== libswscale ==================== */

void *fk_sws_get_context(int src_width, int src_height, int src_format,
                         int dst_width, int dst_height, int dst_format, int flags);
void fk_sws_free_context(void *ctx);
int fk_sws_scale_frame(void *ctx, void *dst, void *src);
int fk_sws_scale(void *ctx, void *dst, void *src);
int fk_sws_frame_start(void *ctx, void *dst, void *src);
int fk_sws_frame_setup(void *ctx, void *dst, void *src);
void fk_sws_frame_end(void *ctx);
int fk_sws_send_slice(void *ctx, int start, int height);
int fk_sws_receive_slice(void *ctx, int start, int height);
int fk_sws_receive_slice_alignment(void *ctx);
int fk_sws_is_supported_input(int format);
int fk_sws_is_supported_output(int format);
int fk_sws_is_supported_endianness(int format);
int fk_sws_test_format(int format, int output);
int fk_sws_test_colorspace(int colorspace, int output);
int fk_sws_test_primaries(int primaries, int output);
int fk_sws_test_transfer(int transfer, int output);
int fk_sws_test_frame(void *frame, int output);
int fk_sws_get_colorspace(void *ctx, uint8_t *out, int out_size);
int fk_sws_set_colorspace(void *ctx, int src_range, int dst_range, int brightness,
                          int contrast, int saturation);

/* ==================== libswresample ==================== */

void *fk_swr_alloc_set_opts(int out_sample_rate, int out_format, int out_channels,
                            int in_sample_rate, int in_format, int in_channels);
void *fk_swr_alloc_set_opts2(void *out_layout, int out_format, int out_rate,
                             void *in_layout, int in_format, int in_rate);
int fk_swr_init(void *ctx);
int fk_swr_is_initialized(void *ctx);
void fk_swr_close(void *ctx);
int fk_swr_convert(void *ctx, void *out, int out_count, void *in, int in_count);
int fk_swr_convert_frame(void *ctx, void *out, void *in);
int fk_swr_get_out_samples(void *ctx, int in_samples);
fk_i64 fk_swr_get_delay(void *ctx, fk_i64 base);
int fk_swr_set_compensation(void *ctx, int sample_delta, int compensation_distance);
int fk_swr_set_channel_mapping(void *ctx, const uint8_t *map_bytes,
                               int map_bytes_size, int count);
int fk_swr_drop_output(void *ctx, int count);
int fk_swr_inject_silence(void *ctx, int count);
fk_i64 fk_swr_next_pts(void *ctx, fk_i64 pts);
int fk_swr_config_frame(void *ctx, void *out, void *in);
void fk_swr_free(void *ctx);

/* ==================== libavdevice ==================== */

void fk_device_register_all(void);
void *fk_device_list_input_sources(void *device, const char *device_name, void *dict);
void *fk_device_list_output_sinks(void *device, const char *device_name, void *dict);
void *fk_device_list_devices(void *format_ctx);
void fk_device_list_free(void *list);
int fk_device_list_count(void *list);
int fk_device_list_default(void *list);
const char *fk_device_list_name(void *list, int index);
const char *fk_device_list_description(void *list, int index);
int fk_device_list_media_type_count(void *list, int index);
int fk_device_list_media_type_at(void *list, int index, int media_index);
int fk_device_app_to_dev_control_message(void *ctx, int type, const uint8_t *data, int data_size);
int fk_device_dev_to_app_control_message(void *ctx, int type, const uint8_t *data, int data_size);
const char *fk_avdevice_configuration(void);
const char *fk_avdevice_license(void);

/* ==================== P2: hash, encoding, file, hw contexts ==================== */

void *fk_md5_alloc(void);
void fk_md5_free(void *ctx);
void fk_md5_init(void *ctx);
void fk_md5_update(void *ctx, const uint8_t *data, int size);
int fk_md5_final(void *ctx, uint8_t *out, int out_size);

void *fk_sha_alloc(void);
void fk_sha_free(void *ctx);
int fk_sha_init(void *ctx, int bits);
void fk_sha_update(void *ctx, const uint8_t *data, int size);
int fk_sha_final(void *ctx, uint8_t *out, int out_size);

void *fk_sha512_alloc(void);
void fk_sha512_free(void *ctx);
int fk_sha512_init(void *ctx, int bits);
void fk_sha512_update(void *ctx, const uint8_t *data, int size);
int fk_sha512_final(void *ctx, uint8_t *out, int out_size);

void *fk_hmac_alloc(int type);
void fk_hmac_free(void *ctx);
void fk_hmac_init(void *ctx, const uint8_t *key, int key_size);
void fk_hmac_update(void *ctx, const uint8_t *data, int size);
int fk_hmac_final(void *ctx, uint8_t *out, int out_size);

int fk_crc_calc(int id, int crc, const uint8_t *data, int size);
int fk_crc_calc_custom(int le, int bits, int poly, int crc,
                       const uint8_t *data, int size);
int fk_adler32_update(int adler, const uint8_t *data, int size);
int fk_base64_encode(const uint8_t *data, int size, uint8_t *out, int out_size);
int fk_base64_decode(const char *in, uint8_t *out, int out_size);

void *fk_aes_alloc(void);
void fk_aes_free(void *ctx);
int fk_aes_init(void *ctx, const uint8_t *key, int key_bits, int decrypt);
int fk_aes_crypt(void *ctx, uint8_t *data, int blocks, uint8_t *iv);

void *fk_file_map(const char *path);
int fk_file_map_size(void *mapping);
int fk_file_map_copy(void *mapping, uint8_t *out, int size);
void fk_file_map_close(void *mapping);

int fk_hwdevice_find_type(const char *name);
const char *fk_hwdevice_type_name(int type);
int fk_hwdevice_iterate_types(int prev);
void *fk_hwdevice_ctx_alloc(int type);
int fk_hwdevice_ctx_init(void *ref);
void *fk_hwdevice_ctx_create(int type, const char *device, void *dict, int flags);
void *fk_hwdevice_ctx_create_derived(int type, void *src, int flags);
void *fk_hwdevice_ctx_create_derived_opts(int type, void *src, void *dict, int flags);
void *fk_hwdevice_ctx_ref(void *ref);
void fk_hwdevice_ctx_unref(void *ref);
int fk_hwdevice_ctx_type(void *ref);

void *fk_hwframe_ctx_alloc(void *device_ref);
int fk_hwframe_ctx_init(void *ref);
void fk_hwframe_ctx_unref(void *ref);
int fk_hwframe_ctx_get_int(void *ref, int field);
int fk_hwframe_ctx_set_int(void *ref, int field, int value);
int fk_hwframe_get_buffer(void *ctx, void *frame, int flags);
int fk_hwframe_get_transfer_buffer(void *ctx, void *frame);
int fk_hwframe_transfer_data(void *dst, void *src, int flags);
int fk_hwframe_map(void *dst, void *src, int flags);
int fk_hwframe_transfer_format_count(void *ctx, int direction);
int fk_hwframe_transfer_format_at(void *ctx, int direction, int index);
void *fk_hwframe_ctx_create_derived(int format, void *derived_device,
                                    void *source_frames, int flags);
void *fk_hwdevice_constraints(void *ref);
int fk_hwdevice_constraints_get_int(void *constraints, int field);
int fk_hwdevice_constraints_format_count(void *constraints, int which);
int fk_hwdevice_constraints_format_at(void *constraints, int which, int index);
void fk_hwdevice_constraints_free(void *constraints);

int fk_frame_set_hw_frames_ctx(void *frame, void *ref);
void *fk_frame_get_hw_frames_ctx(void *frame);
int fk_avctx_set_hw_device_ctx(void *ctx, void *ref);
void *fk_avctx_get_hw_device_ctx(void *ctx);
int fk_avctx_set_hw_frames_ctx(void *ctx, void *ref);
void *fk_avctx_get_hw_frames_ctx(void *ctx);

/* ==================== P2: subtitles ==================== */

void *fk_subtitle_alloc(void);
void fk_subtitle_free(void *subtitle);
void fk_subtitle_clear(void *subtitle);
int fk_subtitle_decode(void *avctx, void *packet, void *subtitle, int *got);
int fk_subtitle_encode(void *avctx, void *subtitle, uint8_t *out, int out_size);
int fk_subtitle_get_int(void *subtitle, int field);
void fk_subtitle_set_int(void *subtitle, int field, int value);
fk_i64 fk_subtitle_get_pts(void *subtitle);
void fk_subtitle_set_pts(void *subtitle, fk_i64 pts);
int fk_subtitle_rect_count(void *subtitle);
const char *fk_subtitle_rect_text(void *subtitle, int index);
const char *fk_subtitle_rect_ass(void *subtitle, int index);
int fk_subtitle_rect_get_int(void *subtitle, int index, int field);
int fk_subtitle_rect_get_linesize(void *subtitle, int index, int plane);
int fk_subtitle_rect_copy_data(void *subtitle, int index, int plane,
                               uint8_t *out, int out_size);
int fk_subtitle_add_rect(void *subtitle, int type, int x, int y, int w, int h);
int fk_subtitle_rect_set_text(void *subtitle, int index, const char *text);
int fk_subtitle_rect_set_ass(void *subtitle, int index, const char *ass);
int fk_avctx_set_subtitle_header(void *ctx, const uint8_t *data, int size);
int fk_avctx_get_subtitle_header_size(void *ctx);
int fk_avctx_copy_subtitle_header(void *ctx, uint8_t *out, int out_size);

/* ==================== P2: programs, chapters, stream groups ==================== */

int fk_format_nb_programs(void *ctx);
void *fk_format_get_program(void *ctx, int index);
int fk_format_nb_chapters(void *ctx);
void *fk_format_get_chapter(void *ctx, int index);
int fk_format_nb_stream_groups(void *ctx);
void *fk_format_get_stream_group(void *ctx, int index);
void *fk_format_new_program(void *ctx, int id);
int fk_format_program_add_stream_index(void *ctx, int program_id, int stream_index);
void *fk_format_find_program_from_stream(void *ctx, void *last, int stream_index);
int fk_format_program_copy(void *dst, void *src, int program_id, int flags);
void *fk_format_stream_group_create(void *ctx, int type, void *dict);
int fk_stream_group_add_stream(void *group, void *stream);
int fk_stream_group_add_stream_group(void *group, void *child);
const char *fk_stream_group_name(int type);
int fk_stream_group_get_int(void *group, int field);
int fk_stream_group_set_int(void *group, int field, int value);
fk_i64 fk_stream_group_get_id(void *group);
int fk_stream_group_set_id(void *group, fk_i64 value);
int fk_stream_group_metadata_count(void *group);
const char *fk_stream_group_metadata_key_at(void *group, int index);
const char *fk_stream_group_metadata_value_at(void *group, int index);
const char *fk_stream_group_metadata_get(void *group, const char *key);
int fk_stream_group_metadata_set(void *group, const char *key, const char *value);
int fk_stream_group_entry_type(void *group, int index);
void *fk_stream_group_entry_stream(void *group, int index);
void *fk_stream_group_entry_group(void *group, int index);
int fk_program_get_int(void *program, int field);
int fk_program_set_int(void *program, int field, int value);
fk_i64 fk_program_get_int64(void *program, int field);
int fk_program_stream_count(void *program);
int fk_program_stream_index_at(void *program, int index);
int fk_program_metadata_count(void *program);
const char *fk_program_metadata_key_at(void *program, int index);
const char *fk_program_metadata_value_at(void *program, int index);
const char *fk_program_metadata_get(void *program, const char *key);
int fk_program_metadata_set(void *program, const char *key, const char *value);
fk_i64 fk_chapter_get_id(void *chapter);
int fk_chapter_get_time_base(void *chapter, int *num, int *den);
fk_i64 fk_chapter_get_start(void *chapter);
fk_i64 fk_chapter_get_end(void *chapter);
int fk_chapter_metadata_count(void *chapter);
const char *fk_chapter_metadata_key_at(void *chapter, int index);
const char *fk_chapter_metadata_value_at(void *chapter, int index);
const char *fk_chapter_metadata_get(void *chapter, const char *key);
int fk_chapter_metadata_set(void *chapter, const char *key, const char *value);

#ifdef __cplusplus
}
#endif

#endif /* FFMPEG_KMP_H */
