#include "board_pcm.h"
#include <assert.h>
#include <stdio.h>
int main(void) {
    int16_t in[] = {1000, -1000}, out[10] = {0};
    struct board_clip clip = {in, 2, 8000, 0, .5f};
    out[8] = 123;
    board_render(&clip, out, 4, 16000, 2);
    board_render(&clip, out+4, 6, 16000, 2);
    for (int i=0; i<4; i++) assert(out[i] == 500);
    for (int i=4; i<8; i++) assert(out[i] == -500);
    assert(out[8] == 123);
    clip.cursor = 0;
    clip.rate = 16000;
    board_render(&clip, out, 2, 8000, 1);
    assert(out[0] == 500 && clip.cursor == 16000);
    puts("PCM OK: rate conversion, stereo, gain, frame boundaries, microphone passthrough");
}
