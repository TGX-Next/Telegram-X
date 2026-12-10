/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 26/10/2026
 */

// region @MadeByLLM("gpt-6", id = "tmath-renderer")
#include <jni.h>
#include <tmath.h>

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <memory>
#include <new>

namespace {
constexpr jsize MAX_SOURCE_LENGTH = 4096;
constexpr jsize MAX_DRAW_OPERATIONS = 32768;
constexpr size_t MAX_DRAW_TEXT_LENGTH = 131072;
constexpr int32_t MAX_FORMULA_DIMENSION = 16384;
constexpr uint32_t THEME_FOREGROUND = 0x01000000;

struct TextMeasurement {
  JNIEnv *env;
  jclass layoutClass;
  jclass stringClass;
  jmethodID measureMethod;
  jmethodID stringConstructor;
  jstring utf8;
  jfloatArray bounds;
};

jstring newString (JNIEnv *env, const uint16_t *text, size_t length) {
  return env->NewString(text, static_cast<jsize>(length));
}

jstring utf8String (const TextMeasurement &java, const uint8_t *text, size_t length) {
  if (length == 0) {
    return java.env->NewStringUTF("");
  }
  if (text == nullptr || length > MAX_SOURCE_LENGTH) {
    return nullptr;
  }
  const auto size = static_cast<jsize>(length);
  JNIEnv *env = java.env;
  jbyteArray bytes = env->NewByteArray(size);
  if (bytes == nullptr) {
    return nullptr;
  }
  env->SetByteArrayRegion(bytes, 0, size, reinterpret_cast<const jbyte *>(text));
  if (env->ExceptionCheck()) {
    env->DeleteLocalRef(bytes);
    return nullptr;
  }
  auto result = static_cast<jstring>(
    env->NewObject(java.stringClass, java.stringConstructor, bytes, java.utf8)
  );
  env->DeleteLocalRef(bytes);
  return result;
}

TMathRect measureText (
  void *context,
  const uint8_t *family,
  size_t familyLength,
  int32_t style,
  int32_t pixelSize,
  const uint16_t *text,
  size_t textLength
) {
  const auto &java = *static_cast<TextMeasurement *>(context);
  JNIEnv *env = java.env;
  if (env->ExceptionCheck() || text == nullptr || textLength == 0 ||
      textLength > MAX_SOURCE_LENGTH || pixelSize <= 0 || pixelSize > MAX_FORMULA_DIMENSION) {
    return {};
  }
  jstring familyString = utf8String(java, family, familyLength);
  if (familyString == nullptr) {
    return {};
  }
  jstring textString = newString(env, text, textLength);
  TMathRect bounds{};
  if (textString != nullptr) {
    env->CallStaticVoidMethod(java.layoutClass, java.measureMethod, familyString,
      style, pixelSize, textString, java.bounds);
    if (!env->ExceptionCheck()) {
      std::array<jfloat, 4> values{};
      env->GetFloatArrayRegion(java.bounds, 0, values.size(), values.data());
      if (!env->ExceptionCheck()) {
        bounds = {values[0], values[1], values[2], values[3]};
      }
    }
    env->DeleteLocalRef(textString);
  }
  env->DeleteLocalRef(familyString);
  return bounds;
}

bool putString (JNIEnv *env, jobjectArray array, jsize index, jstring value) {
  if (value == nullptr || env->ExceptionCheck()) {
    if (value != nullptr) {
      env->DeleteLocalRef(value);
    }
    return false;
  }
  env->SetObjectArrayElement(array, index, value);
  env->DeleteLocalRef(value);
  return !env->ExceptionCheck();
}

jobject copyLayout (const TextMeasurement &java, const TMathFormula *formula) {
  const auto operationCount = tmath_op_count(formula);
  const auto width = tmath_width(formula);
  const auto height = tmath_height(formula);
  if (operationCount == 0 || operationCount > MAX_DRAW_OPERATIONS ||
      width <= 0 || width > MAX_FORMULA_DIMENSION ||
      height <= 0 || height > MAX_FORMULA_DIMENSION) {
    return nullptr;
  }
  const auto count = static_cast<jsize>(operationCount);
  auto codes = std::unique_ptr<jint[]>(new (std::nothrow) jint[count * 3]);
  auto geometry = std::unique_ptr<jfloat[]>(new (std::nothrow) jfloat[count * 6]);
  if (!codes || !geometry) {
    return nullptr;
  }
  JNIEnv *env = java.env;
  jmethodID constructor = env->GetMethodID(java.layoutClass, "<init>",
    "(II[I[F[Ljava/lang/String;[Ljava/lang/String;)V");
  if (constructor == nullptr || env->ExceptionCheck()) {
    return nullptr;
  }
  jobjectArray text = env->NewObjectArray(count, java.stringClass, nullptr);
  if (text == nullptr) {
    return nullptr;
  }
  jobjectArray fonts = env->NewObjectArray(count, java.stringClass, nullptr);
  if (fonts == nullptr) {
    return nullptr;
  }

  size_t textLength = 0;
  for (jsize index = 0; index < count; ++index) {
    TMathOp operation{};
    if (!tmath_op(formula, index, &operation) ||
        operation.kind < TMATH_OP_SET_COLOR || operation.kind > TMATH_OP_LAYOUT ||
        !std::all_of(std::begin(operation.values), std::end(operation.values), [](float value) {
          return std::isfinite(value);
        })) {
      return nullptr;
    }
    codes[index * 3] = operation.kind;
    codes[index * 3 + 1] = operation.ints[0];
    codes[index * 3 + 2] = operation.ints[1];
    if (operation.kind == TMATH_OP_SET_COLOR) {
      codes[index * 3 + 1] = static_cast<jint>(operation.color);
    } else if (operation.kind == TMATH_OP_SET_FONT) {
      size_t pathLength = 0;
      const uint8_t *path = tmath_font_file(operation.ints[0], &pathLength);
      if (path == nullptr || !putString(env, fonts, index, utf8String(java, path, pathLength))) {
        return nullptr;
      }
    } else if (operation.kind == TMATH_OP_LAYOUT) {
      if (operation.pixel_size <= 0 || operation.pixel_size > MAX_FORMULA_DIMENSION ||
          !putString(env, fonts, index,
            utf8String(java, operation.family, operation.family_len))) {
        return nullptr;
      }
      codes[index * 3 + 1] = operation.style;
      codes[index * 3 + 2] = operation.pixel_size;
    }
    if (operation.kind == TMATH_OP_DRAW_TEXT || operation.kind == TMATH_OP_LAYOUT) {
      if (operation.text == nullptr || operation.text_len > MAX_DRAW_TEXT_LENGTH - textLength ||
          !putString(env, text, index, newString(env, operation.text, operation.text_len))) {
        return nullptr;
      }
      textLength += operation.text_len;
    }
    std::copy_n(operation.values, 6, geometry.get() + index * 6);
  }

  jintArray javaCodes = env->NewIntArray(count * 3);
  if (javaCodes == nullptr) {
    return nullptr;
  }
  env->SetIntArrayRegion(javaCodes, 0, count * 3, codes.get());
  if (env->ExceptionCheck()) {
    return nullptr;
  }
  jfloatArray javaGeometry = env->NewFloatArray(count * 6);
  if (javaGeometry == nullptr) {
    return nullptr;
  }
  env->SetFloatArrayRegion(javaGeometry, 0, count * 6, geometry.get());
  if (env->ExceptionCheck()) {
    return nullptr;
  }
  return env->NewObject(java.layoutClass, constructor,
    width, height, javaCodes, javaGeometry, text, fonts);
}
} // namespace

extern "C" JNIEXPORT jobject JNICALL
Java_org_thunderdog_challegram_util_text_TMathLayout_nativeLayout (
  JNIEnv *env,
  jclass layoutClass,
  jstring source,
  jfloat textSize
) {
  if (source == nullptr || !std::isfinite(textSize) || textSize <= 0 ||
      textSize > MAX_FORMULA_DIMENSION) {
    return nullptr;
  }
  const auto length = env->GetStringLength(source);
  if (length == 0 || length > MAX_SOURCE_LENGTH) {
    return nullptr;
  }
  std::array<jchar, MAX_SOURCE_LENGTH> tex;
  env->GetStringRegion(source, 0, length, tex.data());
  if (env->ExceptionCheck()) {
    return nullptr;
  }
  const auto stringClass = env->FindClass("java/lang/String");
  if (stringClass == nullptr) {
    return nullptr;
  }
  const auto stringConstructor = env->GetMethodID(stringClass, "<init>",
    "([BLjava/lang/String;)V");
  if (stringConstructor == nullptr || env->ExceptionCheck()) {
    return nullptr;
  }
  const auto measureMethod = env->GetStaticMethodID(layoutClass, "measureText",
    "(Ljava/lang/String;IILjava/lang/String;[F)V");
  if (measureMethod == nullptr || env->ExceptionCheck()) {
    return nullptr;
  }
  const auto utf8 = env->NewStringUTF("UTF-8");
  if (utf8 == nullptr) {
    return nullptr;
  }
  const auto bounds = env->NewFloatArray(4);
  if (bounds == nullptr) {
    return nullptr;
  }
  TextMeasurement java{env, layoutClass, stringClass, measureMethod, stringConstructor, utf8,
    bounds};
  const std::unique_ptr<TMathFormula, decltype(&tmath_free)> formula(
    tmath_layout(tex.data(), length, 0, textSize, 0, THEME_FOREGROUND, measureText, &java),
    &tmath_free
  );
  if (env->ExceptionCheck() || !formula || tmath_status(formula.get()) != TMATH_OK) {
    return nullptr;
  }
  return copyLayout(java, formula.get());
}
// endregion
