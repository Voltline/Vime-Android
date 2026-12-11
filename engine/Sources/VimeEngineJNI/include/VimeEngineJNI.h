#ifndef VIME_ENGINE_JNI_H
#define VIME_ENGINE_JNI_H
#include <stdbool.h>
#include <stdint.h>
// Implemented in Swift (CInterface.swift).
bool vime_engine_start(const char *dataDirectory);
void vime_engine_set_mode(int32_t language, int32_t layout);
char *vime_engine_type(const char *key);
char *vime_engine_backspace(void);
char *vime_engine_select(int32_t index);
char *vime_engine_commit_composition(void);
void vime_engine_clear(void);
void vime_engine_free(char *text);
#endif
