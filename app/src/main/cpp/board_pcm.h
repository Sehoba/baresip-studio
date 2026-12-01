#pragma once
#include <stdint.h>
#include <stddef.h>

struct board_clip {
    int16_t *samples;
    size_t count;
    uint32_t rate;
    uint64_t cursor;
    float gain;
};

/* cursor counts source-rate ticks in units of the destination rate. */
static void board_render(struct board_clip *clip, int16_t *out, size_t count,
                         unsigned rate, unsigned channels)
{
    if (!rate || !channels) return;
    for (size_t i = 0; i + channels <= count; i += channels) {
        size_t source = clip->cursor / rate;
        if (source >= clip->count) return;
        int16_t sample = (int16_t)(clip->samples[source] * clip->gain);
        for (unsigned ch = 0; ch < channels; ch++) out[i+ch] = sample;
        clip->cursor += clip->rate;
    }
}
