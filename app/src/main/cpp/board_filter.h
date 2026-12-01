#pragma once
#include <rem.h>
#include "board_pcm.h"

struct board_encoder {
    struct aufilt_enc_st base;
    const struct audio *audio;
};
static pthread_mutex_t board_lock = PTHREAD_MUTEX_INITIALIZER;
static const struct audio *board_target;
static struct board_clip board_data;

static void board_clear(const struct audio *audio)
{
    pthread_mutex_lock(&board_lock);
    if (!audio || board_target == audio) {
        free(board_data.samples);
        board_data = (struct board_clip){0};
        board_target = NULL;
    }
    pthread_mutex_unlock(&board_lock);
}

static void board_destroy(void *ptr)
{
    struct board_encoder *encoder = ptr;
    list_unlink(&encoder->base.le);
    board_clear(encoder->audio);
}

static int board_setup(struct aufilt_enc_st **st, void **context,
                       const struct aufilt *filter, struct aufilt_prm *params,
                       const struct audio *audio)
{
    (void)context; (void)filter; (void)params;
    if (*st) return 0;
    struct board_encoder *encoder = mem_zalloc(sizeof(*encoder), board_destroy);
    if (!encoder) return ENOMEM;
    encoder->audio = audio;
    *st = &encoder->base;
    return 0;
}

static int board_encode(struct aufilt_enc_st *st, struct auframe *frame)
{
    struct board_encoder *encoder = (struct board_encoder *)st;
    pthread_mutex_lock(&board_lock);
    if (board_target == encoder->audio && frame->fmt == AUFMT_S16LE)
        board_render(&board_data, frame->sampv, frame->sampc, frame->srate, frame->ch);
    pthread_mutex_unlock(&board_lock);
    return 0;
}

static struct aufilt board_filter = {
    .name = "pranksim", .encupdh = board_setup, .ench = board_encode
};

JNIEXPORT jboolean JNICALL Java_com_tutpro_baresip_Api_boardClip(
    JNIEnv *env, jobject api, jlong address, jshortArray input, jint rate, jfloat gain)
{
    (void)api;
    jsize n = (*env)->GetArrayLength(env, input);
    if (rate < 4000 || rate > 192000 || n > 6000000 || !(gain >= 0 && gain <= 1))
        return JNI_FALSE;
    int16_t *samples = n ? malloc((size_t)n * sizeof(*samples)) : NULL;
    if (n && !samples) return JNI_FALSE;
    if (n) (*env)->GetShortArrayRegion(env, input, 0, n, samples);
    jboolean ok = JNI_FALSE;
    re_thread_enter();
    for (struct le *u = list_head(uag_list()); u && !ok; u = u->next) {
        for (struct le *c = list_head(ua_calls(u->data)); c; c = c->next) {
            if ((intptr_t)c->data != address || call_state(c->data) != CALL_STATE_ESTABLISHED)
                continue;
            pthread_mutex_lock(&board_lock);
            free(board_data.samples);
            board_data = (struct board_clip){samples, (size_t)n, (unsigned)rate, 0, gain};
            board_target = call_audio(c->data);
            samples = NULL;
            pthread_mutex_unlock(&board_lock);
            ok = JNI_TRUE;
            break;
        }
    }
    re_thread_leave();
    free(samples);
    return ok;
}
