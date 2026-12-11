#ifndef VIME_ENGINE_JNI_H
#define VIME_ENGINE_JNI_H
#include <stdbool.h>
#include <stdint.h>
// Implemented in Swift (Sources/VimeEngine/CInterface.swift). Each char *
// result is a JSON keyboard state to release with vime_engine_free.
typedef void (*vime_engine_listener)(const char *state);
bool vime_engine_start(const char *data, const char *resources, const char *cache, vime_engine_listener listener);
char *vime_engine_set_mode(int32_t language, int32_t layout);
char *vime_engine_start_input(void);
char *vime_engine_host_changed(const char *left);
void vime_engine_set_left_context(const char *left);
char *vime_engine_type(const char *text);
char *vime_engine_insert_literal(const char *text);
char *vime_engine_backspace(void);
char *vime_engine_space(void);
char *vime_engine_enter(void);
char *vime_engine_confirm(void);
char *vime_engine_select(int32_t index);
char *vime_engine_choose_syllable(const char *syllable);
char *vime_engine_kana(int32_t key, int32_t flick);
char *vime_engine_kana_modifier(void);
char *vime_engine_kana_punctuation(int32_t flick);
char *vime_engine_call(const char *name, int32_t value, const char *text);
void vime_engine_free(char *text);
#endif
